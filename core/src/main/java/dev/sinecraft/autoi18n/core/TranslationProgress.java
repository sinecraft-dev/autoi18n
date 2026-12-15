package dev.sinecraft.autoi18n.core;

public record TranslationProgress(int processed, int total, int translated, int failed, int cacheHits,
		int overridesResolved, int batches, int requests, boolean cancelled, String currentKey) {
	public TranslationProgress withCurrentKey(String key) {
		return new TranslationProgress(processed, total, translated, failed, cacheHits, overridesResolved, batches, requests, cancelled, key);
	}
}
