package dev.syncedlyrics;

import com.mojang.blaze3d.vertex.PoseStack;
import com.mojang.math.Axis;
import net.fabricmc.fabric.api.client.rendering.v1.world.WorldRenderContext;
import net.minecraft.client.Camera;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.Font;
import net.minecraft.client.renderer.LightTexture;
import net.minecraft.client.renderer.SubmitNodeCollector;
import net.minecraft.locale.Language;
import net.minecraft.network.chat.FormattedText;
import net.minecraft.network.chat.Style;
import net.minecraft.util.FormattedCharSequence;
import net.minecraft.world.level.ClipContext;
import net.minecraft.world.phys.BlockHitResult;
import net.minecraft.world.phys.HitResult;
import net.minecraft.world.phys.Vec3;
import net.minecraft.world.phys.shapes.CollisionContext;
import org.joml.Vector3fc;

import java.util.ArrayList;
import java.util.HashMap;
import java.util.HashSet;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Objects;
import java.util.Random;
import java.util.Set;
import java.util.concurrent.CompletableFuture;

public final class LyricsRenderer {
	private static final float PX = 0.03f;
	private static final int MAX_WIDTH = 190;
	private static final float ROW = 11f;
	private static final float GAP = 3f;
	private static final int LEAD = 80;
	private static final float SCATTER_SCALE = 1.7f;
	private static final int PREVIEW = 600;
	private static final double GAP_DEG = 1.5;
	private static final double DIM = 0.35;
	private static final int LIGHT = LightTexture.FULL_BRIGHT;

	private static final class Unit {
		final FormattedCharSequence text;
		final float x, y, fade, phase, pivot, width;
		final int[] colors;
		final String raw;
		final int word;
		final long sung, hold;
		long start;
		Vec3 at;
		float yaw, elev;

		Unit(FormattedCharSequence text, float x, float y, long start, float fade, Vec3 at, float yaw, float elev, float phase, int[] colors, long sung, long hold, float pivot, float width, int word, String raw) {
			this.text = text;
			this.raw = raw;
			this.x = x;
			this.y = y;
			this.start = start;
			this.fade = fade;
			this.at = at;
			this.yaw = yaw;
			this.elev = elev;
			this.phase = phase;
			this.colors = colors;
			this.sung = sung;
			this.hold = hold;
			this.pivot = pivot;
			this.width = width;
			this.word = word;
		}
	}

	private record Spot(Vec3 pos, int width) {}

	private record Pick(Vec3 pos, float yaw, float elev) {}

	private static final class Placed {
		Vec3 anchor;
		float yaw;
		Vec3 from;
		float fromYaw;
		double move = 1;
		int seen;
		final List<Unit> units;
		final int rows;
		final Config.Style style;
		final List<Spot> spots;
		int target;
		double rank;
		double offset;
		double life = 1;
		boolean dying;
		long start, end;
		double speed = 1;
		double shown;
		boolean karaoke;

		Placed(Vec3 anchor, float yaw, List<Unit> units, int rows, Config.Style style, List<Spot> spots) {
			this.anchor = anchor;
			this.yaw = yaw;
			this.units = units;
			this.rows = rows;
			this.style = style;
			this.spots = spots;
		}

		boolean scatter() {
			return spots != null;
		}

		Vec3 pos() {
			return move >= 1 ? anchor : from.add(anchor.subtract(from).scale(smooth(move)));
		}

		float facing() {
			return move >= 1 ? yaw : (float) (fromYaw + wrap(yaw - fromYaw) * smooth(move));
		}

		void moveTo(Vec3 a, float y) {
			from = pos();
			fromYaw = facing();
			anchor = a;
			yaw = y;
			move = 0;
		}
	}

