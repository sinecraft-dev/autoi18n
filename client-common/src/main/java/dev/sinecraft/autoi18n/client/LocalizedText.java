package dev.sinecraft.autoi18n.client;

import java.util.Arrays;

/**
 * Platform-neutral text reference: either a translation key with arguments or a literal string.
 * Each platform resolves it through its own Component.translatable implementation so the mod UI
 * automatically follows the in-game language.
 */
public final class LocalizedText {
	private final String key;
	private final String literal;
	private final Object[] args;

	private LocalizedText(String key, String literal, Object[] args) {
		this.key = key;
		this.literal = literal;
		this.args = args == null ? new Object[0] : args;
	}

	public static LocalizedText of(String key, Object... args) {
		return new LocalizedText(key, null, args);
	}

	public static LocalizedText literal(String text) {
		return new LocalizedText(null, text == null ? "" : text, null);
	}

	public static String resolve(LocalizedText text) {
		if (text == null) {
			return "";
		}
		return text.key != null ? text.key : text.literal;
	}

	public String key() {
		return key;
	}

	public String literal() {
		return literal;
	}

	public Object[] args() {
		return args;
	}

	public boolean isLiteral() {
		return key == null;
	}

	public Object[] copyArgs() {
		return Arrays.copyOf(args, args.length);
	}

	@Override
	public String toString() {
		return resolve(this);
	}
}
