package dev.sinecraft.autoi18n.core;

public final class TranslationCancelledException extends RuntimeException {
	public TranslationCancelledException() {
		super("Translation cancelled");
	}
}