	private static final PoseStack POSE = new PoseStack();
	private static final List<Placed> placed = new ArrayList<>();
	private static final Random RANDOM = new Random();
	private static final String[] SUFFIXES = {"ing", "in", "ed", "es", "er", "s"};
	private static final int WHITE = 0xF4F4F4;
	private static final Map<String, int[]> COLORS = palette(
			0xFF4A4A, "love lover heart blood bleed kill murder fire burn red rose kiss hate rage devil war gun flame hell lava danger angry fight bullet heat",
			0xD13A3A, "die dead death grave",
			0x4DA6FF, "blue ocean sea sky rain water tear cry cold ice wave river lake storm freeze frozen",
			0xDDF2FF, "snow winter white angel cloud pure",
			0x6C7BFF, "night midnight moon",
			0xFFD24D, "gold golden sun sunshine shine yellow star bright diamond crown king queen rich glow light honey lemon summer",
			0x5CE65C, "green money cash grass tree envy jealous dollar bill weed leaf forest jungle garden lime",
			0xB57CFF, "purple dream magic violet heaven soul spirit galaxy space universe cosmic",
			0xFF7EB6, "pink sweet candy cherry lips pretty beautiful flower bloom petal valentine",
			0xFF9A3C, "orange sunset autumn peach tiger",
			0xB07A4A, "coffee chocolate earth dirt mud",
			0xC9D3E0, "silver chrome steel metal iron platinum",
			0x4DF0FF, "electric neon lightning thunder energy",
			0x8A8AA8, "black dark darkness shadow smoke alone lonely empty void ghost");
	private static final Map<String, int[]> FLAGS = flags(
			"paris france french", 0x3A6FE0, WHITE, 0xEF4135,
			"america american usa", 0xD8343F, WHITE, 0x4A5BC4,
			"london england britain british", 0x3A5BC8, WHITE, 0xE0303F,
			"italy rome italian", 0x2EB25A, WHITE, 0xE0404B,
			"germany berlin german", 0x777777, 0xE03030, 0xFFCE00,
			"japan tokyo", WHITE, 0xE0304A, WHITE,
			"mexico mexican", 0x2E9E5E, WHITE, 0xE03040,
			"brazil rio", 0x2EBF5E, 0xFFDF00, 0x4A6CD0,
			"jamaica", 0x2EB85A, 0xFED100, 0x777777,
			"canada toronto", 0xE0303A, WHITE, 0xE0303A,
			"spain madrid", 0xD8303A, 0xF1BF00, 0xD8303A,
			"ireland dublin irish", 0x2EB070, WHITE, 0xFF8A3E,
			"russia moscow", WHITE, 0x3A6FE0, 0xE0303A,
			"india", 0xFF9933, WHITE, 0x2EA82E,
			"nigeria lagos", 0x2EA860, WHITE, 0x2EA860,
			"china", 0xE0303A, 0xFFDE00, 0xE0303A);

	private static Media.Track track;
	private static CompletableFuture<Lyrics> pending;
	private static boolean fetched;
	private static double retryAt;
	private static Object level;
	private static Lyrics lyrics = Lyrics.EMPTY;
	private static int lastIndex = -2;
	private static double lastTime;
	private static boolean ended;
	private static double fade;
	private static long lastFrame;
	private static double clock;
	private static int budget;
	private static Set<String> lineKeys = new HashSet<>();
	private static Set<String> lastKeys = new HashSet<>();
	private static Config.Layout layout;
	private static Placed waiting;
	private static long breakAt = -1;
	private static double songTime;
	private static double zoom = 1;
	private static Vec3 ride;

	private LyricsRenderer() {}

	public static void render(WorldRenderContext context) {
		Minecraft mc = Minecraft.getInstance();
		Config cfg = Config.get();
		long now = System.nanoTime();
		double dt = lastFrame == 0 ? 0 : Math.clamp((now - lastFrame) / 1e9, 0, 0.1);
		lastFrame = now;
		clock += dt;
		zoom = Math.clamp(Math.tan(Math.toRadians(mc.options.fov().get() / 2.0)) / Math.tan(Math.toRadians(35)), 0.4, 1.25);

		if (mc.level != level) {
			level = mc.level;
			placed.clear();
			waiting = null;
			breakAt = -1;
			lastIndex = -2;
			ride = null;
		}
		if (mc.player.isPassenger()) {
			Vec3 at = mc.player.getVehicle().getPosition(mc.getDeltaTracker().getGameTimeDeltaPartialTick(true));
			if (ride != null)
				shift(at.subtract(ride));
			ride = at;
		} else {
			ride = null;
		}
		Media.Sample sample = Media.sample();
		Media.Track current = sample == null ? null : sample.track();
		if (!Objects.equals(current, track)) {
			track = current;
			lyrics = Lyrics.EMPTY;
			pending = null;
			fetched = false;
			retryAt = 0;
			dismissAll();
			lastIndex = -2;
			if (current != null)
				songTime = -1e9;
		}
		if (cfg.enabled && track != null && !fetched) {
			pending = Fetcher.fetch(track, sample.duration());
			fetched = true;
		}
		if (pending != null && pending.isDone()) {
			Lyrics got = pending.join();
			pending = null;
			lastIndex = -2;
			if (got == Lyrics.FAILED)
				retryAt = clock + 30;
			else
				lyrics = got;
		}
		if (retryAt > 0 && clock >= retryAt) {
			retryAt = 0;
			fetched = false;
		}

		boolean show = cfg.enabled && track != null && !lyrics.isEmpty();
		fade += ((show ? 1 : 0) - fade) * (1 - Math.exp(-dt * (show ? 5 : 7)));
		if (!show && fade < 0.004) {
			fade = 0;
			placed.clear();
			waiting = null;
			breakAt = -1;
			lastIndex = -2;
			return;
		}

		double t = track != null ? Media.position(sample) + cfg.offset(sample.app()) + LEAD : songTime;
		if (t < songTime && songTime - t < 1500)
			t = songTime;
		songTime = t;
		if (show) {
			advance(mc, cfg, t);
			follow(mc, cfg, t);
		}

		animate(cfg, dt);
		if (placed.isEmpty())
			return;

		Vec3 cam = context.worldState().cameraRenderState.pos;
		SubmitNodeCollector queue = context.commandQueue();
		for (Placed p : placed)
			draw(queue, cam, cfg, p, t);
	}

