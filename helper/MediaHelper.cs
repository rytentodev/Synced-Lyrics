using System;
using System.Globalization;
using System.IO;
using System.Text;
using System.Threading;
using Windows.Foundation;
using Windows.Media.Control;

class MediaHelper
{
    static void Main(string[] args)
    {
        var output = new StreamWriter(Console.OpenStandardOutput(), new UTF8Encoding(false));
        output.AutoFlush = true;
        if (args.Length > 0 && args[0] == "--trace")
        {
            Trace(output, args.Length > 1 ? int.Parse(args[1], CultureInfo.InvariantCulture) : 60);
            return;
        }

        var watcher = new Thread(() =>
        {
            try
            {
                while (Console.In.ReadLine() != null) { }
            }
            catch (IOException) { }
            Environment.Exit(0);
        });
        watcher.IsBackground = true;
        watcher.Start();

        GlobalSystemMediaTransportControlsSessionManager manager = null;
        while (true)
        {
            string line;
            try
            {
                if (manager == null)
                    manager = Wait(GlobalSystemMediaTransportControlsSessionManager.RequestAsync());
                line = Poll(manager);
            }
            catch (Exception e)
            {
                Console.Error.WriteLine(e.GetBaseException().Message);
                manager = null;
                line = "{\"s\":0}";
            }
            output.WriteLine(line);
            Thread.Sleep(150);
        }
    }

    static void Trace(StreamWriter output, int seconds)
    {
        var manager = Wait(GlobalSystemMediaTransportControlsSessionManager.RequestAsync());
        var end = DateTimeOffset.Now.AddSeconds(seconds);
        string last = null;
        output.WriteLine("seen_ms,status,raw_ms,updated_ms,title");
        while (DateTimeOffset.Now < end)
        {
            var s = manager.GetCurrentSession();
            if (s != null)
            {
                var tl = s.GetTimelineProperties();
                var status = s.GetPlaybackInfo().PlaybackStatus;
                string key = status + "|" + (long)(tl.Position - tl.StartTime).TotalMilliseconds + "|" + tl.LastUpdatedTime.ToUnixTimeMilliseconds();
                if (key != last)
                {
                    last = key;
                    var props = Wait(s.TryGetMediaPropertiesAsync());
                    output.WriteLine(DateTimeOffset.Now.ToUnixTimeMilliseconds() + "," + status + "," + (long)(tl.Position - tl.StartTime).TotalMilliseconds + "," + tl.LastUpdatedTime.ToUnixTimeMilliseconds() + "," + (props == null ? "" : props.Title.Replace(",", " ")));
                }
            }
            Thread.Sleep(10);
        }
    }

    static string lastApp;
    static GlobalSystemMediaTransportControlsSession lastSession;
    static double lastRaw = -1;
    static bool lastPlaying;
    static bool stale;
    static DateTimeOffset lastUpdated;
    static DateTimeOffset rawSeen;
    static GlobalSystemMediaTransportControlsSessionMediaProperties props;
    static int propsAge;
    static int coarse;
    static double lo, hi = 1000, tickRaw = -1;
    static DateTimeOffset tickAt, changedAt;

    static void Tick(double raw, DateTimeOffset at)
    {
        if (raw % 1000 != 0)
        {
            coarse = 0;
            tickRaw = -1;
            return;
        }
        if ((at - changedAt).TotalMilliseconds < 300)
            return;
        double gap = (at - tickAt).TotalMilliseconds, step = raw - tickRaw;
        if (tickRaw < 0 || gap < 500 || gap > 1500 || step < 0 || step > 2000)
        {
            lo = 0;
            hi = 1000;
        }
        else
        {
            coarse++;
            bool locked = hi - lo < 100;
            double d = gap - step;
            lo = Math.Max(lo + d, 0);
            hi = Math.Min(hi + d, 1000);
            if (lo > hi)
            {
                if (locked && lo - hi < 40)
                    lo = hi = (lo + hi) / 2;
                else
                {
                    lo = 0;
                    hi = 1000;
                }
            }
        }
        tickRaw = raw;
        tickAt = at;
    }

    static T Wait<T>(IAsyncOperation<T> op)
    {
        using (var done = new ManualResetEvent(false))
        {
            op.Completed = (o, status) => { try { done.Set(); } catch (ObjectDisposedException) { } };
            if (!done.WaitOne(3000))
            {
                op.Cancel();
                throw new TimeoutException();
            }
        }
        if (op.Status != AsyncStatus.Completed)
            throw new InvalidOperationException();
        return op.GetResults();
    }

    static bool Playing(GlobalSystemMediaTransportControlsSession s)
    {
        return s.GetPlaybackInfo().PlaybackStatus == GlobalSystemMediaTransportControlsSessionPlaybackStatus.Playing;
    }

