package dev.sinecraft.autoi18n.client.mc;

import dev.sinecraft.autoi18n.client.AutoI18nRuntime;
import net.minecraft.network.chat.ChatType;
import net.minecraft.network.chat.Component;

/**
 * Receives incoming chat lines from the per-version chat mixins and shows the translated result
 * as an extra line (or as the action bar overlay) without touching the original message.
 */
public final class ChatTranslationBridge {
	private ChatTranslationBridge() {
	}

	public static void onPlayerMessage(Component message, ChatType.Bound bound) {
		translateDecorated(message, bound);
	}

	public static void onDisguisedMessage(Component message, ChatType.Bound bound) {
		translateDecorated(message, bound);
	}

	public static void onSystemMessage(Component message, boolean overlayOrServerFlag) {
		if (ChatMessageDisplay.systemMessageIsOverlay(overlayOrServerFlag)) {
			onActionBar(message);
		} else {
			translateSystem(message);
		}
	}

	public static void onActionBar(Component message) {
		String text = plainText(message);
		if (text.isBlank()) {
			return;
		}
		AutoI18nRuntime.translateChatMessage(text, translated ->
			ChatMessageDisplay.showOverlay(Component.literal(translated)));
	}

	private static void translateDecorated(Component message, ChatType.Bound bound) {
		String text = plainText(message);
		if (text.isBlank()) {
			return;
		}
		AutoI18nRuntime.translateChatMessage(text, translated -> {
			Component line = bound == null ? Component.literal(translated) : bound.decorate(Component.literal(translated));
			ChatMessageDisplay.addChatLine(line);
		});
	}

	private static void translateSystem(Component message) {
		String text = plainText(message);
		if (text.isBlank()) {
			return;
		}
		AutoI18nRuntime.translateChatMessage(text, translated -> ChatMessageDisplay.addChatLine(
			Component.translatable("autoi18n.chat.prefix").append(" ").append(Component.literal(translated))));
	}

	private static String plainText(Component message) {
		if (message == null) {
			return "";
		}
		return message.getString().replaceAll("\u00A7.", "").trim();
	}
}