	static Lyrics lyrics() {
		return lyrics;
	}

	static double time() {
		return songTime;
	}

	private static void advance(Minecraft mc, Config cfg, double t) {
		double ahead = cfg.karaoke ? t + PREVIEW : t;
		int index = lyrics.indexAt(ahead);
		if (cfg.layout != layout) {
			layout = cfg.layout;
			dismissAll();
			lastIndex = -2;
		}
		due(t);
		if (index != lastIndex) {
			boolean natural = index > lastIndex && lastIndex >= -1 && ahead >= lastTime && ahead - lastTime < 1500;
			if (!natural)
				dismissAll();
			ended = false;
			if (index >= 0) {
				Lyrics.Line line = lyrics.lines.get(index);
				flush();
				if (line.text().isEmpty()) {
					breakAt = line.start();
				} else {
					int cur = lyrics.indexAt(t);
					if (!natural && cur >= 0 && cur < index && !lyrics.lines.get(cur).text().isEmpty()) {
						waiting = place(mc, cfg, lyrics.lines.get(cur), t);
						promote();
					}
					waiting = place(mc, cfg, line, t);
				}
			}
			lastIndex = index;
			due(t);
		}
		if (!ended && index == lyrics.lines.size() - 1 && t > lyrics.lines.get(index).end() + 1500) {
			ended = true;
			dismissAll();
		}
		lastTime = ahead;
	}

	private static Placed place(Minecraft mc, Config cfg, Lyrics.Line line, double t) {
		budget = cfg.wordColors ? 3 : 0;
		lastKeys = lineKeys;
		lineKeys = new HashSet<>();
		Placed p = cfg.layout == Config.Layout.SCATTER ? scatter(mc, cfg, line) : lines(mc, cfg, line);
		p.start = line.start();
		p.end = line.end();
		p.shown = t;
		p.karaoke = cfg.karaoke;
		if (!p.karaoke)
			stagger(p, t);
		placed.add(p);
		return p;
	}

	private static void due(double t) {
		if (breakAt >= 0 && t >= breakAt) {
			breakAt = -1;
			dismissAll();
		}
		if (waiting != null && t >= waiting.start)
			promote();
	}

	private static void flush() {
		if (breakAt >= 0) {
			breakAt = -1;
			dismissAll();
		}
		if (waiting != null)
			promote();
	}

	private static void promote() {
		Placed now = waiting;
		waiting = null;
		for (Placed p : placed) {
			if (p == now || p.dying)
				continue;
			p.speed = Math.clamp(2500.0 / Math.max(1, now.end - now.start), 1, 3);
			if (now.scatter()) {
				p.dying = true;
				p.target++;
			} else {
				p.target++;
			}
		}
	}

	private static void shift(Vec3 d) {
		if (d.lengthSqr() < 1e-8)
			return;
		for (Placed p : placed) {
			p.anchor = p.anchor.add(d);
			if (p.from != null)
				p.from = p.from.add(d);
			for (Unit u : p.units) {
				if (u.at != null)
					u.at = u.at.add(d);
			}
			if (p.spots != null)
				p.spots.replaceAll(s -> new Spot(s.pos().add(d), s.width()));
		}
	}

	private static void dismissAll() {
		waiting = null;
		breakAt = -1;
		for (Placed p : placed) {
			if (!p.dying) {
				p.dying = true;
				p.target++;
			}
		}
	}

	private static void animate(Config cfg, double dt) {
		double move = 1 - Math.exp(-dt * 6);
		double acc = 0;
		for (int i = placed.size() - 1; i >= 0; i--) {
			Placed p = placed.get(i);
			p.rank += (p.target - p.rank) * move;
			p.move = Math.min(1, p.move + dt * 2.2);
			if (p.dying) {
				p.life -= dt * (p.scatter() ? 1.8 : 2.2) * p.speed;
				p.offset += dt * (p.scatter() ? 14 : 6);
			} else if (p.scatter()) {
				p.offset += (p.target * 16 - p.offset) * move;
			} else {
				p.offset += (acc - p.offset) * move;
				acc += p.rows * ROW + GAP;
			}
		}
		placed.removeIf(p -> p.life <= 0 || p.rank > cfg.maxLines - 0.02);
	}