    static GlobalSystemMediaTransportControlsSession Pick(GlobalSystemMediaTransportControlsSessionManager manager)
    {
        var current = manager.GetCurrentSession();
        if (current != null && Playing(current))
            return current;
        foreach (var s in manager.GetSessions())
        {
            if (Playing(s))
                return s;
        }
        return current;
    }

    static string Poll(GlobalSystemMediaTransportControlsSessionManager manager)
    {
        var session = Pick(manager);
        if (session == null)
        {
            lastApp = null;
            lastSession = null;
            props = null;
            return "{\"s\":0}";
        }

        var info = session.GetPlaybackInfo();
        var timeline = session.GetTimelineProperties();
        bool playing = info.PlaybackStatus == GlobalSystemMediaTransportControlsSessionPlaybackStatus.Playing;
        string app = session.SourceAppUserModelId;
        double duration = (timeline.EndTime - timeline.StartTime).TotalMilliseconds;
        double raw = (timeline.Position - timeline.StartTime).TotalMilliseconds;
        var updated = timeline.LastUpdatedTime;

        bool first = app != lastApp;
        bool switched = !ReferenceEquals(session, lastSession);
        lastSession = session;
        if (first || switched || props == null || raw < lastRaw - 1500 || ++propsAge >= 6)
        {
            props = Wait(session.TryGetMediaPropertiesAsync());
            propsAge = 0;
        }
        if (props == null || string.IsNullOrWhiteSpace(props.Title))
            return "{\"s\":0}";
        var now = DateTimeOffset.Now;

        if (first || playing != lastPlaying)
        {
            if (first)
                coarse = 0;
            tickRaw = -1;
            lo = 0;
            hi = 1000;
            changedAt = now;
        }
        else if (playing && !stale && updated != lastUpdated && updated.Year > 2000)
        {
            Tick(raw, updated);
        }

        if (first)
        {
            stale = false;
            rawSeen = now;
        }
        else if (raw != lastRaw)
        {
            rawSeen = now;
            if (updated == lastUpdated)
                stale = true;
        }
        else if (playing != lastPlaying)
        {
            rawSeen = now;
        }
        lastApp = app;
        lastRaw = raw;
        lastPlaying = playing;
        lastUpdated = updated;

        var basis = updated.Year > 2000 && !stale ? updated : rawSeen;
        double phase = coarse >= 2 && !stale ? (lo + hi) / 2 : 0;
        double position = raw + phase;
        if (playing)
        {
            double rate = info.PlaybackRate.HasValue ? info.PlaybackRate.Value : 1.0;
            double ago = (now - basis).TotalMilliseconds;
            if (ago > 0 && ago < 21600000)
                position += ago * rate;
        }
        if (duration > 0 && position > duration)
            position = duration;
        if (position < 0)
            position = 0;

        var sb = new StringBuilder(256);
        sb.Append("{\"s\":1,\"t\":");
        Str(sb, props.Title);
        sb.Append(",\"a\":");
        Str(sb, props.Artist);
        sb.Append(",\"al\":");
        Str(sb, props.AlbumTitle);
        sb.Append(",\"d\":").Append(((long)Math.Max(0, duration)).ToString(CultureInfo.InvariantCulture));
        sb.Append(",\"p\":").Append(((long)position).ToString(CultureInfo.InvariantCulture));
        sb.Append(",\"pl\":").Append(playing ? "true" : "false");
        sb.Append(",\"raw\":").Append(((long)raw).ToString(CultureInfo.InvariantCulture));
        sb.Append(",\"age\":").Append((updated.Year > 2000 ? (long)(now - updated).TotalMilliseconds : -1).ToString(CultureInfo.InvariantCulture));
        sb.Append(",\"stale\":").Append(stale ? "true" : "false");
        sb.Append(",\"ph\":").Append((coarse >= 2 && !stale ? (long)phase : -1).ToString(CultureInfo.InvariantCulture));
        sb.Append(",\"lk\":").Append(hi - lo < 100 ? "true" : "false");
        sb.Append(",\"app\":");
        Str(sb, session.SourceAppUserModelId);
        sb.Append('}');
        return sb.ToString();
    }

    static void Str(StringBuilder sb, string s)
    {
        sb.Append('"');
        if (s != null)
        {
            foreach (char c in s)
            {
                switch (c)
                {
                    case '"': sb.Append("\\\""); break;
                    case '\\': sb.Append("\\\\"); break;
                    case '\n': sb.Append("\\n"); break;
                    case '\r': sb.Append("\\r"); break;
                    case '\t': sb.Append("\\t"); break;
                    default:
                        if (c < 0x20)
                            sb.Append("\\u").Append(((int)c).ToString("x4"));
                        else
                            sb.Append(c);
                        break;
                }
            }
        }
        sb.Append('"');
    }
}
