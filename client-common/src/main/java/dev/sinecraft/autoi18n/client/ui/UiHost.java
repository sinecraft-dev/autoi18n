package dev.sinecraft.autoi18n.client.ui;

import dev.sinecraft.autoi18n.client.LocalizedText;

public interface UiHost {
	String clipboardGet();

	void clipboardSet(String text);

	String translate(LocalizedText text);

	default void openUri(String url) {
		dev.sinecraft.autoi18n.client.UrlOpener.open(url);
	}
}