	private static Vec3 reach(Minecraft mc, Vec3 eye, Vec3 target) {
		BlockHitResult hit = mc.level.clip(new ClipContext(eye, target, ClipContext.Block.COLLIDER, ClipContext.Fluid.NONE, CollisionContext.empty()));
		if (hit.getType() == HitResult.Type.MISS)
			return target;
		double d = Math.max(0.8, hit.getLocation().distanceTo(eye) - 0.6);
		return eye.add(target.subtract(eye).normalize().scale(d));
	}

	private static Placed lines(Minecraft mc, Config cfg, Lyrics.Line line) {
		Camera camera = mc.gameRenderer.getMainCamera();
		Vec3 eye = camera.position();
		float yaw = camera.yRot();
		Vec3 target = reach(mc, eye, eye.add(Vec3.directionFromRotation(0, yaw).scale(cfg.distance)).add(0, cfg.height, 0));

		for (int i = placed.size() - 1; i >= 0; i--) {
			Placed prev = placed.get(i);
			if (prev.dying)
				continue;
			float turn = Math.abs(((yaw - prev.yaw) % 360 + 540) % 360 - 180);
			if (!prev.scatter() && prev.anchor.distanceTo(target) < 1.2 && turn < 20) {
				target = prev.anchor;
				yaw = prev.yaw;
			}
			break;
		}

		Font font = mc.font;
		List<List<Lyrics.Word>> rows = new ArrayList<>();
		List<Lyrics.Word> row = new ArrayList<>();
		int width = 0;
		for (Lyrics.Word w : words(cfg, line)) {
			int ww = font.width(w.text().stripTrailing());
			if (!row.isEmpty() && width + ww > MAX_WIDTH) {
				rows.add(row);
				row = new ArrayList<>();
				width = 0;
			}
			row.add(w);
			width += font.width(w.text());
		}
		if (!row.isEmpty())
			rows.add(row);

		Config.Style style = cfg.style;
		List<Unit> units = new ArrayList<>();
		float top = ROW / 2f - rows.size() * ROW;
		for (int r = 0; r < rows.size(); r++) {
			List<Lyrics.Word> words = rows.get(r);
			StringBuilder sb = new StringBuilder();
			for (Lyrics.Word w : words)
				sb.append(w.text());
			String text = sb.toString().stripTrailing();
			float x = -font.width(text) / 2f;
			float y = top + r * ROW + 1;
			if (style == Config.Style.LINE) {
				units.add(new Unit(seq(text), x, y, line.start(), 520, null, 0, 0, 0, null, 0, 0, 0, 0, -1, text));
				continue;
			}
			for (Lyrics.Word w : words) {
				word(font, units, w, style, x, y, null, 0, 0, 0, -1);
				x += font.width(w.text());
			}
		}
		return new Placed(target, yaw, units, rows.size(), style, null);
	}

	private static Placed scatter(Minecraft mc, Config cfg, Lyrics.Line line) {
		Camera camera = mc.gameRenderer.getMainCamera();
		Vec3 eye = camera.position();
		List<double[]> boxes = boxes(mc, cfg, eye);
		Config.Style style = cfg.style;
		Font font = mc.font;
		List<Unit> units = new ArrayList<>();
		List<Spot> spots = new ArrayList<>();
		int index = 0;
		for (Lyrics.Word w : words(cfg, line)) {
			String wt = w.text().stripTrailing();
			int px = font.width(wt);
			Pick pick = pick(mc, cfg, eye, px, boxes);
			float phase = RANDOM.nextFloat() * 6.283f;
			if (style == Config.Style.LINE)
				units.add(new Unit(seq(wt), -px / 2f, -4.5f, line.start(), 420, pick.pos, pick.yaw, pick.elev, phase, tint(wt), w.start(), w.hold(), 0, px, index, wt));
			else
				word(font, units, w, style, -px / 2f, -4.5f, pick.pos, pick.yaw, pick.elev, phase, index);
			spots.add(new Spot(pick.pos, px));
			index++;
		}
		return new Placed(eye, camera.yRot(), units, 1, style, spots);
	}

