package dev.sinecraft.autoi18n.client.mixin;

import dev.sinecraft.autoi18n.client.LanguageInjectionBridge;
import net.minecraft.client.resources.language.LanguageManager;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

@Mixin(LanguageManager.class)
public abstract class LanguageManagerMixin {
	@Inject(method = "onResourceManagerReload", at = @At("RETURN"))
	private void autoi18n$afterLanguageReload(CallbackInfo ci) {
		LanguageInjectionBridge.onLanguageManagerReloaded();
	}
}
