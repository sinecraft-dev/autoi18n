package dev.sinecraft.autoi18n.core;

import java.util.List;
import java.util.Map;

@FunctionalInterface
public interface TranslationProgressListener {
	void onProgress(TranslationProgress progress);

	default void onRequest(List<String> keys) {
	}

	default void onKey(String key, String translation, String failureReason) {
	}

	default void onCheckpoint(CacheFile cache, Map<String, FailureRecord> failures) {
	}

	TranslationProgressListener NONE = progress -> {
	};
}
