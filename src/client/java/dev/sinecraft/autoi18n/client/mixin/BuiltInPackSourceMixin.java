package dev.sinecraft.autoi18n.client.mixin;

import dev.sinecraft.autoi18n.client.GeneratedPackInjector;
import net.minecraft.client.resources.ClientPackSource;
import net.minecraft.server.packs.repository.BuiltInPackSource;
import net.minecraft.server.packs.repository.Pack;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

import java.util.function.Consumer;

@Mixin(BuiltInPackSource.class)
public abstract class BuiltInPackSourceMixin {
	@Inject(method = "loadPacks(Ljava/util/function/Consumer;)V", at = @At("RETURN"))
	private void autoi18n$appendGeneratedPack(Consumer<Pack> consumer, CallbackInfo ci) {
		if ((Object) this instanceof ClientPackSource) {
			GeneratedPackInjector.addGeneratedPack(consumer);
		}
	}
}
