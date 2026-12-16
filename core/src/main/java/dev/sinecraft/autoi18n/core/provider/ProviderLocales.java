package dev.sinecraft.autoi18n.core.provider;

import dev.sinecraft.autoi18n.core.AutoI18nConstants;
import dev.sinecraft.autoi18n.core.LocaleUtil;

import java.util.Locale;

public final class ProviderLocales {
	private ProviderLocales() {
	}

	public static boolean isAuto(String locale) {
		return AutoI18nConstants.AUTO_SOURCE_LOCALE.equals(LocaleUtil.normalize(locale));
	}

	public static String englishName(String locale) {
		String normalized = LocaleUtil.normalize(locale);
		return switch (normalized) {
			case "auto" -> "the detected source language";
			case "zh_cn", "zh_hans" -> "Simplified Chinese";
			case "zh_tw", "zh_hk", "zh_hant" -> "Traditional Chinese";
			case "en_us" -> "English";
			case "ja_jp" -> "Japanese";
			case "ko_kr" -> "Korean";
			case "fr_fr" -> "French";
			case "de_de" -> "German";
			case "es_es" -> "Spanish";
			case "pt_br" -> "Brazilian Portuguese";
			case "pt_pt" -> "Portuguese";
			case "ru_ru" -> "Russian";
			case "it_it" -> "Italian";
			case "pl_pl" -> "Polish";
			case "tr_tr" -> "Turkish";
			case "uk_ua" -> "Ukrainian";
			case "nl_nl" -> "Dutch";
			case "cs_cz" -> "Czech";
			case "sv_se" -> "Swedish";
			case "vi_vn" -> "Vietnamese";
			case "th_th" -> "Thai";
			case "id_id" -> "Indonesian";
			case "ar_sa" -> "Arabic";
			default -> LocaleUtil.displayName(normalized);
		};
	}

	public static String language(String locale) {
		return LocaleUtil.languageCode(locale);
	}

	public static String deeplTarget(String locale) {
		return switch (LocaleUtil.normalize(locale)) {
			case "zh_cn", "zh_hans" -> "ZH-HANS";
			case "zh_tw", "zh_hk", "zh_hant" -> "ZH-HANT";
			case "en_us" -> "EN-US";
			case "en_gb" -> "EN-GB";
			case "pt_br" -> "PT-BR";
			case "pt_pt" -> "PT-PT";
			default -> LocaleUtil.languageCode(locale).toUpperCase(Locale.ROOT);
		};
	}

	public static String deeplSource(String locale) {
		return LocaleUtil.languageCode(locale).toUpperCase(Locale.ROOT);
	}

	public static String googleTarget(String locale) {
		return switch (LocaleUtil.normalize(locale)) {
			case "zh_cn" -> "zh-CN";
			case "zh_tw", "zh_hk" -> "zh-TW";
			case "pt_br" -> "pt";
			default -> LocaleUtil.languageCode(locale);
		};
	}

	/**
	 * Locale code used by the keyless web endpoints (Google web translate, MyMemory).
	 */
	public static String webTarget(String locale) {
		return googleTarget(locale);
	}

	public static String azureTarget(String locale) {
		return switch (LocaleUtil.normalize(locale)) {
			case "zh_cn" -> "zh-Hans";
			case "zh_tw", "zh_hk" -> "zh-Hant";
			case "pt_br" -> "pt";
			default -> LocaleUtil.languageCode(locale);
		};
	}

	public static String libretranslateTarget(String locale) {
		return switch (LocaleUtil.normalize(locale)) {
			case "zh_cn" -> "zh";
			case "zh_tw", "zh_hk" -> "zt";
			case "pt_br" -> "pt";
			default -> LocaleUtil.languageCode(locale);
		};
	}

	public static String baiduTarget(String locale) {
		return switch (LocaleUtil.normalize(locale)) {
			case "zh_cn" -> "zh";
			case "zh_tw", "zh_hk" -> "cht";
			case "ja_jp" -> "jp";
			case "ko_kr" -> "kor";
			case "fr_fr" -> "fra";
			case "es_es" -> "spa";
			case "pt_br", "pt_pt" -> "pt";
			case "de_de" -> "de";
			case "ru_ru" -> "ru";
			case "it_it" -> "it";
			default -> LocaleUtil.languageCode(locale);
		};
	}

	public static String youdaoTarget(String locale) {
		return switch (LocaleUtil.normalize(locale)) {
			case "zh_cn" -> "zh-CHS";
			case "zh_tw", "zh_hk" -> "zh-CHT";
			case "ja_jp" -> "ja";
			case "ko_kr" -> "ko";
			case "fr_fr" -> "fr";
			case "es_es" -> "es";
			case "pt_br" -> "pt";
			case "de_de" -> "de";
			case "ru_ru" -> "ru";
			case "it_it" -> "it";
			case "vi_vn" -> "vi";
			case "id_id" -> "id";
			case "ar_sa" -> "ar";
			case "th_th" -> "th";
			default -> LocaleUtil.languageCode(locale);
		};
	}

	public static String tencentTarget(String locale) {
		return switch (LocaleUtil.normalize(locale)) {
			case "zh_cn" -> "zh";
			case "zh_tw", "zh_hk" -> "zh-TW";
			case "ja_jp" -> "ja";
			case "ko_kr" -> "ko";
			default -> LocaleUtil.languageCode(locale);
		};
	}

	public static String aliyunTarget(String locale) {
		return switch (LocaleUtil.normalize(locale)) {
			case "zh_cn" -> "zh";
			case "zh_tw", "zh_hk" -> "zh-tw";
			case "ja_jp" -> "ja";
			case "ko_kr" -> "ko";
			case "pt_br" -> "pt";
			case "fr_fr" -> "fr";
			case "es_es" -> "es";
			case "de_de" -> "de";
			case "ru_ru" -> "ru";
			default -> LocaleUtil.languageCode(locale);
		};
	}

	public static String volcengineTarget(String locale) {
		return switch (LocaleUtil.normalize(locale)) {
			case "zh_cn" -> "zh";
			case "zh_tw", "zh_hk" -> "zh-Hant";
			case "en_us" -> "en";
			default -> LocaleUtil.languageCode(locale);
		};
	}

	public static String awsTarget(String locale) {
		return switch (LocaleUtil.normalize(locale)) {
			case "zh_cn" -> "zh";
			case "zh_tw", "zh_hk" -> "zh-TW";
			case "pt_br" -> "pt";
			default -> LocaleUtil.languageCode(locale);
		};
	}
}
