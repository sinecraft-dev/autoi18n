package dev.sinecraft.autoi18n.core;

import java.util.ArrayList;
import java.util.Collections;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.TreeMap;
import java.util.TreeSet;

/**
 * Resolves which keys need machine translation and which values can already be supplied from
 * overrides, manual cache edits or a still-fresh cache entry. Pure logic shared by the engine,
 * runtime resource pack builder and exporter.
 */
public final class EffectiveTranslations {
	private final String namespace;
	private final String locale;
	private final Map<String, String> source;
	private final Map<String, String> existingTarget;
	private final Map<String, String> overridesValid;
	private final Map<String, String> invalidOverrides;
	private final Map<String, String> manualCache;
	private final Map<String, String> freshMachineCache;
	private final Map<String, String> invalidCache;
	private final Set<String> missingKeys;
	private final Set<String> machineExistingKeys;
	private final Set<String> overwriteKeys;
	private final Set<String> candidateKeys;
	private final Map<String, String> resolved;
	private final List<String> keysNeedingApi;
	private final Set<String> invalidManualKeys;

	private EffectiveTranslations(Builder builder) {
		this.namespace = builder.namespace;
		this.locale = builder.locale;
		this.source = Collections.unmodifiableMap(new TreeMap<>(builder.source));
		this.existingTarget = Collections.unmodifiableMap(new TreeMap<>(builder.existingTarget));
		this.overridesValid = Collections.unmodifiableMap(new TreeMap<>(builder.overridesValid));
		this.invalidOverrides = Collections.unmodifiableMap(new TreeMap<>(builder.invalidOverrides));
		this.manualCache = Collections.unmodifiableMap(new TreeMap<>(builder.manualCache));
		this.freshMachineCache = Collections.unmodifiableMap(new TreeMap<>(builder.freshMachineCache));
		this.invalidCache = Collections.unmodifiableMap(new TreeMap<>(builder.invalidCache));
		this.missingKeys = Collections.unmodifiableNavigableSet(new TreeSet<>(builder.missingKeys));
		this.machineExistingKeys = Collections.unmodifiableNavigableSet(new TreeSet<>(builder.machineExistingKeys));
		this.overwriteKeys = Collections.unmodifiableNavigableSet(new TreeSet<>(builder.overwriteKeys));
		this.candidateKeys = Collections.unmodifiableNavigableSet(new TreeSet<>(builder.candidateKeys));
		this.resolved = Collections.unmodifiableMap(new TreeMap<>(builder.resolved));
		this.keysNeedingApi = List.copyOf(builder.keysNeedingApi);
		TreeSet<String> invalidManual = new TreeSet<>(builder.invalidOverrides.keySet());
		invalidManual.addAll(builder.invalidManualCacheKeys);
		this.invalidManualKeys = Collections.unmodifiableSet(invalidManual);
	}

	public static EffectiveTranslations resolve(String namespace, String locale,
			Map<String, String> source, Map<String, String> existingTarget,
			CacheFile cache, Map<String, String> overrides, ProtectionRules rules,
			boolean overwriteExistingMachineTranslations) {
		Builder builder = new Builder();
		builder.namespace = namespace;
		builder.locale = LocaleUtil.normalize(locale);
		builder.source.putAll(source == null ? Map.of() : source);
		builder.existingTarget.putAll(existingTarget == null ? Map.of() : existingTarget);
		ProtectionRules activeRules = rules == null ? new ProtectionRules() : rules;
		Map<String, CacheEntry> cacheEntries = cache == null ? Map.of() : cache.entries;

		for (Map.Entry<String, String> override : (overrides == null ? Map.<String, String>of() : overrides).entrySet()) {
			String key = override.getKey();
			if (!builder.source.containsKey(key)) {
				continue;
			}
			String value = override.getValue();
			if (value == null || value.isBlank()) {
				builder.invalidOverrides.put(key, "override is empty");
				continue;
			}
			ValidationResult validation = PlaceholderValidator.validate(builder.source.get(key), value, activeRules);
			if (validation.valid()) {
				builder.overridesValid.put(key, value);
			} else {
				builder.invalidOverrides.put(key, "override failed validation: " + validation.summary());
			}
		}

		for (Map.Entry<String, String> sourceEntry : builder.source.entrySet()) {
			String key = sourceEntry.getKey();
			String sourceText = sourceEntry.getValue();
			String existingText = builder.existingTarget.get(key);
			boolean existingPresent = NamespaceInventory.isPresent(existingText);
			String sourceHash = Hashing.sha256(sourceText);
			if (!existingPresent) {
				builder.missingKeys.add(key);
			}

			CacheEntry entry = cacheEntries.get(key);
			if (entry == null) {
				continue;
			}
			String translation = entry.translation == null ? "" : entry.translation;
			boolean manual = entry.isManual();
			boolean replacedMatch = existingPresent && entry.replacedTargetHash != null
				&& entry.replacedTargetHash.equals(Hashing.sha256(existingText));
			boolean equalsExisting = existingPresent && translation.equals(existingText);
			if (replacedMatch || (!manual && equalsExisting)) {
				builder.machineExistingKeys.add(key);
			}
			if (translation.isBlank()) {
				if (manual) {
					builder.invalidCache.put(key, "cached manual translation is empty");
					builder.invalidManualCacheKeys.add(key);
				}
				continue;
			}
			ValidationResult validation = PlaceholderValidator.validate(sourceText, translation, activeRules);
			if (!validation.valid()) {
				builder.invalidCache.put(key, "cached " + (manual ? "manual" : "machine") + " translation failed validation: " + validation.summary());
				if (manual) {
					builder.invalidManualCacheKeys.add(key);
				}
				continue;
			}
			if (manual) {
				builder.manualCache.put(key, translation);
			} else if (sourceHash.equals(entry.sourceHash)) {
				builder.freshMachineCache.put(key, translation);
			}
		}

		builder.overwriteKeys.addAll(builder.machineExistingKeys);
		if (!overwriteExistingMachineTranslations) {
			builder.overwriteKeys.clear();
		}
		builder.candidateKeys.addAll(builder.missingKeys);
		builder.candidateKeys.addAll(builder.overwriteKeys);

		for (String key : builder.candidateKeys) {
			String value = builder.overridesValid.get(key);
			if (value == null) {
				value = builder.manualCache.get(key);
			}
			if (value == null) {
				value = builder.freshMachineCache.get(key);
			}
			if (value != null) {
				builder.resolved.put(key, value);
			}
		}

		for (String key : builder.candidateKeys) {
			if (builder.resolved.containsKey(key)) {
				continue;
			}
			if (builder.invalidManualCacheKeys.contains(key) || builder.invalidOverrides.containsKey(key)) {
				continue;
			}
			builder.keysNeedingApi.add(key);
		}
		return new EffectiveTranslations(builder);
	}

