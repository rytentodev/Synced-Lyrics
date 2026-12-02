package dev.syncedlyrics.gametest;

import dev.syncedlyrics.Config;
import dev.syncedlyrics.Lyrics;
import dev.syncedlyrics.LyricsRenderer;
import dev.syncedlyrics.Media;
import net.fabricmc.fabric.api.client.gametest.v1.FabricClientGameTest;
import net.fabricmc.fabric.api.client.gametest.v1.context.ClientGameTestContext;
import net.fabricmc.fabric.api.client.gametest.v1.context.TestSingleplayerContext;
import net.fabricmc.loader.api.FabricLoader;

import java.lang.reflect.Field;
import java.nio.file.Files;

public class LyricsGameTest implements FabricClientGameTest {
	@Override
	public void runTest(ClientGameTestContext context) {
		context.runOnClient(mc -> mc.options.pauseOnLostFocus = false);
		System.out.println("[lyrics-test] helper unpacked: " + Files.exists(FabricLoader.getInstance().getGameDir().resolve("syncedlyrics/SyncedLyricsHelper.exe")));

		try (TestSingleplayerContext sp = context.worldBuilder().create()) {
			sp.getClientWorld().waitForChunksRender();
			sp.getServer().runCommand("time set noon");
			Media.stop();
			wait(context, 1000);

			Media.Track track = new Media.Track("Bohemian Rhapsody", "Queen", "A Night at the Opera (Deluxe)");
			set(Media.class, "sample", new Media.Sample(track, 354000, 58000, System.nanoTime(), true));
			look(context, 0);

			long start = System.currentTimeMillis();
			while (lyrics().isEmpty() && System.currentTimeMillis() - start < 20000)
				context.waitTick();
			System.out.println("[lyrics-test] lines loaded: " + lyrics().lines.size());

			wait(context, 1200);
			context.takeScreenshot("lyrics-1-early");
			wait(context, 3500);
			context.takeScreenshot("lyrics-2-stack");

			look(context, 180);
			wait(context, 300);
			context.takeScreenshot("lyrics-3-behind");
			look(context, 0);

			sp.getServer().runCommand("execute as @a at @s run fill ~-3 ~ ~2 ~3 ~3 ~2 minecraft:stone");
			wait(context, 400);
			context.takeScreenshot("lyrics-4-wall");
			sp.getServer().runCommand("execute as @a at @s run fill ~-3 ~ ~2 ~3 ~3 ~2 minecraft:air");

			context.runOnClient(mc -> {
				Config.get().style = Config.Style.LETTER;
				Config.get().effect = Config.Effect.GLOW;
				Config.get().color = 0x7FD7FF;
			});
			wait(context, 5000);
			context.takeScreenshot("lyrics-5-letter-glow");

			context.runOnClient(mc -> mc.player.setPos(mc.player.getX() + 3, mc.player.getY(), mc.player.getZ() + 1));
			look(context, 60);
			wait(context, 300);
			context.takeScreenshot("lyrics-6-side");

			context.runOnClient(mc -> {
				Config.get().layout = Config.Layout.SCATTER;
				Config.get().style = Config.Style.WORD;
				Config.get().effect = Config.Effect.SHADOW;
				Config.get().color = 0xFFFFFF;
			});
			look(context, 0);
			wait(context, 4000);
			context.takeScreenshot("lyrics-7-scatter");
			wait(context, 3000);
			context.takeScreenshot("lyrics-8-scatter-later");
			look(context, 35);
			wait(context, 300);
			context.takeScreenshot("lyrics-9-scatter-turned");

			context.runOnClient(mc -> mc.player.setPos(mc.player.getX(), mc.player.getY(), mc.player.getZ() + 9));
			look(context, 180);
			wait(context, 300);
			context.takeScreenshot("lyrics-10-scatter-back");

			context.runOnClient(mc -> mc.player.setPos(mc.player.getX() + 4, mc.player.getY(), mc.player.getZ() - 4));
			look(context, 90);
			context.runOnClient(mc -> mc.player.setXRot(-15));
			wait(context, 200);
			context.takeScreenshot("lyrics-11-scatter-edge");

			context.runOnClient(mc -> {
				Config.get().layout = Config.Layout.LINES;
				Config.get().censor = true;
				mc.player.setPos(mc.player.getX() - 4, mc.player.getY(), mc.player.getZ() - 9);
			});
			look(context, 0);
			set(Media.class, "sample", new Media.Sample(track, 354000, 55500, System.nanoTime(), true));
			wait(context, 3700);
			context.takeScreenshot("lyrics-12-held");

			look(context, 0);
			set(Media.class, "sample", new Media.Sample(track, 354000, 61900, System.nanoTime(), true));
			wait(context, 700);
			context.takeScreenshot("lyrics-13a-before-turn");
			look(context, 90);
			wait(context, 1500);
			context.takeScreenshot("lyrics-13-follow-lines");

			context.runOnClient(mc -> Config.get().layout = Config.Layout.SCATTER);
			look(context, 0);
			set(Media.class, "sample", new Media.Sample(track, 354000, 61900, System.nanoTime(), true));
			wait(context, 700);
			look(context, -90);
			wait(context, 1800);
			context.takeScreenshot("lyrics-14-follow-scatter");

			sp.getServer().runCommand("execute as @a at @s run fill ~-8 ~7 ~-8 ~8 ~7 ~8 minecraft:stone");
			context.runOnClient(mc -> {
				mc.player.setYRot(0);
				mc.player.setXRot(-85);
			});
			set(Media.class, "sample", new Media.Sample(track, 354000, 61900, System.nanoTime(), true));
			wait(context, 2600);
			context.takeScreenshot("lyrics-15-scatter-up");

			context.runOnClient(mc -> {
				Config.get().layout = Config.Layout.LINES;
				Config.get().debug = true;
				Config.get().censor = false;
				mc.player.setXRot(0);
			});
			look(context, 0);
			set(Media.class, "sample", new Media.Sample(track, 354000, 61400, System.nanoTime(), true));
			wait(context, 400);
			context.takeScreenshot("lyrics-16-karaoke-preview");
			wait(context, 1600);
			context.takeScreenshot("lyrics-17-karaoke-lit");

			context.runOnClient(mc -> Config.get().layout = Config.Layout.SCATTER);
			set(Media.class, "sample", new Media.Sample(track, 354000, 61400, System.nanoTime(), true));
			wait(context, 1400);
			context.takeScreenshot("lyrics-18-karaoke-scatter");

			context.runOnClient(mc -> {
				Config.get().layout = Config.Layout.LINES;
				Config.get().debug = false;
			});
			sp.getServer().runCommand("execute as @a at @s run fill ~-8 ~7 ~-8 ~8 ~7 ~8 minecraft:air");
			sp.getServer().runCommand("execute as @a at @s run fill ~ ~-1 ~2 ~ ~-1 ~120 minecraft:redstone_block");
			sp.getServer().runCommand("execute as @a at @s run fill ~ ~ ~2 ~ ~ ~120 minecraft:powered_rail");
			sp.getServer().runCommand("execute as @a at @s run summon minecart ~ ~ ~2");
			wait(context, 300);
			sp.getServer().runCommand("ride @p mount @e[type=minecart,limit=1,sort=nearest]");
			look(context, 0);
			set(Media.class, "sample", new Media.Sample(track, 354000, 61400, System.nanoTime(), true));
			wait(context, 1500);
			sp.getServer().runCommand("execute as @e[type=minecart] run data merge entity @s {Motion:[0.0,0.0,1.5]}");
			wait(context, 600);
			context.runOnClient(mc -> System.out.println("[lyrics-test] ride start z " + mc.player.getZ()));
			context.takeScreenshot("lyrics-19-ride");
			wait(context, 1500);
			context.runOnClient(mc -> System.out.println("[lyrics-test] ride later z " + mc.player.getZ() + " riding " + mc.player.isPassenger()));
			context.takeScreenshot("lyrics-20-ride-later");
		}
	}

	private static Lyrics lyrics() {
		try {
			Field f = LyricsRenderer.class.getDeclaredField("lyrics");
			f.setAccessible(true);
			return (Lyrics) f.get(null);
		} catch (ReflectiveOperationException e) {
			throw new RuntimeException(e);
		}
	}

	private static void set(Class<?> c, String name, Object value) {
		try {
			Field f = c.getDeclaredField(name);
			f.setAccessible(true);
			f.set(null, value);
		} catch (ReflectiveOperationException e) {
			throw new RuntimeException(e);
		}
	}

	private static void look(ClientGameTestContext context, float yaw) {
		context.runOnClient(mc -> {
			mc.player.setYRot(yaw);
			mc.player.setXRot(0);
		});
	}

	private static void wait(ClientGameTestContext context, long ms) {
		long end = System.currentTimeMillis() + ms;
		while (System.currentTimeMillis() < end)
			context.waitTick();
	}
}
