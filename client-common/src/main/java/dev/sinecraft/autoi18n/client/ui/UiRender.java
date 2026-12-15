package dev.sinecraft.autoi18n.client.ui;

import java.util.ArrayList;
import java.util.List;

final class UiRender {
	private UiRender() {
	}

	static String truncate(UiCanvas canvas, String text, int maxWidth) {
		if (text == null) {
			return "";
		}
		if (canvas.textWidth(text) <= maxWidth) {
			return text;
		}
		String ellipsis = "…";
		int budget = Math.max(0, maxWidth - canvas.textWidth(ellipsis));
		StringBuilder builder = new StringBuilder();
		for (int i = 0; i < text.length(); i++) {
			char c = text.charAt(i);
			if (canvas.textWidth(builder.toString() + c) > budget) {
				break;
			}
			builder.append(c);
		}
		return builder + ellipsis;
	}

	static String tailToWidth(UiCanvas canvas, String text, int cursor, int maxWidth) {
		if (cursor > text.length()) {
			cursor = text.length();
		}
		int start = 0;
		while (start < cursor && canvas.textWidth(text.substring(start, cursor)) > maxWidth) {
			start++;
		}
		return text.substring(start);
	}

	static List<String> wrap(UiCanvas canvas, String text, int maxWidth) {
		List<String> lines = new ArrayList<>();
		if (text == null || text.isEmpty()) {
			lines.add("");
			return lines;
		}
		for (String paragraph : text.split("\n", -1)) {
			if (paragraph.isEmpty()) {
				lines.add("");
				continue;
			}
			StringBuilder current = new StringBuilder();
			int lastSpace = -1;
			for (int i = 0; i < paragraph.length(); i++) {
				char c = paragraph.charAt(i);
				if (c == '\r') {
					continue;
				}
				if (current.isEmpty() || canvas.textWidth(current.toString() + c) <= maxWidth) {
					current.append(c);
					if (Character.isWhitespace(c)) {
						lastSpace = current.length() - 1;
					}
					continue;
				}
				if (lastSpace > 0 && !isCjk(c)) {
					String head = current.substring(0, lastSpace);
					String tail = current.substring(lastSpace + 1);
					lines.add(head);
					current.setLength(0);
					current.append(tail);
				} else {
					lines.add(current.toString());
					current.setLength(0);
				}
				current.append(c);
				if (Character.isWhitespace(c)) {
					lastSpace = current.length() - 1;
				}
			}
			if (!current.isEmpty()) {
				lines.add(current.toString());
			}
		}
		if (lines.isEmpty()) {
			lines.add("");
		}
		return lines;
	}

	private static boolean isCjk(char c) {
		Character.UnicodeScript script = Character.UnicodeScript.of(c);
		return script == Character.UnicodeScript.HAN
			|| script == Character.UnicodeScript.HIRAGANA
			|| script == Character.UnicodeScript.KATAKANA
			|| script == Character.UnicodeScript.HANGUL;
	}
}
