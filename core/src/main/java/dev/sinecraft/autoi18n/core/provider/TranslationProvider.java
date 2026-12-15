package dev.sinecraft.autoi18n.core.provider;

import dev.sinecraft.autoi18n.core.CancellationToken;

import java.util.List;
import java.util.Map;

/**
 * Service provider interface for translation backends. Implementations must return a mapping from
 * the original item id (lang key) to its translated text. Missing keys are retried or reported by
 * the translation engine; invalid translations are rejected there as well.
 */
public interface TranslationProvider {
	String typeId();

	Map<String, String> translateBatch(List<TranslationItem> items, String sourceLocale, String targetLocale,
			CancellationToken cancel) throws ProviderException;

	default String testConnection(String targetLocale, CancellationToken cancel) throws ProviderException {
		Map<String, String> result = translateBatch(List.of(new TranslationItem("autoi18n.test", "Hello, Minecraft!")),
			"en_us", targetLocale, cancel);
		String value = result.get("autoi18n.test");
		if (value == null || value.isBlank()) {
			throw ProviderException.parse("Provider returned no translation for the connection test");
		}
		return value;
	}
}