	private static List<double[]> boxes(Minecraft mc, Config cfg, Vec3 eye) {
		Camera camera = mc.gameRenderer.getMainCamera();
		Vec3 fwd = vec(camera.forwardVector());
		Vec3 up = vec(camera.upVector());
		Vec3 right = vec(camera.leftVector()).scale(-1);
		double scale = PX * cfg.scale * SCATTER_SCALE * zoom;
		List<double[]> boxes = new ArrayList<>();
		for (Placed p : placed) {
			if (!p.scatter() || p.life < 0.05)
				continue;
			for (Spot s : p.spots) {
				Vec3 d = s.pos.add(0, p.offset * scale, 0).subtract(eye);
				double f = d.dot(fwd);
				if (f < 0.05)
					continue;
				double dist = d.length();
				boxes.add(new double[] {Math.toDegrees(Math.atan2(d.dot(right), f)), Math.toDegrees(Math.atan2(d.dot(up), f)), half(s.width, scale, dist) * 1.4, half(ROW, scale, dist) * (p.dying ? 2 : 1.2)});
			}
		}
		return boxes;
	}

	private static Pick pick(Minecraft mc, Config cfg, Vec3 eye, int px, List<double[]> boxes) {
		Camera camera = mc.gameRenderer.getMainCamera();
		Vec3 fwd = vec(camera.forwardVector());
		Vec3 up = vec(camera.upVector());
		Vec3 right = vec(camera.leftVector()).scale(-1);
		double fov = mc.options.fov().get();
		double spreadX = Math.min(fov * 0.6, 40);
		double spreadY = Math.min(fov * 0.3, 22);
		double lift = Math.min(fov * 0.12, 8);
		double scale = PX * cfg.scale * SCATTER_SCALE * zoom;
		double bestScore = -Double.MAX_VALUE;
		double[] best = null;
		Vec3 bestPos = null;
		double bestSep = -Double.MAX_VALUE;
		for (int round = 0; round < 3 && bestSep < GAP_DEG; round++) {
			double widen = 1 + round * 0.35;
			for (int i = 0; i < 14; i++) {
				double dx = (RANDOM.nextDouble() * 2 - 1) * spreadX * widen;
				double dy = (RANDOM.nextDouble() * 2 - 1) * spreadY * widen + lift;
				double planned = cfg.distance * (0.8 + RANDOM.nextDouble() * 0.5);
				Vec3 dir = fwd.add(right.scale(Math.tan(Math.toRadians(dx)))).add(up.scale(Math.tan(Math.toRadians(dy)))).normalize();
				Vec3 pos = reach(mc, eye, eye.add(dir.scale(planned)).add(0, cfg.height, 0));
				Vec3 d = pos.subtract(eye);
				double f = Math.max(d.dot(fwd), 0.05);
				double ax = Math.toDegrees(Math.atan2(d.dot(right), f));
				double ay = Math.toDegrees(Math.atan2(d.dot(up), f));
				double dist = d.length();
				double hw = half(px, scale, dist) * 1.4;
				double hh = half(ROW, scale, dist) * 1.2;
				double sep = 10;
				for (double[] b : boxes)
					sep = Math.min(sep, Math.max(Math.abs(ax - b[0]) - hw - b[2], Math.abs(ay - b[1]) - hh - b[3]));
				double score = (sep >= GAP_DEG ? 0 : sep * 4 - 20) - 0.03 * Math.hypot(ax, ay) - (dist < planned * 0.6 ? 1.5 : 0);
				if (score > bestScore) {
					bestScore = score;
					bestSep = sep;
					best = new double[] {ax, ay, hw, hh};
					bestPos = pos;
				}
			}
		}
		boxes.add(best);
		Vec3 d = bestPos.subtract(eye);
		double flat = Math.hypot(d.x, d.z);
		double own = Math.clamp(1 - Math.abs(camera.xRot()) / 60.0, 0, 1);
		double camElev = -camera.xRot();
		double yaw = camera.yRot() + wrap(Math.toDegrees(Math.atan2(-d.x, d.z)) - camera.yRot()) * own;
		double elev = camElev + (Math.toDegrees(Math.atan2(d.y, flat)) - camElev) * own;
		return new Pick(bestPos, (float) yaw, (float) elev);
	}

	private static Vec3 vec(Vector3fc v) {
		return new Vec3(v.x(), v.y(), v.z());
	}

