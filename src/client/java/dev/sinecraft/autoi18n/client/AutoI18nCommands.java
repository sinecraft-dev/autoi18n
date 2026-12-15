package dev.sinecraft.autoi18n.client;

import com.mojang.brigadier.arguments.StringArgumentType;
import dev.sinecraft.autoi18n.core.LanguageInventory;
import dev.sinecraft.autoi18n.core.NamespaceInventory;
import dev.sinecraft.autoi18n.core.ProviderProfile;
import net.fabricmc.fabric.api.client.command.v2.ClientCommandRegistrationCallback;
import net.fabricmc.fabric.api.client.command.v2.ClientCommands;
import net.fabricmc.fabric.api.client.command.v2.FabricClientCommandSource;
import net.minecraft.network.chat.Component;

public final class AutoI18nCommands {
	private AutoI18nCommands() {
	}

	public static void register() {
		ClientCommandRegistrationCallback.EVENT.register((dispatcher, buildContext) -> dispatcher.register(
			ClientCommands.literal("autoi18n")
				.then(ClientCommands.literal("translate")
					.executes(context -> translate(context.getSource(), "all"))
					.then(ClientCommands.argument("namespace", StringArgumentType.word())
						.suggests((context, builder) -> {
							builder.suggest("all");
							for (String namespace : ClientRuntime.inventory().namespaces().keySet()) {
								builder.suggest(namespace);
							}
							return builder.buildFuture();
						})
						.executes(context -> translate(context.getSource(),
							StringArgumentType.getString(context, "namespace")))))
				.then(ClientCommands.literal("export")
					.executes(context -> export(context.getSource())))
				.then(ClientCommands.literal("status")
					.executes(context -> status(context.getSource())))
				.then(ClientCommands.literal("reload")
					.executes(context -> reload(context.getSource())))
				.then(ClientCommands.literal("config")
					.executes(context -> config(context.getSource())))
		));
	}

	private static int translate(FabricClientCommandSource source, String namespace) {
		if (ClientRuntime.isBusy()) {
			source.sendError(Component.translatable("autoi18n.command.busy"));
			return 0;
		}
		if (ClientRuntime.startTranslate(namespace)) {
			source.sendFeedback(Component.translatable("autoi18n.command.translate_started", namespace,
				ClientRuntime.effectiveTargetLocale()));
			return 1;
		}
		String detail = ClientRuntime.status().lastError;
		source.sendError(detail.isBlank()
			? Component.translatable("autoi18n.command.start_failed")
			: Component.translatable("autoi18n.command.start_failed_detail", detail));
		return 0;
	}

	private static int export(FabricClientCommandSource source) {
		if (ClientRuntime.startExport()) {
			source.sendFeedback(Component.translatable("autoi18n.command.export_started"));
			return 1;
		}
		source.sendError(Component.translatable("autoi18n.command.busy"));
		return 0;
	}

	private static int status(FabricClientCommandSource source) {
		LanguageInventory inventory = ClientRuntime.inventory();
		String target = ClientRuntime.effectiveTargetLocale();
		ProviderProfile profile = ClientRuntime.configCopy().activeProfile();
		String provider = profile == null ? "-" : profile.name + " (" + profile.type + ")";
		int missing = inventory.missingKeyCount(target);
		RuntimeStatus status = ClientRuntime.status();
		source.sendFeedback(Component.translatable("autoi18n.command.status",
			target, provider, inventory.namespaces().size(), inventory.mods().size(), missing, status.message));
		if (!status.lastError.isBlank()) {
			source.sendFeedback(Component.translatable("autoi18n.command.status_error", status.lastError));
		}
		if (inventory.modsWithoutEnUsLang().size() > 0) {
			source.sendFeedback(Component.translatable("autoi18n.command.status_no_lang",
				inventory.modsWithoutEnUsLang().size()));
		}
		return 1;
	}

	private static int reload(FabricClientCommandSource source) {
		if (ClientRuntime.startPackRebuild(true)) {
			source.sendFeedback(Component.translatable("autoi18n.command.reload_started"));
			return 1;
		}
		source.sendError(Component.translatable("autoi18n.command.busy"));
		return 0;
	}

	private static int config(FabricClientCommandSource source) {
		ClientRuntime.openConfig(source.getClient(), null);
		return 1;
	}
}
