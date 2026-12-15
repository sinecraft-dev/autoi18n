package dev.sinecraft.autoi18n.core.provider;

import dev.sinecraft.autoi18n.core.ProviderProfile;

@FunctionalInterface
public interface ProviderFactory {
	TranslationProvider create(ProviderProfile profile, ProviderContext context);
}
