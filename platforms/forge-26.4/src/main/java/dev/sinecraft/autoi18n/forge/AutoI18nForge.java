package dev.sinecraft.autoi18n.forge;

import com.mojang.blaze3d.platform.InputConstants;
import dev.sinecraft.autoi18n.client.AutoI18nRuntime;
import dev.sinecraft.autoi18n.client.mc.CommandRegistrar;
import dev.sinecraft.autoi18n.client.mc.ModernClientPlatform;
import dev.sinecraft.autoi18n.client.mc.ModernConfigScreen;
import net.minecraft.client.KeyMapping;
import net.minecraft.resources.Identifier;
import net.minecraftforge.client.event.RegisterClientCommandsEvent;
import net.minecraftforge.client.event.RegisterKeyMappingsEvent;
import net.minecraftforge.common.MinecraftForge;
import net.minecraftforge.event.TickEvent;
import net.minecraftforge.fml.common.Mod;
import net.minecraftforge.fml.loading.FMLPaths;

@Mod("autoi18n")
public final class AutoI18nForge {
	private final ModernClientPlatform platform;
	private KeyMapping openConfig;
	private KeyMapping translateMissing;
	private KeyMapping export;
	private KeyMapping reloadResources;

	public AutoI18nForge() {
		this.platform = new ModernClientPlatform(FMLPaths.GAMEDIR.get(), ForgeModScanner::scan);
		AutoI18nRuntime.initialize(platform);
		RegisterKeyMappingsEvent.BUS.addListener(this::registerKeys);
		TickEvent.ClientTickEvent.Post.BUS.addListener(event -> onClientTick());
		RegisterClientCommandsEvent.BUS.addListener(event ->
			CommandRegistrar.register(event.getDispatcher(), ModernClientPlatform::toComponent));
		MinecraftForge.registerConfigScreen((minecraft, parent) -> new ModernConfigScreen(parent, platform));
	}

	private void registerKeys(RegisterKeyMappingsEvent event) {
		KeyMapping.Category category = KeyMapping.Category.register(Identifier.fromNamespaceAndPath("autoi18n", "main"));
		int unbound = InputConstants.UNKNOWN.getValue();
		openConfig = new KeyMapping("key.autoi18n.open_config", InputConstants.Type.KEYBOARD, unbound, category);
		translateMissing = new KeyMapping("key.autoi18n.translate_missing", InputConstants.Type.KEYBOARD, unbound, category);
		export = new KeyMapping("key.autoi18n.export", InputConstants.Type.KEYBOARD, unbound, category);
		reloadResources = new KeyMapping("key.autoi18n.reload_resources", InputConstants.Type.KEYBOARD, unbound, category);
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
