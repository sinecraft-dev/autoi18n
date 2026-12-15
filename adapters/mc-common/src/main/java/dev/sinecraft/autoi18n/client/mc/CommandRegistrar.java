package dev.sinecraft.autoi18n.client.mc;

import com.mojang.brigadier.CommandDispatcher;
import com.mojang.brigadier.arguments.StringArgumentType;
import dev.sinecraft.autoi18n.client.AutoI18nRuntime;
import dev.sinecraft.autoi18n.client.LocalizedText;
import dev.sinecraft.autoi18n.client.RuntimeStatus;
import dev.sinecraft.autoi18n.core.LanguageInventory;
import dev.sinecraft.autoi18n.core.ProviderProfile;
import net.minecraft.commands.CommandSourceStack;
import net.minecraft.commands.Commands;
import net.minecraft.network.chat.Component;

import java.util.function.Function;

/**
 * Registers the shared client-side /autoi18n command tree on loaders whose command source is
 * {@link CommandSourceStack}.
 */
public final class CommandRegistrar {
	private CommandRegistrar() {
	}

	public static void register(CommandDispatcher<CommandSourceStack> dispatcher, Function<LocalizedText, Component> translator) {
		dispatcher.register(Commands.literal("autoi18n")
			.then(Commands.literal("translate")
				.executes(context -> translate(context.getSource(), "all", translator))
				.then(Commands.argument("namespace", StringArgumentType.word())
					.suggests((context, builder) -> {
						builder.suggest("all");
						for (String namespace : AutoI18nRuntime.inventory().namespaces().keySet()) {
							builder.suggest(namespace);
						}
						return builder.buildFuture();
					})
					.executes(context -> translate(context.getSource(),
						StringArgumentType.getString(context, "namespace"), translator))))
			.then(Commands.literal("export")
				.executes(context -> export(context.getSource(), translator)))
			.then(Commands.literal("status")
				.executes(context -> status(context.getSource(), translator)))
			.then(Commands.literal("reload")
				.executes(context -> reload(context.getSource(), translator)))
			.then(Commands.literal("config")
				.executes(context -> config(context.getSource(), translator)))
		);
	}

	private static int translate(CommandSourceStack source, String namespace, Function<LocalizedText, Component> tr) {
		if (AutoI18nRuntime.isBusy()) {
			source.sendFailure(tr.apply(LocalizedText.of("autoi18n.command.busy")));
			return 0;
		}
		if (AutoI18nRuntime.startTranslate(namespace)) {
			source.sendSuccess(() -> tr.apply(LocalizedText.of("autoi18n.command.translate_started", namespace,
				AutoI18nRuntime.effectiveTargetLocale())), false);
			return 1;
		}
		String detail = AutoI18nRuntime.status().lastError;
		source.sendFailure(detail.isBlank()
			? tr.apply(LocalizedText.of("autoi18n.command.start_failed"))
			: tr.apply(LocalizedText.of("autoi18n.command.start_failed_detail", detail)));
		return 0;
	}

	private static int export(CommandSourceStack source, Function<LocalizedText, Component> tr) {
		if (AutoI18nRuntime.startExport()) {
			source.sendSuccess(() -> tr.apply(LocalizedText.of("autoi18n.command.export_started")), false);
			return 1;
		}
		source.sendFailure(tr.apply(LocalizedText.of("autoi18n.command.busy")));
		return 0;
	}

	private static int status(CommandSourceStack source, Function<LocalizedText, Component> tr) {
		LanguageInventory inventory = AutoI18nRuntime.inventory();
		String target = AutoI18nRuntime.effectiveTargetLocale();
		ProviderProfile profile = AutoI18nRuntime.configCopy().activeProfile();
		String provider = profile == null ? "-" : profile.name + " (" + profile.type + ")";
		int missing = inventory.missingKeyCount(target);
		RuntimeStatus status = AutoI18nRuntime.status();
		source.sendSuccess(() -> tr.apply(LocalizedText.of("autoi18n.command.status", target, provider,
			inventory.namespaces().size(), inventory.mods().size(), missing, tr.apply(status.message))), false);
		if (!status.lastError.isBlank()) {
			source.sendSuccess(() -> tr.apply(LocalizedText.of("autoi18n.command.status_error", status.lastError)), false);
		}
		if (!inventory.modsWithoutEnUsLang().isEmpty()) {
			source.sendSuccess(() -> tr.apply(LocalizedText.of("autoi18n.command.status_no_lang",
				inventory.modsWithoutEnUsLang().size())), false);
		}
		return 1;
	}

	private static int reload(CommandSourceStack source, Function<LocalizedText, Component> tr) {
		if (AutoI18nRuntime.startPackRebuild(true)) {
			source.sendSuccess(() -> tr.apply(LocalizedText.of("autoi18n.command.reload_started")), false);
			return 1;
		}
		source.sendFailure(tr.apply(LocalizedText.of("autoi18n.command.busy")));
		return 0;
	}

	private static int config(CommandSourceStack source, Function<LocalizedText, Component> tr) {
		AutoI18nRuntime.openConfig();
		return 1;
	}
}
