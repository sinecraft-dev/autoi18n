package dev.sinecraft.autoi18n.client.mixin;

import dev.sinecraft.autoi18n.client.LanguageInjectionBridge;
import net.minecraft.client.resources.language.ClientLanguage;
import net.minecraft.network.chat.Component;
import org.spongepowered.asm.mixin.Final;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Mutable;
import org.spongepowered.asm.mixin.Shadow;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;

import java.util.Map;

/**
 * NeoForge's ClientLanguage adds a componentStorage map and a three-argument constructor that
 * loads translations into it. Resource reloads construct ClientLanguage through that constructor,
 * so the injected storage map is assigned there, and pre-built components for injected keys are
 * bypassed so lookups fall back to the injected string.
 */
@Mixin(ClientLanguage.class)
public abstract class ClientLanguageComponentMixin {
	@Shadow
	@Final
	@Mutable
	private Map<String, String> storage;

	@Shadow
	@Final
	private Map<String, Component> componentStorage;

	@Inject(method = "<init>(Ljava/util/Map;ZLjava/util/Map;)V", at = @At("RETURN"))
	private void autoi18n$injectTranslations(Map<String, String> map, boolean rightToLeft,
			Map<String, Component> components, CallbackInfo ci) {
		this.storage = LanguageInjectionBridge.onClientLanguageCreated(this.storage);
	}

	@Inject(method = "getComponent", at = @At("HEAD"), cancellable = true)
	private void autoi18n$useInjectedTranslation(String key, CallbackInfoReturnable<Component> cir) {
		if (LanguageInjectionBridge.isInjectedKey(key)) {
			try {
				this.componentStorage.remove(key);
			} catch (UnsupportedOperationException ignored) {
				// The two-argument constructor backs this map with Map.of(); returning null is enough.
			}
			cir.setReturnValue(null);
		}
	}
}
