package dev.syncedlyrics;

import java.util.ArrayList;
import java.util.Comparator;
import java.util.List;
import java.util.Locale;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

public final class Lyrics {
	public record Word(String text, long start, long end, long hold) {}

	public record Line(long start, long end, String text, List<Word> words) {}

	public static final Lyrics EMPTY = new Lyrics(List.of(), false);
	public static final Lyrics FAILED = new Lyrics(List.of(), false);

	private static final Pattern STAMP = Pattern.compile("\\[(\\d{1,5}):(\\d{1,2}(?:[.:]\\d{1,3})?)]");
	private static final Pattern WORD_STAMP = Pattern.compile("<(\\d{1,5}):(\\d{1,2}(?:[.:]\\d{1,3})?)>");
	private static final Pattern OFFSET = Pattern.compile("\\[offset:\\s*([+-]?\\d{1,7})\\s*]", Pattern.CASE_INSENSITIVE);

	public final List<Line> lines;
	public final boolean synced;

	private Lyrics(List<Line> lines, boolean synced) {
		this.lines = lines;
		this.synced = synced;
	}

	public boolean isEmpty() {
		return lines.isEmpty();
	}

	public int indexAt(double t) {
		int lo = 0, hi = lines.size() - 1, found = -1;
		while (lo <= hi) {
			int mid = (lo + hi) >>> 1;
			if (lines.get(mid).start <= t) {
				found = mid;
				lo = mid + 1;
			} else {
				hi = mid - 1;
			}
		}
		return found;
	}

	private record Raw(long time, String text) {}

	public static Lyrics synced(String lrc, long duration) {
		long offset = 0;
		List<Raw> raws = new ArrayList<>();
		for (String row : lrc.split("\\r?\\n")) {
			Matcher om = OFFSET.matcher(row);
			if (om.find()) {
				offset = Long.parseLong(om.group(1));
				continue;
			}
			Matcher m = STAMP.matcher(row);
			List<Long> times = new ArrayList<>();
			int end = 0;
			while (m.find() && m.start() == end) {
				times.add(time(m.group(1), m.group(2)));
				end = m.end();
			}
			String text = row.substring(end).trim();
			for (long t : times)
				raws.add(new Raw(t, text));
		}
		if (raws.isEmpty())
			return EMPTY;
		raws.sort(Comparator.comparingLong(Raw::time));
		double[] rates = rates(raws);
		List<Line> lines = new ArrayList<>(raws.size());
		for (int i = 0; i < raws.size(); i++) {
			Raw r = raws.get(i);
			long start = r.time - offset;
			long next = i + 1 < raws.size() ? raws.get(i + 1).time - offset : Math.max(start + 5000, duration);
			lines.add(line(start, next, r.text, rates[i]));
		}
		return trim(lines, true);
	}

	private static double[] rates(List<Raw> raws) {
		int n = raws.size();
		double[] own = new double[n];
		List<Double> all = new ArrayList<>();
		for (int i = 0; i < n; i++) {
			own[i] = Double.NaN;
			if (i + 1 == n)
				continue;
			int chars = WORD_STAMP.matcher(raws.get(i).text).replaceAll("").trim().replaceAll("\\s+", " ").length();
			if (chars >= 12) {
				own[i] = (double) (raws.get(i + 1).time - raws.get(i).time) / chars;
				all.add(own[i]);
			}
		}
		double song = quarter(all, 65);
		double[] out = new double[n];
		for (int i = 0; i < n; i++) {
			List<Double> near = new ArrayList<>();
			for (int j = Math.max(0, i - 2); j <= Math.min(n - 1, i + 2); j++) {
				if (!Double.isNaN(own[j]) && Math.abs(raws.get(j).time - raws.get(i).time) < 25000)
					near.add(own[j]);
			}
			out[i] = near.size() >= 3 ? quarter(near, song) : song;
		}
		return out;
	}

	private static double quarter(List<Double> values, double fallback) {
		if (values.size() < 3)
			return fallback;
		values.sort(null);
		return Math.clamp(values.get(values.size() / 4), 35.0, 90.0);
	}

	private static final String[] ROOTS = {"motherfuck", "fuck", "shit", "bitch", "nigga", "nigger", "cunt", "pussy", "whore", "slut", "faggot", "bastard", "asshole", "dick"};
	private static final String[] WHOLE = {"ass", "fag", "hoe", "hoes", "fags"};

	public static String censor(String word) {
		String lower = word.toLowerCase(Locale.ROOT);
		if (lower.length() != word.length())
			return word;
		for (String root : ROOTS) {
			int at = lower.indexOf(root);
			if (at >= 0) {
				if (root.equals("motherfuck"))
					return star(word, at + 6, 4);
				return star(word, at, root.length());
			}
		}
		String letters = lower.replaceAll("[^a-z]", "");
		for (String w : WHOLE) {
			if (letters.equals(w)) {
				int at = lower.indexOf(w.charAt(0));
				return star(word, at, w.length());
			}
		}
		return word;
	}

	private static final String[] ENDINGS = {"ers", "ing", "as", "er", "in", "ed", "es", "s", "a", "y", "z", ""};

