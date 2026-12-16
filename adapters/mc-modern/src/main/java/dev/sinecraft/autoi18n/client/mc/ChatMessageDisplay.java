package dev.sinecraft.autoi18n.client.mc;

import net.minecraft.client.Minecraft;
import net.minecraft.network.chat.Component;

/**
 * Version-specific chat display hook for Minecraft 26.4.
 */
public final class ChatMessageDisplay {
	private ChatMessageDisplay() {
	}

	public static boolean systemMessageIsOverlay(boolean flag) {
		return false;
	}

	public static void addChatLine(Component line) {
		Minecraft client = Minecraft.getInstance();
		if (client != null && client.gui != null && client.gui.hud != null && line != null) {
			client.gui.hud.getChat().addClientSystemMessage(line);
		}
	}

	public static void showOverlay(Component line) {
		Minecraft client = Minecraft.getInstance();
		if (client != null && client.gui != null && client.gui.hud != null && line != null) {
			client.gui.hud.setOverlayMessage(line, false);
		}
	}
}
