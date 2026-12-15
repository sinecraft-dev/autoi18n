package dev.sinecraft.autoi18n.forge;

import com.mojang.blaze3d.platform.InputConstants;
import dev.sinecraft.autoi18n.client.AutoI18nRuntime;
import dev.sinecraft.autoi18n.client.mc.CommandRegistrar;
import dev.sinecraft.autoi18n.client.mc.LegacyAClientPlatform;
import dev.sinecraft.autoi18n.client.mc.LegacyAConfigScreen;
import net.minecraft.client.KeyMapping;
import net.minecraftforge.api.distmarker.Dist;
import net.minecraftforge.client.ConfigScreenHandler;
import net.minecraftforge.client.event.RegisterClientCommandsEvent;
import net.minecraftforge.client.event.RegisterKeyMappingsEvent;
import net.minecraftforge.common.MinecraftForge;
import net.minecraftforge.event.TickEvent;
import net.minecraftforge.eventbus.api.IEventBus;
import net.minecraftforge.fml.ModLoadingContext;
import net.minecraftforge.fml.common.Mod;
import net.minecraftforge.fml.javafmlmod.FMLJavaModLoadingContext;
import net.minecraftforge.fml.loading.FMLEnvironment;
import net.minecraftforge.fml.loading.FMLPaths;

@Mod("autoi18n")
public final class AutoI18nForge {
	private static final String KEY_CATEGORY = "key.category.autoi18n.main";
	private static LegacyAClientPlatform platform;
	private static KeyMapping openConfig;
	private static KeyMapping translateMissing;
	private static KeyMapping export;
	private static KeyMapping reloadResources;

	public AutoI18nForge() {
		if (FMLEnvironment.dist != Dist.CLIENT) {
			return;
		}
		platform = new LegacyAClientPlatform(FMLPaths.GAMEDIR.get(), ForgeModScanner::scan);
		AutoI18nRuntime.initialize(platform);
		IEventBus modBus = FMLJavaModLoadingContext.get().getModEventBus();
		modBus.addListener(this::registerKeys);
		MinecraftForge.EVENT_BUS.addListener(this::onClientTick);
		MinecraftForge.EVENT_BUS.addListener(this::onRegisterCommands);
		ModLoadingContext.get().registerExtensionPoint(ConfigScreenHandler.ConfigScreenFactory.class,
			() -> new ConfigScreenHandler.ConfigScreenFactory((minecraft, parent) -> new LegacyAConfigScreen(parent, platform)));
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

	private void onClientTick(TickEvent.ClientTickEvent event) {
		if (event.phase != TickEvent.Phase.END) {
			return;
		}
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

	private void onRegisterCommands(RegisterClientCommandsEvent event) {
		CommandRegistrar.register(event.getDispatcher(), LegacyAClientPlatform::toComponent);
	}
}
