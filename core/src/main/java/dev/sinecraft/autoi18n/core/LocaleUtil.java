package dev.sinecraft.autoi18n.core;

import java.util.Locale;

public final class LocaleUtil {
	private LocaleUtil() {
	}

	public static String normalize(String raw) {
		if (raw == null) {
			return "";
		}
		return raw.trim().toLowerCase(Locale.ROOT).replace('-', '_');
	}

	public static boolean isValidLocale(String raw) {
		String value = normalize(raw);
		return value.matches("[a-z]{2,3}(?:_[a-z0-9]{2,8})?");
	}

	public static String languageCode(String locale) {
		String value = normalize(locale);
		int underscore = value.indexOf('_');
		return underscore >= 0 ? value.substring(0, underscore) : value;
	}

	public static String effectiveTarget(AutoI18nConfig config, String gameLocale) {
		if (config.targetLocaleMode == AutoI18nConfig.TargetLocaleMode.FIXED) {
			String fixed = normalize(config.fixedTargetLocale);
			if (isValidLocale(fixed)) {
				return fixed;
			}
		}
		String game = normalize(gameLocale);
		return isValidLocale(game) ? game : AutoI18nConstants.SOURCE_LOCALE;
	}

	public static String displayName(String locale) {
		String normalized = normalize(locale);
		if (normalized.isEmpty()) {
			return "?";
		}
		String language = languageCode(normalized);
		String country = normalized.length() > language.length() + 1
			? normalized.substring(language.length() + 1).toUpperCase(Locale.ROOT)
			: "";
		Locale jdkLocale = country.isEmpty() ? Locale.forLanguageTag(language) : Locale.forLanguageTag(language + "-" + country);
		String name = jdkLocale.getDisplayName(Locale.ENGLISH);
		return name == null || name.isBlank() || name.equals(normalized) ? normalized : name + " (" + normalized + ")";
	}
}