	public static String uncensor(String text) {
		if (text.indexOf('*') < 0)
			return text;
		StringBuilder out = new StringBuilder();
		for (String part : text.split("(?<=\\s)|(?=\\s)"))
			out.append(part.indexOf('*') < 0 ? part : fill(part));
		return out.toString();
	}

	private static String fill(String word) {
		String lower = word.toLowerCase(Locale.ROOT);
		if (lower.length() != word.length())
			return word;
		String letters = lower.replaceAll("[^a-z*]+$", "");
		String best = word;
		int bestRank = 0;
		for (String[] list : new String[][] {ROOTS, WHOLE}) {
			for (String root : list) {
				for (String end : ENDINGS) {
					String c = root + end;
					for (int at = 0; at + c.length() <= lower.length(); at++) {
						if (!fits(lower, c, at))
							continue;
						StringBuilder sb = new StringBuilder(word);
						for (int i = 0; i < c.length(); i++) {
							if (sb.charAt(at + i) == '*')
								sb.setCharAt(at + i, c.charAt(i));
						}
						if (sb.indexOf("*") >= 0)
							continue;
						int rank = at == 0 && c.length() == letters.length() ? 3 : at == 0 ? 2 : 1;
						if (rank > bestRank) {
							bestRank = rank;
							best = sb.toString();
						}
					}
				}
			}
		}
		return best;
	}

	private static boolean fits(String word, String c, int at) {
		boolean star = false;
		for (int i = 0; i < c.length(); i++) {
			char w = word.charAt(at + i);
			if (w == '*')
				star = true;
			else if (w != c.charAt(i))
				return false;
		}
		return star;
	}

	private static String star(String word, int at, int len) {
		int keep = len <= 3 ? 1 : 2;
		int stars = Math.max(1, Math.min(2, len - keep - 1));
		StringBuilder sb = new StringBuilder(word);
		for (int i = 0; i < stars; i++)
			sb.setCharAt(at + keep + i, '*');
		return sb.toString();
	}

	public static Lyrics plain(String text, long duration) {
		List<String> rows = new ArrayList<>();
		for (String row : text.split("\\r?\\n")) {
			if (!row.isBlank())
				rows.add(row.trim());
		}
		if (rows.isEmpty())
			return EMPTY;
		long total = duration > 0 ? duration : rows.size() * 3500L;
		double step = (double) total / rows.size();
		List<Line> lines = new ArrayList<>(rows.size());
		for (int i = 0; i < rows.size(); i++)
			lines.add(line(Math.round(i * step), Math.round((i + 1) * step), rows.get(i), 65));
		return trim(lines, false);
	}

	private static Lyrics trim(List<Line> lines, boolean synced) {
		boolean any = false;
		for (Line l : lines)
			any |= !l.text.isEmpty();
		return any ? new Lyrics(List.copyOf(lines), synced) : EMPTY;
	}

	private static Line line(long start, long next, String raw, double rate) {
		List<Word> words = new ArrayList<>();
		if (WORD_STAMP.matcher(raw).find()) {
			Matcher m = WORD_STAMP.matcher(raw);
			List<Long> times = new ArrayList<>();
			List<String> parts = new ArrayList<>();
			int pos = 0;
			long at = start;
			while (m.find()) {
				String chunk = raw.substring(pos, m.start());
				if (!chunk.isBlank()) {
					times.add(at);
					parts.add(chunk);
				}
				at = time(m.group(1), m.group(2));
				pos = m.end();
			}
			String tail = raw.substring(pos);
			long tailEnd = -1;
			if (!tail.isBlank()) {
				times.add(at);
				parts.add(tail);
			} else {
				tailEnd = at;
			}
			StringBuilder text = new StringBuilder();
			for (int i = 0; i < parts.size(); i++) {
				String p = parts.get(i);
				if (i == 0)
					p = p.stripLeading();
				if (i == parts.size() - 1)
					p = p.stripTrailing();
				long s = times.get(i);
				long e = i + 1 < parts.size() ? times.get(i + 1) : tailEnd > s ? tailEnd : Math.min(next, s + 800);
				e = Math.max(e, s + 1);
				words.add(new Word(p, s, e, e));
				text.append(p);
			}
			return new Line(start, next, text.toString(), List.copyOf(words));
		}

		String text = raw.trim().replaceAll("\\s+", " ");
		if (text.isEmpty())
			return new Line(start, next, "", List.of());
		String[] split = text.split(" ");
		int chars = text.length();
		long span = Math.clamp(Math.min(Math.round((next - start) * 0.9), Math.round(chars * rate)), 200L, 6000L);
		int before = 0;
		for (int i = 0; i < split.length; i++) {
			String w = i + 1 < split.length ? split[i] + " " : split[i];
			long s = start + span * before / chars;
			before += w.length();
			long e = Math.max(start + span * before / chars, s + 1);
			long hold = i + 1 == split.length && next - e >= 600 ? Math.min(next - 100, e + 2500) : e;
			words.add(new Word(w, s, e, hold));
		}
		return new Line(start, next, text, List.copyOf(words));
	}

	private static long time(String min, String sec) {
		return Math.round((Long.parseLong(min) * 60 + Double.parseDouble(sec.replace(':', '.'))) * 1000);
	}
}
