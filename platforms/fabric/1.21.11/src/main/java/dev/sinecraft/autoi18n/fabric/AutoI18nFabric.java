package dev.sinecraft.autoi18n.fabric;

import com.mojang.blaze3d.platform.InputConstants;
import com.mojang.brigadier.arguments.StringArgumentType;
import dev.sinecraft.autoi18n.client.AutoI18nRuntime;
import dev.sinecraft.autoi18n.client.LocalizedText;
import dev.sinecraft.autoi18n.client.RuntimeStatus;
import dev.sinecraft.autoi18n.client.mc.LegacyBClientPlatform;
import dev.sinecraft.autoi18n.core.LanguageInventory;
import dev.sinecraft.autoi18n.core.ProviderProfile;
import net.fabricmc.api.ClientModInitializer;
import net.fabricmc.fabric.api.client.command.v2.ClientCommandManager;
import net.fabricmc.fabric.api.client.command.v2.ClientCommandRegistrationCallback;
import net.fabricmc.fabric.api.client.command.v2.FabricClientCommandSource;
import net.fabricmc.fabric.api.client.event.lifecycle.v1.ClientTickEvents;
import net.fabricmc.fabric.api.client.keybinding.v1.KeyBindingHelper;
import net.fabricmc.loader.api.FabricLoader;
import net.minecraft.client.KeyMapping;
import net.minecraft.client.Minecraft;
import net.minecraft.network.chat.Component;
import net.minecraft.resources.Identifier;

public final class AutoI18nFabric implements ClientModInitializer {
	private static LegacyBClientPlatform platform;
	private static boolean keysInitialized;
	private static KeyMapping openConfig;
	private static KeyMapping translateMissing;
	private static KeyMapping export;
	private static KeyMapping reloadResources;

	public static LegacyBClientPlatform platform() {
		return platform;
	}

	@Override
	public void onInitializeClient() {
		platform = new LegacyBClientPlatform(FabricLoader.getInstance().getGameDir(), FabricModScanner::scan);
		AutoI18nRuntime.initialize(platform);
		initKeys();
		ClientTickEvents.END_CLIENT_TICK.register(AutoI18nFabric::onEndClientTick);
		registerCommands();
	}

	private static void onEndClientTick(Minecraft client) {
		AutoI18nRuntime.onClientTick();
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

	private static synchronized void initKeys() {
		if (keysInitialized) {
			return;
		}
		KeyMapping.Category category = KeyMapping.Category.register(Identifier.fromNamespaceAndPath("autoi18n", "main"));
		int unbound = InputConstants.UNKNOWN.getValue();
		openConfig = KeyBindingHelper.registerKeyBinding(new KeyMapping("key.autoi18n.open_config",
			InputConstants.Type.KEYSYM, unbound, category));
		translateMissing = KeyBindingHelper.registerKeyBinding(new KeyMapping("key.autoi18n.translate_missing",
			InputConstants.Type.KEYSYM, unbound, category));
		export = KeyBindingHelper.registerKeyBinding(new KeyMapping("key.autoi18n.export",
			InputConstants.Type.KEYSYM, unbound, category));
		reloadResources = KeyBindingHelper.registerKeyBinding(new KeyMapping("key.autoi18n.reload_resources",
			InputConstants.Type.KEYSYM, unbound, category));
		keysInitialized = true;
	}

	private static void registerCommands() {
		ClientCommandRegistrationCallback.EVENT.register((dispatcher, buildContext) -> dispatcher.register(
			ClientCommandManager.literal("autoi18n")
				.then(ClientCommandManager.literal("translate")
					.executes(context -> translate(context.getSource(), "all"))
					.then(ClientCommandManager.argument("namespace", StringArgumentType.word())
						.suggests((context, builder) -> {
							builder.suggest("all");
							for (String namespace : AutoI18nRuntime.inventory().namespaces().keySet()) {
								builder.suggest(namespace);
							}
							return builder.buildFuture();
						})
						.executes(context -> translate(context.getSource(),
							StringArgumentType.getString(context, "namespace")))))
				.then(ClientCommandManager.literal("export")
					.executes(context -> export(context.getSource())))
				.then(ClientCommandManager.literal("status")
					.executes(context -> status(context.getSource())))
				.then(ClientCommandManager.literal("reload")
					.executes(context -> reload(context.getSource())))
				.then(ClientCommandManager.literal("config")
					.executes(context -> config(context.getSource())))
		));
	}

	private static Component tr(LocalizedText text) {
		return LegacyBClientPlatform.toComponent(text);
	}

	private static int translate(FabricClientCommandSource source, String namespace) {
		if (AutoI18nRuntime.isBusy()) {
			source.sendError(tr(LocalizedText.of("autoi18n.command.busy")));
			return 0;
		}
		if (AutoI18nRuntime.startTranslate(namespace)) {
			source.sendFeedback(tr(LocalizedText.of("autoi18n.command.translate_started", namespace,
				AutoI18nRuntime.effectiveTargetLocale())));
			return 1;
		}
		String detail = AutoI18nRuntime.status().lastError;
		source.sendError(detail.isBlank()
			? tr(LocalizedText.of("autoi18n.command.start_failed"))
			: tr(LocalizedText.of("autoi18n.command.start_failed_detail", detail)));
		return 0;
	}

	private static int export(FabricClientCommandSource source) {
		if (AutoI18nRuntime.startExport()) {
			source.sendFeedback(tr(LocalizedText.of("autoi18n.command.export_started")));
			return 1;
		}
		source.sendError(tr(LocalizedText.of("autoi18n.command.busy")));
		return 0;
	}

	private static int status(FabricClientCommandSource source) {
		LanguageInventory inventory = AutoI18nRuntime.inventory();
		String target = AutoI18nRuntime.effectiveTargetLocale();
		ProviderProfile profile = AutoI18nRuntime.configCopy().activeProfile();
		String provider = profile == null ? "-" : profile.name + " (" + profile.type + ")";
		int missing = inventory.missingKeyCount(target);
		RuntimeStatus status = AutoI18nRuntime.status();
		source.sendFeedback(tr(LocalizedText.of("autoi18n.command.status", target, provider,
			inventory.namespaces().size(), inventory.mods().size(), missing, tr(status.message))));
		if (!status.lastError.isBlank()) {
			source.sendFeedback(tr(LocalizedText.of("autoi18n.command.status_error", status.lastError)));
		}
		if (!inventory.modsWithoutEnUsLang().isEmpty()) {
			source.sendFeedback(tr(LocalizedText.of("autoi18n.command.status_no_lang",
				inventory.modsWithoutEnUsLang().size())));
		}
		return 1;
	}

	private static int reload(FabricClientCommandSource source) {
		if (AutoI18nRuntime.startPackRebuild(true)) {
			source.sendFeedback(tr(LocalizedText.of("autoi18n.command.reload_started")));
			return 1;
		}
		source.sendError(tr(LocalizedText.of("autoi18n.command.busy")));
		return 0;
	}

	private static int config(FabricClientCommandSource source) {
		AutoI18nRuntime.openConfig();
		return 1;
	}
}
