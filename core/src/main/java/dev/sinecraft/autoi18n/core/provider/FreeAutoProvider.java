package dev.sinecraft.autoi18n.core.provider;

import dev.sinecraft.autoi18n.core.CancellationToken;
import dev.sinecraft.autoi18n.core.ProviderProfile;

/**
 * Keyless fallback chain so players do not need any API key: tries the Bing web translator first
 * and falls back to MyMemory when it is unavailable or rate limited.
 */
public final class FreeAutoProvider extends BaseSingleItemProvider {
	private final BingFreeProvider bing;
	private final MyMemoryProvider myMemory;

	public FreeAutoProvider(ProviderProfile profile, ProviderContext context) {
		super("free_auto", profile, context);
		this.bing = new BingFreeProvider(profile, context);
		this.myMemory = new MyMemoryProvider(profile, context);
	}

	@Override
	protected String translateOne(String text, String sourceLocale, String targetLocale, CancellationToken cancel)
			throws ProviderException {
		ProviderException firstFailure;
		try {
			return bing.translateItem(text, sourceLocale, targetLocale, cancel);
		} catch (ProviderException e) {
			firstFailure = e;
		}
		try {
			return myMemory.translateItem(text, sourceLocale, targetLocale, cancel);
		} catch (ProviderException e) {
			throw new ProviderException("all_free_failed",
				"All keyless providers failed: bing=" + firstFailure.getMessage() + "; mymemory=" + e.getMessage(), false);
		}
	}
}
