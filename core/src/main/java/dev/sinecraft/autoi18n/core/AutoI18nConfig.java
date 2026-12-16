package dev.sinecraft.autoi18n.core;

import java.util.ArrayList;
import java.util.List;

public final class AutoI18nConfig {
	public enum TargetLocaleMode {
		FOLLOW_GAME,
		FIXED
	}

	public int schemaVersion = 1;
	public TargetLocaleMode targetLocaleMode = TargetLocaleMode.FOLLOW_GAME;
	public String fixedTargetLocale = "zh_cn";
	public boolean autoTranslateOnStartup = false;
	public boolean autoTranslateAfterReload = false;
	public boolean overwriteExistingMachineTranslations = false;
	public boolean translateChatMessages = true;
	public int batchSize = 30;
	public int timeoutSeconds = 45;
	public int maxRetries = 2;
	public long retryBackoffMs = 1000L;
	public long requestDelayMs = 250L;
	public String activeProvider = "openai";
	public List<ProviderProfile> providers = new ArrayList<>();
	public String exportDirectory = AutoI18nConstants.ROOT_DIRECTORY + "/exports";
	public boolean exportMissingOnly = false;
	public boolean useOverridesOnExport = true;
	public double lowCoverageThreshold = 0.25;
	public ProtectionRules protection = new ProtectionRules();

	public static AutoI18nConfig defaults() {
		AutoI18nConfig config = new AutoI18nConfig();
		ProviderProfile profile = new ProviderProfile("openai", "openai_compatible");
		profile.settings.put("baseUrl", "");
		profile.settings.put("model", "");
		profile.settings.put("apiKey", "");
		profile.settings.put("temperature", "0.2");
		config.providers.add(profile);
		config.normalize();
		return config;
	}

	public AutoI18nConfig normalize() {
		if (targetLocaleMode == null) {
			targetLocaleMode = TargetLocaleMode.FOLLOW_GAME;
		}
		fixedTargetLocale = fixedTargetLocale == null ? "zh_cn" : LocaleUtil.normalize(fixedTargetLocale);
		if (fixedTargetLocale.isEmpty()) {
			fixedTargetLocale = "zh_cn";
		}
		batchSize = clamp(batchSize, 1, 100);
		timeoutSeconds = clamp(timeoutSeconds, 5, 300);
		maxRetries = clamp(maxRetries, 0, 10);
		retryBackoffMs = clamp(retryBackoffMs, 0L, 60_000L);
		requestDelayMs = clamp(requestDelayMs, 0L, 60_000L);
		if (exportDirectory == null || exportDirectory.isBlank()) {
			exportDirectory = AutoI18nConstants.ROOT_DIRECTORY + "/exports";
		}
		if (providers == null) {
			providers = new ArrayList<>();
		}
		if (protection == null) {
			protection = new ProtectionRules();
		}
		if (!Double.isFinite(lowCoverageThreshold)) {
			lowCoverageThreshold = 0.25;
		}
		lowCoverageThreshold = Math.max(0.0, Math.min(1.0, lowCoverageThreshold));
		for (ProviderProfile profile : providers) {
			if (profile == null) {
				continue;
			}
			if (profile.name == null || profile.name.isBlank()) {
				profile.name = "provider";
			}
			if (profile.type == null || profile.type.isBlank()) {
				profile.type = "openai_compatible";
			}
			if (profile.settings == null) {
				profile.settings = new java.util.LinkedHashMap<>();
			}
		}
		providers.removeIf(java.util.Objects::isNull);
		if (findProfile(activeProvider) == null && !providers.isEmpty()) {
			activeProvider = providers.get(0).name;
		}
		return this;
	}

	public ProviderProfile findProfile(String name) {
		if (name == null || providers == null) {
			return null;
		}
		for (ProviderProfile profile : providers) {
			if (profile != null && name.equals(profile.name)) {
				return profile;
			}
		}
		return null;
	}

	public ProviderProfile activeProfile() {
		ProviderProfile profile = findProfile(activeProvider);
		if (profile != null) {
			return profile;
		}
		return providers == null || providers.isEmpty() ? null : providers.get(0);
	}

	public String effectiveTargetLocale(String gameLocale) {
		return LocaleUtil.effectiveTarget(this, gameLocale);
	}

	public AutoI18nConfig copy() {
		AutoI18nConfig copy = JsonSupport.COMPACT_GSON.fromJson(JsonSupport.COMPACT_GSON.toJson(this), AutoI18nConfig.class);
		return copy == null ? defaults() : copy.normalize();
	}

	private static int clamp(int value, int min, int max) {
		return Math.max(min, Math.min(max, value));
	}

	private static long clamp(long value, long min, long max) {
		return Math.max(min, Math.min(max, value));
	}
}
