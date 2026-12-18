package dev.sinecraft.autoi18n.core.provider;

import dev.sinecraft.autoi18n.core.ProviderProfile;

/**
 * Per-provider rate limit defaults. Each configured provider profile can override both values via
 * its own {@code concurrency} and {@code requestDelayMs} settings.
 */
public final class ProviderRateLimits {
	private ProviderRateLimits() {
	}

	public static int concurrency(ProviderProfile profile) {
		if (profile == null) {
			return 1;
		}
		Integer configured = parsePositiveInt(profile.setting("concurrency"));
		if (configured != null) {
			return Math.max(1, Math.min(50, configured));
		}
		return defaultConcurrency(profile.type);
	}

	public static long requestDelayMs(ProviderProfile profile, long fallback) {
		if (profile == null) {
			return Math.max(0L, fallback);
		}
		Long configured = parseNonNegativeLong(profile.setting("requestDelayMs"));
		if (configured != null) {
			return Math.max(0L, Math.min(60_000L, configured));
		}
		long typeDefault = defaultRequestDelayMs(profile.type);
		if (typeDefault >= 0L) {
			return typeDefault;
		}
		return Math.max(0L, Math.min(60_000L, fallback));
	}

	public static int defaultConcurrency(String type) {
		if (type == null) {
			return 1;
		}
		return switch (type) {
			case "free_auto", "bing_free" -> 2;
			case "google_free", "mymemory", "ollama", "custom_http" -> 1;
			case "openai_compatible", "anthropic", "gemini", "deepl", "google_v2", "azure_translator", "libretranslate" -> 4;
			case "baidu", "youdao", "tencent_tmt", "volcengine_mt", "aliyun_mt", "aws_translate" -> 8;
			default -> 1;
		};
	}

	public static long defaultRequestDelayMs(String type) {
		if (type == null) {
			return 250L;
		}
		return switch (type) {
			case "free_auto", "bing_free" -> 300L;
			case "google_free", "mymemory" -> 500L;
			case "aliyun_mt", "aws_translate", "google_v2", "azure_translator" -> 100L;
			case "baidu", "youdao", "tencent_tmt", "volcengine_mt" -> 200L;
			case "openai_compatible", "anthropic", "gemini", "deepl" -> 200L;
			case "libretranslate", "ollama" -> 0L;
			default -> -1L;
		};
	}

	private static Integer parsePositiveInt(String value) {
		if (value == null || value.isBlank()) {
			return null;
		}
		try {
			return Integer.parseInt(value.trim());
		} catch (NumberFormatException e) {
			return null;
		}
	}

	private static Long parseNonNegativeLong(String value) {
		if (value == null || value.isBlank()) {
			return null;
		}
		try {
			return Long.parseLong(value.trim());
		} catch (NumberFormatException e) {
			return null;
		}
	}
}
