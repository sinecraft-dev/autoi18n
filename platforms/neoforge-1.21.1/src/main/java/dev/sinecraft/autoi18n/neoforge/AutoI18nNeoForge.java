package dev.sinecraft.autoi18n.neoforge;

import com.mojang.blaze3d.platform.InputConstants;
import dev.sinecraft.autoi18n.client.AutoI18nRuntime;
import dev.sinecraft.autoi18n.client.mc.CommandRegistrar;
import dev.sinecraft.autoi18n.client.mc.LegacyAClientPlatform;
import dev.sinecraft.autoi18n.client.mc.LegacyAConfigScreen;
import net.minecraft.client.KeyMapping;
import net.neoforged.api.distmarker.Dist;
import net.neoforged.bus.api.IEventBus;
import net.neoforged.fml.ModContainer;
import net.neoforged.fml.common.Mod;
import net.neoforged.fml.loading.FMLPaths;
import net.neoforged.neoforge.client.event.ClientTickEvent;
import net.neoforged.neoforge.client.event.RegisterClientCommandsEvent;
import net.neoforged.neoforge.client.event.RegisterKeyMappingsEvent;
import net.neoforged.neoforge.client.gui.IConfigScreenFactory;
import net.neoforged.neoforge.common.NeoForge;

@Mod(value = "autoi18n", dist = Dist.CLIENT)
public final class AutoI18nNeoForge {
	private static final String KEY_CATEGORY = "key.category.autoi18n.main";
	private final LegacyAClientPlatform platform;
	private KeyMapping openConfig;
	private KeyMapping translateMissing;
	private KeyMapping export;
	private KeyMapping reloadResources;

	public AutoI18nNeoForge(IEventBus modBus, ModContainer container) {
		this.platform = new LegacyAClientPlatform(FMLPaths.GAMEDIR.get(), NeoForgeModScanner::scan);
		AutoI18nRuntime.initialize(platform);
		modBus.addListener(this::registerKeys);
		NeoForge.EVENT_BUS.addListener((ClientTickEvent.Post event) -> onClientTick());
		NeoForge.EVENT_BUS.addListener((RegisterClientCommandsEvent event) ->
			CommandRegistrar.register(event.getDispatcher(), LegacyAClientPlatform::toComponent));
		container.registerExtensionPoint(IConfigScreenFactory.class,
			(modContainer, parent) -> new LegacyAConfigScreen(parent, platform));
	}

	private void registerKeys(RegisterKeyMappingsEvent event) {
		int unbound = InputConstants.UNKNOWN.getValue();
		openConfig = new KeyMapping("key.autoi18n.open_config", InputConstants.Type.KEYSYM, unbound, KEY_CATEGORY);
		translateMissing = new KeyMapping("key.autoi18n.translate_missing", InputConstants.Type.KEYSYM, unbound, KEY_CATEGORY);
		export = new KeyMapping("key.autoi18n.export", InputConstants.Type.KEYSYM, unbound, KEY_CATEGORY);
		reloadResources = new KeyMapping("key.autoi18n.reload_resources", InputConstants.Type.KEYSYM, unbound, KEY_CATEGORY);
		event.register(openConfig);
		event.register(translateMissing);
		event.register(export);
		event.register(reloadResources);
	}

	private void onClientTick() {
		AutoI18nRuntime.onClientTick();
		if (openConfig == null) {
			return;
		}
		while (openConfig.consumeClick()) {
			AutoI18nRuntime.openConfig();
		}
		while (translateMissing.consumeClick()) {
			AutoI18nRuntime.startTranslate("all");
		}
		while (export.consumeClick()) {
			AutoI18nRuntime.startExport();
		}
		while (reloadResources.consumeClick()) {
			AutoI18nRuntime.startPackRebuild(true);
		}
	}
}
