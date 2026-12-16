package dev.sinecraft.autoi18n.client.mixin;

import dev.sinecraft.autoi18n.client.mc.ChatTranslationBridge;
import net.minecraft.client.multiplayer.chat.ChatListener;
import net.minecraft.network.chat.Component;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

@Mixin(ChatListener.class)
public abstract class ChatOverlayMixin {
	@Inject(method = "handleOverlay", at = @At("HEAD"))
	private void autoi18n$translateOverlay(Component message, CallbackInfo ci) {
		ChatTranslationBridge.onActionBar(message);
	}
}
