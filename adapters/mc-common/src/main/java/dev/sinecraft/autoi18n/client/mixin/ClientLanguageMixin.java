package dev.sinecraft.autoi18n.client.mixin;

import dev.sinecraft.autoi18n.client.LanguageInjectionBridge;
import net.minecraft.client.resources.language.ClientLanguage;
import org.spongepowered.asm.mixin.Final;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Mutable;
import org.spongepowered.asm.mixin.Shadow;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

import java.util.Map;

@Mixin(ClientLanguage.class)
public abstract class ClientLanguageMixin {
	@Shadow
	@Final
	@Mutable
	private Map<String, String> storage;

	@Inject(method = "<init>(Ljava/util/Map;Z)V", at = @At("RETURN"))
	private void autoi18n$injectTranslations(Map<String, String> map, boolean rightToLeft, CallbackInfo ci) {
		this.storage = LanguageInjectionBridge.onClientLanguageCreated(this.storage);
	}
}
