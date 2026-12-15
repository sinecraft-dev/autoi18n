package dev.sinecraft.autoi18n.client;

import com.mojang.blaze3d.platform.InputConstants;
import dev.sinecraft.autoi18n.core.AutoI18nConstants;
import net.fabricmc.api.ClientModInitializer;
import net.fabricmc.fabric.api.client.event.lifecycle.v1.ClientTickEvents;
import net.fabricmc.fabric.api.client.keymapping.v1.KeyMappingHelper;
import net.fabricmc.fabric.api.resource.v1.ResourceLoader;
import net.fabricmc.fabric.api.resource.v1.reloader.SimpleReloadListener;
import net.minecraft.client.KeyMapping;
import net.minecraft.client.Minecraft;
import net.minecraft.resources.Identifier;
import net.minecraft.server.packs.PackType;
import net.minecraft.server.packs.resources.PreparableReloadListener;

public final class AutoI18nClient implements ClientModInitializer {
	@Override
	public void onInitializeClient() {
		ClientRuntime.initialize();
		Keys.init();
		ClientTickEvents.END_CLIENT_TICK.register(AutoI18nClient::onEndClientTick);
		AutoI18nCommands.register();
		ResourceLoader.get(PackType.CLIENT_RESOURCES).registerReloadListener(
			Identifier.fromNamespaceAndPath(AutoI18nConstants.MOD_ID, "reload_notifier"),
			new SimpleReloadListener<Void>() {
				@Override
				protected Void prepare(PreparableReloadListener.SharedState state) {
					return null;
				}

				@Override
				protected void apply(Void prepared, PreparableReloadListener.SharedState state) {
					ClientRuntime.onResourcesReloaded();
				}
			});
	}

	private static void onEndClientTick(Minecraft client) {
		ClientRuntime.onClientTick(client);
		while (Keys.openConfig.consumeClick()) {
			ClientRuntime.openConfig(client, client.gui.screen());
		}
		while (Keys.translateMissing.consumeClick()) {
			ClientRuntime.startTranslate("all");
		}
		while (Keys.export.consumeClick()) {
			ClientRuntime.startExport();
		}
		while (Keys.reloadResources.consumeClick()) {
			ClientRuntime.startPackRebuild(true);
		}
	}

	private static final class Keys {
		private static boolean initialized;
		private static KeyMapping openConfig;
		private static KeyMapping translateMissing;
		private static KeyMapping export;
		private static KeyMapping reloadResources;

		private static synchronized void init() {
			if (initialized) {
				return;
			}
			KeyMapping.Category category = KeyMapping.Category.register(
				Identifier.fromNamespaceAndPath(AutoI18nConstants.MOD_ID, "main"));
			int unbound = InputConstants.UNKNOWN.getValue();
			openConfig = KeyMappingHelper.registerKeyMapping(new KeyMapping("key.autoi18n.open_config",
				InputConstants.Type.KEYBOARD, unbound, category));
			translateMissing = KeyMappingHelper.registerKeyMapping(new KeyMapping("key.autoi18n.translate_missing",
				InputConstants.Type.KEYBOARD, unbound, category));
			export = KeyMappingHelper.registerKeyMapping(new KeyMapping("key.autoi18n.export",
				InputConstants.Type.KEYBOARD, unbound, category));
			reloadResources = KeyMappingHelper.registerKeyMapping(new KeyMapping("key.autoi18n.reload_resources",
				InputConstants.Type.KEYBOARD, unbound, category));
			initialized = true;
		}
	}
}
