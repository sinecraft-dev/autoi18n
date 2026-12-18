package dev.sinecraft.autoi18n.core.provider;

import dev.sinecraft.autoi18n.core.CancellableSleep;
import dev.sinecraft.autoi18n.core.CancellationToken;
import dev.sinecraft.autoi18n.core.ProviderProfile;

import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

/**
 * Base class for vendor APIs that only accept a single text per request. Items in a batch are
 * still processed in one engine job, with requestDelayMs applied between HTTP calls.
 */
public abstract class BaseSingleItemProvider extends BaseProvider implements SingleItemTranslationProvider {
	protected BaseSingleItemProvider(String typeId, ProviderProfile profile, ProviderContext context) {
		super(typeId, profile, context);
	}

	protected abstract String translateOne(String text, String sourceLocale, String targetLocale,
			CancellationToken cancel) throws ProviderException;

	@Override
	public String translateItem(String text, String sourceLocale, String targetLocale, CancellationToken cancel)
			throws ProviderException {
		return translateOne(text, sourceLocale, targetLocale, cancel);
	}

	@Override
	public Map<String, String> translateBatch(List<TranslationItem> items, String sourceLocale, String targetLocale,
			CancellationToken cancel) throws ProviderException {
		Map<String, String> result = new LinkedHashMap<>();
		int index = 0;
		for (TranslationItem item : items) {
			if (cancel != null) {
				cancel.throwIfCancelled();
			}
			if (index > 0) {
				CancellableSleep.sleep(context.requestDelayMs(), cancel);
			}
			String translated = translateOne(item.text(), sourceLocale, targetLocale, cancel);
			if (translated != null && !translated.isBlank()) {
				result.put(item.id(), translated);
			}
			index++;
		}
		return result;
	}
}
