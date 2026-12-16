package dev.sinecraft.autoi18n.client.mixin;

import com.mojang.authlib.GameProfile;
import dev.sinecraft.autoi18n.client.mc.ChatTranslationBridge;
import net.minecraft.client.multiplayer.chat.ChatListener;
import net.minecraft.network.chat.ChatType;
import net.minecraft.network.chat.Component;
import net.minecraft.network.chat.PlayerChatMessage;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

@Mixin(ChatListener.class)
public abstract class ChatListenerMixin {
	@Inject(method = "handlePlayerChatMessage", at = @At("HEAD"))
	private void autoi18n$translatePlayerMessage(PlayerChatMessage message, GameProfile sender, ChatType.Bound bound,
			CallbackInfo ci) {
		if (message != null) {
			ChatTranslationBridge.onPlayerMessage(message.decoratedContent(), bound);
		}
	}

	@Inject(method = "handleDisguisedChatMessage", at = @At("HEAD"))
	private void autoi18n$translateDisguisedMessage(Component message, ChatType.Bound bound, CallbackInfo ci) {
		ChatTranslationBridge.onDisguisedMessage(message, bound);
	}

	@Inject(method = "handleSystemMessage", at = @At("HEAD"))
	private void autoi18n$translateSystemMessage(Component message, boolean overlayOrServerFlag, CallbackInfo ci) {
		ChatTranslationBridge.onSystemMessage(message, overlayOrServerFlag);
	}
}
