package dev.syncedlyrics;

import com.google.gson.JsonObject;
import com.google.gson.JsonParser;
import net.fabricmc.loader.api.FabricLoader;

import java.io.BufferedReader;
import java.io.IOException;
import java.io.InputStream;
import java.io.InputStreamReader;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.Arrays;

public final class Media {
	public record Track(String title, String artist, String album) {}

	public record Sample(Track track, long duration, long pos, long at, boolean playing, long raw, long age, boolean stale, String app, long phase, boolean locked) {
		public Sample(Track track, long duration, long pos, long at, boolean playing) {
			this(track, duration, pos, at, playing, pos, -1, false, "", -1, false);
		}
	}

	private static volatile Sample sample;
	private static volatile Process process;
	private static volatile boolean running;

	private static Sample last;
	private static Track lastTrack;
	private static double base;
	private static long baseAt;
	private static boolean playing;

	private Media() {}

	public static void start() {
		if (running || !System.getProperty("os.name").toLowerCase().contains("windows"))
			return;
		running = true;
		Thread t = new Thread(Media::loop, "SyncedLyrics media");
		t.setDaemon(true);
		t.start();
		Runtime.getRuntime().addShutdownHook(new Thread(Media::stop));
	}

	public static void stop() {
		running = false;
		Process p = process;
		if (p != null)
			p.destroy();
	}

	public static Sample sample() {
		return sample;
	}

	public static double position(Sample s) {
		long now = System.nanoTime();
		if (s == null || s.track == null) {
			last = null;
			lastTrack = null;
			return 0;
		}
		if (s != last) {
			double actual = s.pos + (s.playing ? (now - s.at) / 1e6 : 0);
			double predicted = base + (playing ? (now - baseAt) / 1e6 : 0);
			double diff = actual - predicted;
			if (last == null || s.track != lastTrack || s.playing != playing || Math.abs(diff) > 1500)
				base = actual;
			else
				base = predicted + diff * 0.3;
			baseAt = now;
			playing = s.playing;
			last = s;
			lastTrack = s.track;
		}
		return base + (playing ? (now - baseAt) / 1e6 : 0);
	}

	private static void loop() {
		while (running) {
			Path exe = helper();
			if (exe != null) {
				try {
					Process p = new ProcessBuilder(exe.toString())
							.redirectError(ProcessBuilder.Redirect.DISCARD)
							.start();
					process = p;
					if (!running)
						p.destroy();
					try (BufferedReader r = new BufferedReader(new InputStreamReader(p.getInputStream(), StandardCharsets.UTF_8))) {
						String line;
						while ((line = r.readLine()) != null)
							read(line);
					} finally {
						p.destroy();
					}
				} catch (IOException e) {
					SyncedLyrics.LOG.warn("Media helper failed", e);
				}
			}
			sample = null;
			if (!running)
				return;
			try {
				Thread.sleep(5000);
			} catch (InterruptedException e) {
				return;
			}
		}
	}

	private static void read(String line) {
		long now = System.nanoTime();
		try {
			parse(JsonParser.parseString(line).getAsJsonObject(), now);
		} catch (RuntimeException e) {
			SyncedLyrics.LOG.debug("Bad helper line: {}", line);
		}
	}

	private static void parse(JsonObject o, long now) {
		if (o.get("s").getAsInt() == 0) {
			sample = new Sample(null, 0, 0, now, false);
			return;
		}
		Track t = new Track(o.get("t").getAsString().trim(), o.get("a").getAsString().trim(), o.get("al").getAsString().trim());
		Sample prev = sample;
		if (prev != null && t.equals(prev.track))
			t = prev.track;
		sample = new Sample(t, o.get("d").getAsLong(), o.get("p").getAsLong(), now, o.get("pl").getAsBoolean(),
				o.has("raw") ? o.get("raw").getAsLong() : -1, o.has("age") ? o.get("age").getAsLong() : -1,
				o.has("stale") && o.get("stale").getAsBoolean(), o.has("app") ? o.get("app").getAsString() : "",
				o.has("ph") ? o.get("ph").getAsLong() : -1, o.has("lk") && o.get("lk").getAsBoolean());
	}

	private static Path helper() {
		Path dir = FabricLoader.getInstance().getGameDir().resolve("syncedlyrics");
		Path exe = dir.resolve("SyncedLyricsHelper.exe");
		try (InputStream in = Media.class.getResourceAsStream("/helper/SyncedLyricsHelper.exe")) {
			if (in != null) {
				byte[] bundled = in.readAllBytes();
				if (!Files.exists(exe) || !Arrays.equals(bundled, Files.readAllBytes(exe))) {
					Files.createDirectories(dir);
					Files.write(exe, bundled);
				}
			}
		} catch (IOException e) {
			SyncedLyrics.LOG.warn("Could not unpack media helper", e);
		}
		if (Files.exists(exe))
			return exe;
		SyncedLyrics.LOG.warn("Media helper not found at {}", exe);
		return null;
	}
}