	public String namespace() {
		return namespace;
	}

	public String locale() {
		return locale;
	}

	public Map<String, String> source() {
		return source;
	}

	public Map<String, String> existingTarget() {
		return existingTarget;
	}

	public Map<String, String> overridesValid() {
		return overridesValid;
	}

	public Map<String, String> invalidOverrides() {
		return invalidOverrides;
	}

	public Map<String, String> manualCache() {
		return manualCache;
	}

	public Map<String, String> freshMachineCache() {
		return freshMachineCache;
	}

	public Map<String, String> invalidCache() {
		return invalidCache;
	}

	public Set<String> missingKeys() {
		return missingKeys;
	}

	public Set<String> machineExistingKeys() {
		return machineExistingKeys;
	}

	public Set<String> overwriteKeys() {
		return overwriteKeys;
	}

	public Set<String> candidateKeys() {
		return candidateKeys;
	}

	public Map<String, String> resolved() {
		return resolved;
	}

	public List<String> keysNeedingApi() {
		return keysNeedingApi;
	}

	public Set<String> invalidManualKeys() {
		return invalidManualKeys;
	}

	public int cacheHitCount() {
		int count = 0;
		for (String key : candidateKeys) {
			if (!overridesValid.containsKey(key) && (manualCache.containsKey(key) || freshMachineCache.containsKey(key))) {
				count++;
			}
		}
		return count;
	}

	public int overrideResolvedCount() {
		int count = 0;
		for (String key : candidateKeys) {
			if (overridesValid.containsKey(key)) {
				count++;
			}
		}
		return count;
	}

	/**
	 * Entries this mod may inject into its runtime pack. It never contains official values for
	 * keys that are not missing unless the user explicitly enabled overwrite mode, supplied an
	 * override, or a previous overwrite is tracked by the cache.
	 */
	public Map<String, String> runtimeEntries() {
		Map<String, String> result = new TreeMap<>();
		for (Map.Entry<String, String> entry : resolved.entrySet()) {
			result.put(entry.getKey(), entry.getValue());
		}
		result.putAll(overridesValid);
		return result;
	}

	public Map<String, String> exportEntries(boolean missingOnly, boolean useOverrides) {
		Map<String, String> result = new TreeMap<>();
		if (!missingOnly) {
			result.putAll(existingTarget);
		}
		if (useOverrides) {
			result.putAll(overridesValid);
		}
		for (Map.Entry<String, String> entry : resolved.entrySet()) {
			result.put(entry.getKey(), entry.getValue());
		}
		return result;
	}

	private static final class Builder {
		private String namespace = "";
		private String locale = "";
		private final Map<String, String> source = new TreeMap<>();
		private final Map<String, String> existingTarget = new TreeMap<>();
		private final Map<String, String> overridesValid = new TreeMap<>();
		private final Map<String, String> invalidOverrides = new TreeMap<>();
		private final Map<String, String> manualCache = new TreeMap<>();
		private final Map<String, String> freshMachineCache = new TreeMap<>();
		private final Map<String, String> invalidCache = new TreeMap<>();
		private final TreeSet<String> invalidManualCacheKeys = new TreeSet<>();
		private final TreeSet<String> missingKeys = new TreeSet<>();
		private final TreeSet<String> machineExistingKeys = new TreeSet<>();
		private final TreeSet<String> overwriteKeys = new TreeSet<>();
		private final TreeSet<String> candidateKeys = new TreeSet<>();
		private final Map<String, String> resolved = new TreeMap<>();
		private final List<String> keysNeedingApi = new ArrayList<>();
	}
}
