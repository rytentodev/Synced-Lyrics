package dev.syncedlyrics;

import com.mojang.blaze3d.platform.InputConstants;
import net.fabricmc.api.ClientModInitializer;
import net.fabricmc.fabric.api.client.event.lifecycle.v1.ClientLifecycleEvents;
import net.fabricmc.fabric.api.client.event.lifecycle.v1.ClientTickEvents;
import net.fabricmc.fabric.api.client.keybinding.v1.KeyBindingHelper;
import net.fabricmc.fabric.api.client.rendering.v1.hud.HudElementRegistry;
import net.fabricmc.fabric.api.client.rendering.v1.world.WorldRenderEvents;
import net.minecraft.client.KeyMapping;
import net.minecraft.network.chat.Component;
import net.minecraft.resources.Identifier;
import org.lwjgl.glfw.GLFW;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;

public final class SyncedLyrics implements ClientModInitializer {
	public static final Logger LOG = LoggerFactory.getLogger("SyncedLyrics");

	private static KeyMapping toggle;
	private static KeyMapping earlier;
	private static KeyMapping later;

	@Override
	public void onInitializeClient() {
		Config.load();
		KeyMapping.Category category = KeyMapping.Category.register(Identifier.fromNamespaceAndPath("syncedlyrics", "main"));
		toggle = KeyBindingHelper.registerKeyBinding(new KeyMapping("key.syncedlyrics.toggle", InputConstants.Type.KEYSYM, GLFW.GLFW_KEY_K, category));
		later = KeyBindingHelper.registerKeyBinding(new KeyMapping("key.syncedlyrics.later", InputConstants.Type.KEYSYM, GLFW.GLFW_KEY_LEFT_BRACKET, category));
		earlier = KeyBindingHelper.registerKeyBinding(new KeyMapping("key.syncedlyrics.earlier", InputConstants.Type.KEYSYM, GLFW.GLFW_KEY_RIGHT_BRACKET, category));

		ClientTickEvents.END_CLIENT_TICK.register(mc -> {
			while (toggle.consumeClick()) {
				Config c = Config.get();
				c.enabled = !c.enabled;
				Config.save();
				mc.gui.setOverlayMessage(Component.translatable(c.enabled ? "syncedlyrics.on" : "syncedlyrics.off"), false);
			}
			int nudge = 0;
			while (earlier.consumeClick())
				nudge += 50;
			while (later.consumeClick())
				nudge -= 50;
			if (nudge != 0) {
				Config c = Config.get();
				Media.Sample s = Media.sample();
				boolean apple = s != null && Config.apple(s.app());
				if (apple)
					c.appleOffsetMs += nudge;
				else
					c.offsetMs += nudge;
				Config.save();
				int v = apple ? c.appleOffsetMs : c.offsetMs;
				mc.gui.setOverlayMessage(Component.translatable(apple ? "syncedlyrics.offset.apple" : "syncedlyrics.offset", (v > 0 ? "+" : "") + v), false);
			}
		});
		WorldRenderEvents.BEFORE_ENTITIES.register(LyricsRenderer::render);
		HudElementRegistry.addLast(Identifier.fromNamespaceAndPath("syncedlyrics", "timing"), TimingHud::render);
		ClientLifecycleEvents.CLIENT_STARTED.register(mc -> Media.start());
		ClientLifecycleEvents.CLIENT_STOPPING.register(mc -> Media.stop());
	}
}
