package dev.syncedlyrics;

import me.shedaniel.clothconfig2.api.ConfigBuilder;
import me.shedaniel.clothconfig2.api.ConfigCategory;
import me.shedaniel.clothconfig2.api.ConfigEntryBuilder;
import net.minecraft.client.gui.screens.Screen;
import net.minecraft.network.chat.Component;

public final class ConfigScreen {
	private ConfigScreen() {}

	public static Screen create(Screen parent) {
		Config c = Config.get();
		Config d = new Config();
		ConfigBuilder builder = ConfigBuilder.create()
				.setParentScreen(parent)
				.setTitle(Component.translatable("syncedlyrics.config.title"))
				.setSavingRunnable(Config::save);
		ConfigEntryBuilder e = builder.entryBuilder();
		ConfigCategory general = builder.getOrCreateCategory(Component.translatable("syncedlyrics.config.general"));

		general.addEntry(e.startBooleanToggle(t("enabled"), c.enabled)
				.setDefaultValue(d.enabled)
				.setSaveConsumer(v -> c.enabled = v)
				.build());
		general.addEntry(e.startEnumSelector(t("layout"), Config.Layout.class, c.layout)
				.setDefaultValue(d.layout)
				.setTooltip(t("layout.tip"))
				.setSaveConsumer(v -> c.layout = v)
				.build());
		general.addEntry(e.startDoubleField(t("distance"), c.distance)
				.setDefaultValue(d.distance)
				.setMin(1.0).setMax(32.0)
				.setSaveConsumer(v -> c.distance = v)
				.build());
		general.addEntry(e.startDoubleField(t("height"), c.height)
				.setDefaultValue(d.height)
				.setMin(-8.0).setMax(8.0)
				.setSaveConsumer(v -> c.height = v)
				.build());
		general.addEntry(e.startDoubleField(t("scale"), c.scale)
				.setDefaultValue(d.scale)
				.setMin(0.1).setMax(8.0)
				.setSaveConsumer(v -> c.scale = v)
				.build());
		general.addEntry(e.startColorField(t("color"), c.color)
				.setDefaultValue(d.color)
				.setSaveConsumer(v -> c.color = v)
				.build());
		general.addEntry(e.startBooleanToggle(t("wordColors"), c.wordColors)
				.setDefaultValue(d.wordColors)
				.setTooltip(t("wordColors.tip"))
				.setSaveConsumer(v -> c.wordColors = v)
				.build());
		general.addEntry(e.startBooleanToggle(t("censor"), c.censor)
				.setDefaultValue(d.censor)
				.setTooltip(t("censor.tip"))
				.setSaveConsumer(v -> c.censor = v)
				.build());
		general.addEntry(e.startBooleanToggle(t("karaoke"), c.karaoke)
				.setDefaultValue(d.karaoke)
				.setTooltip(t("karaoke.tip"))
				.setSaveConsumer(v -> c.karaoke = v)
				.build());
		general.addEntry(e.startEnumSelector(t("style"), Config.Style.class, c.style)
				.setDefaultValue(d.style)
				.setSaveConsumer(v -> c.style = v)
				.build());
		general.addEntry(e.startEnumSelector(t("effect"), Config.Effect.class, c.effect)
				.setDefaultValue(d.effect)
				.setSaveConsumer(v -> c.effect = v)
				.build());
		general.addEntry(e.startIntSlider(t("maxLines"), c.maxLines, 1, 8)
				.setDefaultValue(d.maxLines)
				.setSaveConsumer(v -> c.maxLines = v)
				.build());
		general.addEntry(e.startIntField(t("offset"), c.offsetMs)
				.setDefaultValue(d.offsetMs)
				.setMin(-10000).setMax(10000)
				.setTooltip(t("offset.tip"))
				.setSaveConsumer(v -> c.offsetMs = v)
				.build());
		general.addEntry(e.startIntField(t("appleOffset"), c.appleOffsetMs)
				.setDefaultValue(d.appleOffsetMs)
				.setMin(-10000)
				.setMax(10000)
				.setTooltip(t("appleOffset.tip"))
				.setSaveConsumer(v -> c.appleOffsetMs = v)
				.build());
		general.addEntry(e.startBooleanToggle(t("debug"), c.debug)
				.setDefaultValue(d.debug)
				.setTooltip(t("debug.tip"))
				.setSaveConsumer(v -> c.debug = v)
				.build());
		return builder.build();
	}

	private static Component t(String key) {
		return Component.translatable("syncedlyrics.config." + key);
	}
}