	private static void follow(Minecraft mc, Config cfg, double t) {
		Camera camera = mc.gameRenderer.getMainCamera();
		Vec3 eye = camera.position();
		Vec3 look = Vec3.directionFromRotation(camera.xRot(), camera.yRot());
		double fov = mc.options.fov().get();
		boolean moved = false;
		for (Placed p : placed) {
			if (p.dying)
				continue;
			int seen = p.seen;
			while (p.seen < p.units.size() && p.units.get(p.seen).start - p.units.get(p.seen).fade <= t)
				p.seen++;
			if (p.seen == seen)
				continue;
			if (!p.scatter()) {
				if (moved || !away(cfg, eye, look, p.anchor, 30))
					continue;
				Vec3 target = reach(mc, eye, eye.add(Vec3.directionFromRotation(0, camera.yRot()).scale(cfg.distance)).add(0, cfg.height, 0));
				for (Placed q : placed) {
					if (!q.dying && !q.scatter())
						q.moveTo(target, camera.yRot());
				}
				moved = true;
				continue;
			}
			for (int i = seen; i < p.seen; i++) {
				Unit u = p.units.get(i);
				if (!away(cfg, eye, look, u.at, Math.min(fov * 0.55, 45)))
					continue;
				int width = p.spots.get(u.word).width();
				Pick pick = pick(mc, cfg, eye, width, boxes(mc, cfg, eye));
				for (Unit v : p.units) {
					if (v.word == u.word) {
						v.at = pick.pos;
						v.yaw = pick.yaw;
						v.elev = pick.elev;
					}
				}
				p.spots.set(u.word, new Spot(pick.pos, width));
			}
		}
	}

	private static boolean away(Config cfg, Vec3 eye, Vec3 look, Vec3 pos, double limit) {
		Vec3 d = pos.subtract(eye);
		double dist = d.length();
		if (dist > cfg.distance * 2 + 2)
			return true;
		return dist > 0.01 && Math.toDegrees(Math.acos(Math.clamp(d.scale(1 / dist).dot(look), -1, 1))) > limit;
	}

	private static void word(Font font, List<Unit> units, Lyrics.Word w, Config.Style style, float x, float y, Vec3 at, float yaw, float elev, float phase, int index) {
		String wt = w.text().stripTrailing();
		long span = w.end() - w.start();
		int[] colors = tint(wt);
		float pivot = at != null ? 0 : x;
		float width = font.width(wt);
		if (style != Config.Style.LETTER) {
			units.add(new Unit(seq(wt), x, y, w.start(), Math.clamp(span * 1.6f, 140f, 380f), at, yaw, elev, phase, colors, w.start(), w.hold(), pivot, width, index, wt));
			return;
		}
		int len = Math.max(1, wt.length());
		float fade = Math.clamp(span * 4f / len, 90f, 260f);
		for (int c = 0; c < wt.length(); c++) {
			char ch = wt.charAt(c);
			if (Character.isWhitespace(ch) || Character.isLowSurrogate(ch))
				continue;
			long s = w.start() + span * c / len;
			int[] own = colors == null ? null : new int[] {colors[c * colors.length / len]};
			units.add(new Unit(FormattedCharSequence.codepoint(wt.codePointAt(c), Style.EMPTY), x + font.width(wt.substring(0, c)), y, s, fade, at, yaw, elev, phase, own, w.start(), w.hold(), pivot, width, index, String.valueOf(ch)));
		}
	}

	private static void stagger(Placed p, double t) {
		long step = switch (p.style) {
			case WORD -> 45;
			case LETTER -> 14;
			case LINE -> p.scatter() ? 60 : 90;
		};
		long at = Math.round(t);
		for (int i = 0; i < p.units.size(); i++) {
			Unit u = p.units.get(i);
			if (u.start < at)
				u.start = at + i * step;
		}
	}

	private static double half(double px, double scale, double dist) {
		return Math.toDegrees(Math.atan(px * scale / 2 / dist));
	}

	private static double wrap(double deg) {
		return ((deg % 360) + 540) % 360 - 180;
	}

	private static List<Lyrics.Word> words(Config cfg, Lyrics.Line line) {
		if (!cfg.censor)
			return line.words();
		List<Lyrics.Word> out = new ArrayList<>(line.words().size());
		for (Lyrics.Word w : line.words())
			out.add(new Lyrics.Word(Lyrics.censor(w.text()), w.start(), w.end(), w.hold()));
		return out;
	}

	private static Map<String, int[]> palette(Object... pairs) {
		Map<String, int[]> map = new HashMap<>();
		for (int i = 0; i < pairs.length; i += 2) {
			for (String w : ((String) pairs[i + 1]).split(" "))
				map.put(w, new int[] {(Integer) pairs[i]});
		}
		return map;
	}

	private static Map<String, int[]> flags(Object... rows) {
		Map<String, int[]> map = new HashMap<>();
		for (int i = 0; i < rows.length; i += 4) {
			int[] c = {(Integer) rows[i + 1], (Integer) rows[i + 2], (Integer) rows[i + 3]};
			for (String w : ((String) rows[i]).split(" "))
				map.put(w, c);
		}
		return map;
	}

	private static int[] tint(String text) {
		if (budget <= 0)
			return null;
		String key = keyword(text);
		if (key == null || lineKeys.contains(key) || lastKeys.contains(key))
			return null;
		budget--;
		lineKeys.add(key);
		return FLAGS.getOrDefault(key, COLORS.get(key));
	}

