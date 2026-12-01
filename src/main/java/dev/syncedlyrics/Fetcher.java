package dev.syncedlyrics;

import com.google.gson.JsonArray;
import com.google.gson.JsonElement;
import com.google.gson.JsonObject;
import com.google.gson.JsonParser;
import net.fabricmc.loader.api.FabricLoader;

import java.io.IOException;
import java.net.URI;
import java.net.URLEncoder;
import java.net.http.HttpClient;
import java.net.http.HttpRequest;
import java.net.http.HttpResponse;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.nio.file.StandardCopyOption;
import java.security.MessageDigest;
import java.security.NoSuchAlgorithmException;
import java.text.Normalizer;
import java.time.Duration;
import java.util.ArrayList;
import java.util.HexFormat;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.concurrent.CompletableFuture;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

public final class Fetcher {
	private static final String API = "https://lrclib.net/api/";
	private static final long MISS_RETRY = Duration.ofDays(3).toMillis();
	private static final Pattern NOISE = Pattern.compile("\\s*[(\\[][^)\\]]*(official|video|audio|lyric|visuali[sz]er|hd|4k|mv|live|remaster|explicit|clean|version)[^)\\]]*[)\\]]", Pattern.CASE_INSENSITIVE);
	private static final Pattern DASH_NOISE = Pattern.compile("\\s+-\\s+[^-]*(remaster|version|edit|mix|live|mono|stereo)[^-]*$", Pattern.CASE_INSENSITIVE);

	private static final Pattern ALBUM_IN_ARTIST = Pattern.compile("(.+?)\\s+[\\u2014\\u2013]\\s+(.+)");

	private static final ExecutorService POOL = Executors.newSingleThreadExecutor(r -> {
		Thread t = new Thread(r, "SyncedLyrics fetch");
		t.setDaemon(true);
		return t;
	});
	private static final HttpClient HTTP = HttpClient.newBuilder()
			.connectTimeout(Duration.ofSeconds(8))
			.followRedirects(HttpClient.Redirect.NORMAL)
			.build();

	private static volatile Media.Track wanted;
	private static Media.Track job;

	private Fetcher() {}

	public static CompletableFuture<Lyrics> fetch(Media.Track track, long duration) {
		wanted = track;
		return CompletableFuture.supplyAsync(() -> load(track, duration), POOL).exceptionally(e -> {
			SyncedLyrics.LOG.warn("Lyrics lookup failed", e);
			return Lyrics.FAILED;
		});
	}

	private static Lyrics load(Media.Track track, long duration) {
		if (!track.equals(wanted))
			return Lyrics.FAILED;
		job = track;
		Path file = cacheDir().resolve(hash("v2\n" + track.title() + "\n" + track.artist() + "\n" + track.album()) + ".json");
		JsonObject cached = readCache(file);
		if (cached != null) {
			boolean miss = !cached.has("synced") && !cached.has("plain");
			if (!miss || System.currentTimeMillis() - cached.get("time").getAsLong() < MISS_RETRY) {
				try {
					return parse(cached, duration);
				} catch (RuntimeException e) {
					SyncedLyrics.LOG.warn("Bad lyrics cache entry, fetching again");
				}
			}
		}
		JsonObject found;
		try {
			found = find(track, duration);
		} catch (IOException e) {
			SyncedLyrics.LOG.warn("Lyrics lookup failed for {} - {}: {}", track.artist(), track.title(), e.toString());
			return Lyrics.FAILED;
		} catch (InterruptedException e) {
			Thread.currentThread().interrupt();
			return Lyrics.FAILED;
		}
		JsonObject entry = new JsonObject();
		entry.addProperty("time", System.currentTimeMillis());
		if (found != null) {
			if (text(found, "syncedLyrics") != null)
				entry.addProperty("synced", text(found, "syncedLyrics"));
			if (text(found, "plainLyrics") != null)
				entry.addProperty("plain", text(found, "plainLyrics"));
		}
		try {
			Files.createDirectories(file.getParent());
			Path tmp = file.resolveSibling(file.getFileName() + ".tmp");
			Files.writeString(tmp, entry.toString());
			Files.move(tmp, file, StandardCopyOption.REPLACE_EXISTING, StandardCopyOption.ATOMIC_MOVE);
		} catch (IOException e) {
			SyncedLyrics.LOG.warn("Could not write lyrics cache", e);
		}
		return parse(entry, duration);
	}

