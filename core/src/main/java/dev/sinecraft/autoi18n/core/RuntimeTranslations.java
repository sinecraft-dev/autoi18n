package dev.sinecraft.autoi18n.core;

import java.io.IOException;
import java.util.Map;
import java.util.TreeMap;

/**
 * Resolves the translations AutoI18n supplies at runtime for one target locale, grouped by namespace.
 * Shared by the generated resource pack builder and the client language injection bridge.
 */
public final class RuntimeTranslations {
	private RuntimeTranslations() {
	}

	public static Map<String, Map<String, String>> collect(LanguageInventory inventory, AutoI18nConfig config,
			String locale, String providerName, CacheStore cacheStore, OverrideStore overrideStore) throws IOException {
		AutoI18nConfig active = config == null ? AutoI18nConfig.defaults() : config.copy();
		String normalizedLocale = LocaleUtil.normalize(locale);
		Map<String, Map<String, String>> result = new TreeMap<>();
		for (NamespaceInventory namespace : inventory.namespaces().values()) {
			if (!namespace.hasEnUs()) {
				continue;
			}
			CacheFile cache = cacheStore.load(providerName, normalizedLocale, namespace.namespace());
			Map<String, String> overrides = overrideStore.load(normalizedLocale, namespace.namespace());
			EffectiveTranslations effective = EffectiveTranslations.resolve(namespace.namespace(), normalizedLocale,
				namespace.enUs(), namespace.language(normalizedLocale), cache, overrides, active.protection,
				active.overwriteExistingMachineTranslations);
			Map<String, String> entries = effective.runtimeEntries();
			if (!entries.isEmpty()) {
				result.put(namespace.namespace(), entries);
			}
		}
		return result;
	}

	public static Map<String, String> merged(LanguageInventory inventory, AutoI18nConfig config, String locale,
			String providerName, CacheStore cacheStore, OverrideStore overrideStore) throws IOException {
		Map<String, String> merged = new TreeMap<>();
		for (Map<String, String> entries : collect(inventory, config, locale, providerName, cacheStore, overrideStore).values()) {
			merged.putAll(entries);
		}
		return merged;
	}
}