	private static String keyword(String text) {
		String w = text.toLowerCase(Locale.ROOT).replaceAll("[^a-z]", "");
		if (FLAGS.containsKey(w) || COLORS.containsKey(w))
			return w;
		for (String suffix : SUFFIXES) {
			if (!w.endsWith(suffix) || w.length() - suffix.length() < 3)
				continue;
			String base = w.substring(0, w.length() - suffix.length());
			if (COLORS.containsKey(base))
				return base;
			if (COLORS.containsKey(base + "e"))
				return base + "e";
		}
		return null;
	}

	private static FormattedCharSequence seq(String s) {
		return Language.getInstance().getVisualOrder(FormattedText.of(s));
	}

	private static void draw(SubmitNodeCollector queue, Vec3 cam, Config cfg, Placed p, double t) {
		double rank = Math.max(0, p.rank);
		double max = cfg.maxLines;
		double keep = max > 1 ? 0.55 : 0;
		double lineAlpha = rank < 1 ? lerp(1, keep, smooth(rank)) : keep * Math.max(0, (max - rank) / (max - 1));
		lineAlpha *= smooth(Math.clamp(p.life, 0, 1)) * fade;
		if (lineAlpha < 0.02)
			return;
		double near = Math.min(rank, 1);
		double bright = 1 - 0.3 * near;
		int rgb = shade(cfg.color, bright);
		float scale = (float) (PX * cfg.scale * zoom * (1 - 0.1 * near));
		float rise = p.style == Config.Style.LETTER ? 5 : 7;

		PoseStack pose = POSE;
		if (p.scatter()) {
			for (Unit u : p.units) {
				double k = progress(p, u, t);
				if (!p.karaoke && k <= 0)
					continue;
				float grow = scale * SCATTER_SCALE * (float) (p.karaoke ? 1 : 0.8 + 0.2 * cubic(k));
				float bob = (float) (Math.sin(clock * 1.3 + u.phase) * 1.6);
				float sway = (float) (Math.sin(clock * 0.9 + u.phase * 1.7) * 1.2);
				for (int side = 0; side < 2; side++) {
					pose.pushPose();
					pose.translate(u.at.x - cam.x, u.at.y - cam.y, u.at.z - cam.z);
					pose.mulPose(Axis.YP.rotationDegrees(180 - u.yaw + side * 180));
					pose.mulPose(Axis.XP.rotationDegrees(side == 0 ? u.elev : -u.elev));
					pose.scale(grow, -grow, grow);
					pose.translate(side == 0 ? sway : -sway, (float) -p.offset + bob, (float) (side == 0 ? -rank * 0.6 : rank * 0.6));
					unit(queue, pose, u, t, 0, u.y + lift(p, k, rise), tone(p, u, rgb, bright, k), alpha(p, k, t) * lineAlpha, cfg.effect, pop(p, k), look(p, u, rgb, bright, k));
					pose.popPose();
				}
			}
			return;
		}

		for (int side = 0; side < 2; side++) {
			pose.pushPose();
			Vec3 at = p.pos();
			pose.translate(at.x - cam.x, at.y - cam.y, at.z - cam.z);
			pose.mulPose(Axis.YP.rotationDegrees(180 - p.facing() + side * 180));
			pose.scale(scale, -scale, scale);
			pose.translate(0, (float) -p.offset, (float) (side == 0 ? -rank * 0.6 : rank * 0.6));
			float shift = 0;
			float extra = 0;
			float row = Float.NaN;
			float word = Float.NaN;
			for (Unit u : p.units) {
				if (u.y != row) {
					row = u.y;
					shift = 0;
					extra = 0;
					word = Float.NaN;
				}
				if (u.pivot != word) {
					shift += extra;
					word = u.pivot;
				}
				extra = (swell(u, t) - 1) * u.width;
				double k = progress(p, u, t);
				if (!p.karaoke && k <= 0)
					continue;
				unit(queue, pose, u, t, shift, u.y + lift(p, k, rise), tone(p, u, rgb, bright, k), alpha(p, k, t) * lineAlpha, cfg.effect, pop(p, k), look(p, u, rgb, bright, k));
			}
			pose.popPose();
		}
	}

	private static double progress(Placed p, Unit u, double t) {
		return Math.clamp((t - u.start) / u.fade + 0.6, 0, 1);
	}

	private static double alpha(Placed p, double k, double t) {
		if (!p.karaoke)
			return cubic(k);
		return lerp(DIM, 1, cubic(k)) * cubic(Math.clamp((t - p.shown) / 300, 0, 1));
	}

