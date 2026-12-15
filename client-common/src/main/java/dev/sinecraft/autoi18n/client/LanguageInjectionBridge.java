package dev.sinecraft.autoi18n.client;

import java.util.Map;

/**
 * Entry points called from client mixins. All game/version specific code stays in the thin mixin
 * classes; the actual translation selection lives in the shared runtime.
 */
public final class LanguageInjectionBridge {
	private LanguageInjectionBridge() {
	}

	public static Map<String, String> onClientLanguageCreated(Map<String, String> storage) {
		return AutoI18nRuntime.injectLanguageStorage(storage);
	}

	public static boolean isInjectedKey(String key) {
		return AutoI18nRuntime.isInjectedKey(key);
	}

	/**
	 * Combines the immutable map vanilla passes to {@code ClientLanguage} with AutoI18n entries.
	 * Returns the original map unchanged when there is nothing to inject.
	 */
	public static Map<String, String> mergeInto(Map<String, String> original, Map<String, String> entries) {
		if (entries == null || entries.isEmpty()) {
			return original;
		}
		Map<String, String> merged = new java.util.HashMap<>(original == null ? Map.of() : original);
		merged.putAll(entries);
		return merged;
	}

	public static void onLanguageManagerReloaded() {
		AutoI18nRuntime.onExternalResourcesReloaded();
	}
}
