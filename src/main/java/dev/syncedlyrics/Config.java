package dev.syncedlyrics;

import com.google.gson.Gson;
import com.google.gson.GsonBuilder;
import com.google.gson.JsonParseException;
import net.fabricmc.loader.api.FabricLoader;

import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;

public class Config {
	public enum Style { WORD, LETTER, LINE }
	public enum Effect { SHADOW, GLOW, NONE }
	public enum Layout { LINES, SCATTER }

	public boolean enabled = true;
	public Layout layout = Layout.LINES;
	public double distance = 4.0;
	public double height = 0.0;
	public double scale = 1.0;
	public int color = 0xFFFFFF;
	public boolean wordColors = true;
	public boolean censor = false;
	public boolean karaoke = false;
	public boolean debug = false;
	public Style style = Style.WORD;
	public Effect effect = Effect.SHADOW;
	public int maxLines = 3;
	public int offsetMs = 0;
	public int appleOffsetMs = 1050;

	private static final Gson GSON = new GsonBuilder().setPrettyPrinting().create();
	private static Config instance = new Config();

	public static boolean apple(String app) {
		return app != null && app.startsWith("AppleInc.AppleMusic");
	}

	public int offset(String app) {
		return apple(app) ? appleOffsetMs : offsetMs;
	}

	public static Config get() {
		return instance;
	}

	private static Path path() {
		return FabricLoader.getInstance().getConfigDir().resolve("syncedlyrics.json");
	}

	public static void load() {
		Path p = path();
		if (Files.exists(p)) {
			try {
				Config c = GSON.fromJson(Files.readString(p), Config.class);
				if (c != null)
					instance = c;
			} catch (IOException | JsonParseException e) {
				SyncedLyrics.LOG.warn("Could not read config, using defaults", e);
				return;
			}
		}
		save();
	}

	public static void save() {
		Config c = instance;
		Config d = new Config();
		if (Double.isNaN(c.distance))
			c.distance = d.distance;
		if (Double.isNaN(c.height))
			c.height = d.height;
		if (Double.isNaN(c.scale))
			c.scale = d.scale;
		c.distance = Math.clamp(c.distance, 1.0, 32.0);
		c.height = Math.clamp(c.height, -8.0, 8.0);
		c.scale = Math.clamp(c.scale, 0.1, 8.0);
		c.maxLines = Math.clamp(c.maxLines, 1, 8);
		c.offsetMs = Math.clamp(c.offsetMs, -10000, 10000);
		c.appleOffsetMs = Math.clamp(c.appleOffsetMs, -10000, 10000);
		c.color &= 0xFFFFFF;
		if (c.style == null)
			c.style = Style.WORD;
		if (c.layout == null)
			c.layout = Layout.LINES;
		if (c.effect == null)
			c.effect = Effect.SHADOW;
		try {
			Files.writeString(path(), GSON.toJson(c));
		} catch (IOException e) {
			SyncedLyrics.LOG.warn("Could not save config", e);
		}
	}
}
