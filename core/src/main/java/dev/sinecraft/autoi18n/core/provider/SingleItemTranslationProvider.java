package dev.sinecraft.autoi18n.core.provider;

import dev.sinecraft.autoi18n.core.CancellationToken;

/**
 * Providers that translate exactly one text per HTTP request. The engine detects this interface
 * and drives the per-key loop itself so progress, checkpoints and cancellation are reported for
 * every individual key instead of waiting for a whole batch to finish.
 */
public interface SingleItemTranslationProvider extends TranslationProvider {
	String translateItem(String text, String sourceLocale, String targetLocale, CancellationToken cancel)
		throws ProviderException;
}