	private static Lyrics parse(JsonObject entry, long duration) {
		if (entry.has("synced")) {
			Lyrics l = Lyrics.synced(entry.get("synced").getAsString(), duration);
			if (!l.isEmpty())
				return l;
		}
		if (entry.has("plain"))
			return Lyrics.plain(entry.get("plain").getAsString(), duration);
		return Lyrics.EMPTY;
	}

	private static JsonObject find(Media.Track t, long duration) throws IOException, InterruptedException {
		String title = t.title();
		String artist = t.artist();
		String album = t.album();
		Matcher split = ALBUM_IN_ARTIST.matcher(artist);
		if (album.isEmpty() && split.matches()) {
			artist = split.group(1).trim();
			album = split.group(2).trim();
		}
		String fixedTitle = Lyrics.uncensor(fold(title));
		String fixedArtist = fold(artist).replaceAll("(?i)\\s*-\\s*topic$", "").replaceAll("(?i)vevo$", "").trim();
		String fixedAlbum = fold(album);
		String cleanTitle = clean(fixedTitle);
		String mainArtist = fixedArtist.split("(?i)\\s*(,|&|\\bx\\b|\\bfeat\\.?|\\bft\\.?|\\bwith\\b)\\s*")[0].trim();
		String seconds = Long.toString(Math.round(duration / 1000.0));

		List<Map<String, String>> gets = new ArrayList<>();
		if (duration > 0 && !fixedArtist.isEmpty() && !fixedAlbum.isEmpty())
			gets.add(query("track_name", fixedTitle, "artist_name", fixedArtist, "album_name", fixedAlbum, "duration", seconds));
		if (duration > 0 && !artist.isEmpty() && !album.isEmpty() && !(title.equals(fixedTitle) && artist.equals(fixedArtist) && album.equals(fixedAlbum)))
			gets.add(query("track_name", title, "artist_name", artist, "album_name", album, "duration", seconds));
		IOException error = null;
		for (Map<String, String> q : gets) {
			JsonElement got;
			try {
				got = get("get", q);
			} catch (IOException e) {
				error = e;
				continue;
			}
			if (got != null && got.isJsonObject() && usable(got.getAsJsonObject()))
				return got.getAsJsonObject();
		}

		List<Map<String, String>> tries = new ArrayList<>();
		if (!fixedArtist.isEmpty())
			tries.add(query("track_name", cleanTitle, "artist_name", fixedArtist));
		if (!mainArtist.isEmpty() && !mainArtist.equals(fixedArtist))
			tries.add(query("track_name", cleanTitle, "artist_name", mainArtist));
		if (!artist.isEmpty() && !(title.equals(cleanTitle) && artist.equals(fixedArtist)))
			tries.add(query("track_name", title, "artist_name", artist));
		int dash = cleanTitle.indexOf(" - ");
		if (dash > 0)
			tries.add(query("track_name", cleanTitle.substring(dash + 3).trim(), "artist_name", cleanTitle.substring(0, dash).trim()));
		tries.add(query("q", (cleanTitle + " " + mainArtist).trim()));

		JsonObject best = null;
		double bestScore = Double.MAX_VALUE;
		for (Map<String, String> q : tries) {
			JsonElement res;
			try {
				res = get("search", q);
			} catch (IOException e) {
				error = e;
				continue;
			}
			if (res == null || !res.isJsonArray())
				continue;
			for (JsonElement e : res.getAsJsonArray()) {
				if (!e.isJsonObject())
					continue;
				double score = score(e.getAsJsonObject(), duration);
				if (score < bestScore) {
					bestScore = score;
					best = e.getAsJsonObject();
				}
			}
			if (bestScore < 2)
				return best;
		}
		if (best == null && error != null)
			throw error;
		return best;
	}

