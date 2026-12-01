package dev.syncedlyrics;

import net.minecraft.client.DeltaTracker;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.Font;
import net.minecraft.client.gui.GuiGraphics;

import java.util.ArrayList;
import java.util.List;
import java.util.Locale;

public final class TimingHud {
	private TimingHud() {}

	public static void render(GuiGraphics graphics, DeltaTracker delta) {
		Config cfg = Config.get();
		if (!cfg.debug)
			return;
		Minecraft mc = Minecraft.getInstance();
		Font font = mc.font;
		List<String> lines = new ArrayList<>();
		lines.add("Synced Lyrics timing");
		Media.Sample s = Media.sample();
		if (s == null || s.track() == null) {
			lines.add("no media playing");
		} else {
			String app = s.app();
			int cut = app.indexOf('_');
			lines.add("app: " + (cut > 0 ? app.substring(0, cut) : app) + (s.playing() ? "" : " (paused)"));
			lines.add("track: " + s.track().artist() + " - " + s.track().title());
			lines.add(String.format(Locale.ROOT, "player: %.3fs, updated %s%s", s.raw() / 1000.0, s.age() < 0 ? "never" : s.age() + " ms ago", s.stale() ? ", stale" : ""));
			if (s.phase() >= 0)
				lines.add("whole seconds, adding " + s.phase() + " ms (" + (s.locked() ? "locked" : "estimating") + ")");
			lines.add(String.format(Locale.ROOT, "clock: %.2fs (offset %+d ms, lead 80 ms)", LyricsRenderer.time() / 1000.0, cfg.offset(s.app())));
			Lyrics lyrics = LyricsRenderer.lyrics();
			if (lyrics.isEmpty()) {
				lines.add("lyrics: none or loading");
			} else {
				double t = LyricsRenderer.time();
				int i = lyrics.indexAt(t);
				String kind = lyrics.synced ? "synced" : "plain";
				if (i < 0) {
					lines.add(String.format(Locale.ROOT, "lyrics: %s, first line at %.2fs", kind, lyrics.lines.get(0).start() / 1000.0));
				} else {
					Lyrics.Line line = lyrics.lines.get(i);
					lines.add(String.format(Locale.ROOT, "lyrics: %s, line %d/%d at %.2fs (%.2fs in)", kind, i + 1, lyrics.lines.size(), line.start() / 1000.0, (t - line.start()) / 1000.0));
					if (i + 1 < lyrics.lines.size())
						lines.add(String.format(Locale.ROOT, "next line at %.2fs", lyrics.lines.get(i + 1).start() / 1000.0));
				}
			}
		}
		int width = 0;
		for (String l : lines)
			width = Math.max(width, font.width(l));
		int x = 4, y = 4, h = font.lineHeight + 1;
		graphics.fill(x - 2, y - 2, x + width + 2, y + lines.size() * h + 1, 0x90000000);
		for (String l : lines) {
			graphics.drawString(font, l, x, y, 0xFFFFFFFF, true);
			y += h;
		}
	}
}
