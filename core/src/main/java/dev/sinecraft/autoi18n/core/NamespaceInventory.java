package dev.sinecraft.autoi18n.core;

import java.util.ArrayList;
import java.util.Collections;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.NavigableMap;
import java.util.Set;
import java.util.TreeMap;
import java.util.TreeSet;

public final class NamespaceInventory {
	private final String namespace;
	private final Map<String, String> modNames;
	private final Map<String, NavigableMap<String, String>> languages;
	private final Map<String, String> keyOwners;

	NamespaceInventory(String namespace, Map<String, String> modNames,
			Map<String, ? extends Map<String, String>> languages, Map<String, String> keyOwners) {
		this.namespace = namespace;
		Map<String, String> mods = new LinkedHashMap<>(new TreeMap<>(modNames));
		this.modNames = Collections.unmodifiableMap(mods);
		Map<String, NavigableMap<String, String>> langs = new LinkedHashMap<>();
		for (Map.Entry<String, ? extends Map<String, String>> entry : languages.entrySet()) {
			NavigableMap<String, String> sorted = new TreeMap<>(entry.getValue());
			langs.put(LocaleUtil.normalize(entry.getKey()), Collections.unmodifiableNavigableMap(sorted));
		}
		this.languages = Collections.unmodifiableMap(langs);
		this.keyOwners = Collections.unmodifiableMap(new TreeMap<>(keyOwners));
	}

	public String namespace() {
		return namespace;
	}

	public Map<String, String> modNames() {
		return modNames;
	}

	public Set<String> modIds() {
		return modNames.keySet();
	}

	public String ownerOf(String key) {
		return keyOwners.get(key);
	}

	public String ownerNameOf(String key) {
		String owner = keyOwners.get(key);
		return owner == null ? "" : modNames.getOrDefault(owner, owner);
	}

	public Set<String> locales() {
		return languages.keySet();
	}

	public Map<String, String> language(String locale) {
		NavigableMap<String, String> map = languages.get(LocaleUtil.normalize(locale));
		return map == null ? Collections.emptyMap() : Collections.unmodifiableMap(map);
	}

	public Map<String, String> enUs() {
		return language(AutoI18nConstants.SOURCE_LOCALE);
	}

	public boolean hasEnUs() {
		return !language(AutoI18nConstants.SOURCE_LOCALE).isEmpty();
	}

	public CoverageStats stats(String targetLocale) {
		Map<String, String> source = enUs();
		Map<String, String> target = language(targetLocale);
		int translated = 0;
		int extra = 0;
		for (Map.Entry<String, String> entry : source.entrySet()) {
			if (isPresent(target.get(entry.getKey()))) {
				translated++;
			}
		}
		for (String key : target.keySet()) {
			if (!source.containsKey(key)) {
				extra++;
			}
		}
		int total = source.size();
		int missing = total - translated;
		double coverage = total == 0 ? (target.isEmpty() ? 1.0 : 0.0) : (double) translated / total;
		return new CoverageStats(total, translated, missing, extra, coverage);
	}

	public List<String> missingKeys(String targetLocale) {
		Map<String, String> source = enUs();
		Map<String, String> target = language(targetLocale);
		List<String> keys = new ArrayList<>();
		for (String key : source.keySet()) {
			if (!isPresent(target.get(key))) {
				keys.add(key);
			}
		}
		return keys;
	}

	public Set<String> existingTargetKeys(String targetLocale) {
		Set<String> result = new TreeSet<>();
		Map<String, String> target = language(targetLocale);
		for (String key : enUs().keySet()) {
			if (isPresent(target.get(key))) {
				result.add(key);
			}
		}
		return result;
	}

	public static boolean isPresent(String text) {
		return text != null && !text.isEmpty();
	}
}