	private static float lift(Placed p, double k, float rise) {
		return (float) ((1 - quint(k)) * (p.karaoke ? 2.5 : rise));
	}

	private static float pop(Placed p, double k) {
		return p.karaoke ? (float) (1 + 0.1 * Math.sin(Math.PI * k)) : 1;
	}

	private static int tone(Placed p, Unit u, int rgb, double bright, double k) {
		if (u.colors == null || u.colors.length > 1)
			return rgb;
		int c = shade(u.colors[0], bright);
		return p.karaoke ? mix(rgb, c, cubic(k)) : c;
	}

	private static FormattedCharSequence look(Placed p, Unit u, int rgb, double bright, double k) {
		if (u.colors == null || u.colors.length < 2)
			return u.text;
		int[] c = new int[u.colors.length];
		for (int i = 0; i < c.length; i++)
			c[i] = p.karaoke ? mix(rgb, shade(u.colors[i], bright), cubic(k)) : shade(u.colors[i], bright);
		String w = u.raw;
		int n = w.length();
		return sink -> {
			for (int i = 0; i < n; ) {
				int cp = w.codePointAt(i);
				if (!sink.accept(i, Style.EMPTY.withColor(c[i * c.length / n]), cp))
					return false;
				i += Character.charCount(cp);
			}
			return true;
		};
	}

	private static int mix(int a, int b, double k) {
		int r = (int) lerp(a >> 16 & 255, b >> 16 & 255, k);
		int g = (int) lerp(a >> 8 & 255, b >> 8 & 255, k);
		int bl = (int) lerp(a & 255, b & 255, k);
		return r << 16 | g << 8 | bl;
	}

	private static void unit(SubmitNodeCollector queue, PoseStack pose, Unit u, double t, float dx, float y, int rgb, double a, Config.Effect effect, float pop, FormattedCharSequence s) {
		float g = swell(u, t);
		if (g == 1 && pop == 1) {
			text(queue, pose, s, u.text, u.x + dx, y, rgb, a, effect);
			return;
		}
		float cy = u.y + 4.5f;
		pose.pushPose();
		pose.translate(u.pivot + dx, cy, 0);
		pose.scale(g, g, 1);
		pose.translate(-u.pivot, -cy, 0);
		if (pop != 1) {
			float cx = u.at != null ? 0 : u.pivot + u.width / 2;
			pose.translate(cx, cy, 0);
			pose.scale(pop, pop, 1);
			pose.translate(-cx, -cy, 0);
		}
		text(queue, pose, s, u.text, u.x, y, rgb, a, effect);
		pose.popPose();
	}

	private static float swell(Unit u, double t) {
		if (u.hold - u.sung < 700)
			return 1;
		return (float) (1 + 0.35 * smooth(Math.clamp((Math.min(t, u.hold) - u.sung - 350) / 2000.0, 0, 1)));
	}

	private static void text(SubmitNodeCollector queue, PoseStack pose, FormattedCharSequence s, FormattedCharSequence plain, float x, float y, int rgb, double a, Config.Effect effect) {
		int alpha = (int) Math.round(a * 255);
		if (alpha < 6)
			return;
		int color = alpha << 24 | rgb;
		switch (effect) {
			case SHADOW -> {
				pose.pushPose();
				pose.translate(0, 0, -0.25f);
				queue.submitText(pose, x + 0.75f, y + 0.75f, plain, false, Font.DisplayMode.NORMAL, LIGHT, (int) (alpha * 0.6) << 24 | shade(rgb, 0.2), 0, 0);
				pose.popPose();
				queue.submitText(pose, x, y, s, false, Font.DisplayMode.NORMAL, LIGHT, color, 0, 0);
			}
			case GLOW -> queue.submitText(pose, x, y, s, false, Font.DisplayMode.NORMAL, LIGHT, color, 0, (int) (alpha * 0.5) << 24 | shade(rgb, 0.3));
			case NONE -> queue.submitText(pose, x, y, s, false, Font.DisplayMode.NORMAL, LIGHT, color, 0, 0);
		}
	}

	private static int shade(int rgb, double f) {
		int r = (int) ((rgb >> 16 & 255) * f);
		int g = (int) ((rgb >> 8 & 255) * f);
		int b = (int) ((rgb & 255) * f);
		return r << 16 | g << 8 | b;
	}

	private static double lerp(double a, double b, double k) {
		return a + (b - a) * k;
	}

	private static double smooth(double k) {
		return k * k * (3 - 2 * k);
	}

	private static double cubic(double k) {
		double i = 1 - k;
		return 1 - i * i * i;
	}

	private static double quint(double k) {
		double i = 1 - k;
		return 1 - i * i * i * i * i;
	}
}