	private static double score(JsonObject o, long duration) {
		if (!usable(o))
			return Double.MAX_VALUE;
		double diff = 0;
		if (duration > 0 && o.has("duration") && !o.get("duration").isJsonNull()) {
			diff = Math.abs(o.get("duration").getAsDouble() - duration / 1000.0);
			if (diff > 15)
				return Double.MAX_VALUE;
		}
		return diff + (diff > 3 ? 40 : 0) + (text(o, "syncedLyrics") != null ? 0 : 30);
	}

	private static String fold(String s) {
		return Normalizer.normalize(s, Normalizer.Form.NFD).replaceAll("\\p{M}", "");
	}

	private static boolean usable(JsonObject o) {
		return text(o, "syncedLyrics") != null || text(o, "plainLyrics") != null;
	}

	private static String text(JsonObject o, String key) {
		JsonElement e = o.get(key);
		if (e == null || e.isJsonNull())
			return null;
		String s = e.getAsString();
		return s.isBlank() ? null : s;
	}

	private static String clean(String title) {
		String s = NOISE.matcher(title).replaceAll("");
		s = DASH_NOISE.matcher(s).replaceAll("");
		s = s.replaceAll("(?i)\\s*(feat\\.?|ft\\.?)\\s.*$", "");
		return s.trim().isEmpty() ? title : s.trim();
	}

	private static Map<String, String> query(String... kv) {
		Map<String, String> m = new LinkedHashMap<>();
		for (int i = 0; i < kv.length; i += 2)
			m.put(kv[i], kv[i + 1]);
		return m;
	}

	private static JsonElement get(String path, Map<String, String> params) throws IOException, InterruptedException {
		if (!job.equals(wanted))
			throw new IOException("track changed");
		StringBuilder url = new StringBuilder(API).append(path).append('?');
		params.forEach((k, v) -> url.append(k).append('=').append(URLEncoder.encode(v, StandardCharsets.UTF_8)).append('&'));
		url.setLength(url.length() - 1);
		HttpRequest req = HttpRequest.newBuilder(URI.create(url.toString()))
				.timeout(Duration.ofSeconds(15))
				.header("User-Agent", "SyncedLyrics/1.0 (Minecraft Fabric mod)")
				.header("Accept", "application/json")
				.GET()
				.build();
		HttpResponse<String> res = HTTP.send(req, HttpResponse.BodyHandlers.ofString(StandardCharsets.UTF_8));
		if (res.statusCode() == 404)
			return null;
		if (res.statusCode() != 200)
			throw new IOException("HTTP " + res.statusCode() + " from " + path);
		try {
			return JsonParser.parseString(res.body());
		} catch (RuntimeException e) {
			throw new IOException("Bad response from " + path);
		}
	}

	private static JsonObject readCache(Path file) {
		if (!Files.exists(file))
			return null;
		try {
			JsonElement e = JsonParser.parseString(Files.readString(file));
			if (!e.isJsonObject())
				return null;
			JsonElement time = e.getAsJsonObject().get("time");
			return time != null && time.isJsonPrimitive() && time.getAsJsonPrimitive().isNumber() ? e.getAsJsonObject() : null;
		} catch (IOException | RuntimeException e) {
			return null;
		}
	}

	private static Path cacheDir() {
		return FabricLoader.getInstance().getGameDir().resolve("syncedlyrics").resolve("cache");
	}

	private static String hash(String s) {
		try {
			return HexFormat.of().formatHex(MessageDigest.getInstance("SHA-1").digest(s.toLowerCase(Locale.ROOT).getBytes(StandardCharsets.UTF_8)));
		} catch (NoSuchAlgorithmException e) {
			throw new IllegalStateException(e);
		}
	}
}
