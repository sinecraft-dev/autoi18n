package dev.sinecraft.autoi18n.core;

@FunctionalInterface
public interface TranslationProgressListener {
	void onProgress(TranslationProgress progress);

	TranslationProgressListener NONE = progress -> {
	};
}
