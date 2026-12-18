package dev.sinecraft.autoi18n.core;

import java.util.ArrayList;
import java.util.Collections;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

public final class LanguageInventory {
	private final Map<String, NamespaceInventory> namespaces;
	private final List<ModSummary> mods;
	private final List<String> warnings;
	private final long scannedAt;

	public LanguageInventory(Map<String, NamespaceInventory> namespaces, List<ModSummary> mods, List<String> warnings) {
		this.namespaces = Collections.unmodifiableMap(new LinkedHashMap<>(new java.util.TreeMap<>(namespaces)));
		this.mods = List.copyOf(mods);
		this.warnings = List.copyOf(warnings);
		this.scannedAt = System.currentTimeMillis();
	}

	public static LanguageInventory empty() {
		return new LanguageInventory(Map.of(), List.of(), List.of());
	}

	public Map<String, NamespaceInventory> namespaces() {
		return namespaces;
	}

	public NamespaceInventory namespace(String namespace) {
		return namespaces.get(namespace);
	}

	public List<ModSummary> mods() {
		return mods;
	}

	public List<String> warnings() {
		return warnings;
	}

	public long scannedAt() {
		return scannedAt;
	}

	public List<ModSummary> modsWithoutEnUsLang() {
		List<ModSummary> result = new ArrayList<>();
		for (ModSummary mod : mods) {
			if (!mod.hasEnUsLang() && !AutoI18nConstants.MOD_ID.equals(mod.modId())) {
				result.add(mod);
			}
		}
		return result;
	}

	/**
	 * Mods that ship language files (in some locale other than en_us), do not have en_us and do not
	 * already provide the target locale, so AutoI18n cannot translate them without a source.
	 */
	public List<ModSummary> modsWithLangFilesButNoEnUs(String targetLocale) {
		List<ModSummary> result = new ArrayList<>();
		String target = LocaleUtil.normalize(targetLocale);
		for (ModSummary mod : mods) {
			if (mod.hasEnUsLang() || mod.modId().equals(AutoI18nConstants.MOD_ID)) {
				continue;
			}
			if (mod.locales().contains(target)) {
				continue;
			}
			if (mod.hasAnyLang()) {
				result.add(mod);
			}
		}
		return result;
	}

	public List<ModSummary> modsWithoutAnyLang() {
		List<ModSummary> result = new ArrayList<>();
		for (ModSummary mod : mods) {
			if (!mod.hasAnyLang() && !AutoI18nConstants.MOD_ID.equals(mod.modId())) {
				result.add(mod);
			}
		}
		return result;
	}

	public List<NamespaceInventory> namespacesForMod(String modId) {
		List<NamespaceInventory> result = new ArrayList<>();
		for (NamespaceInventory namespace : namespaces.values()) {
			if (namespace.modIds().contains(modId)) {
				result.add(namespace);
			}
		}
		return result;
	}

	public List<NamespaceInventory> lowCoverageNamespaces(String targetLocale, double threshold) {
		List<NamespaceInventory> result = new ArrayList<>();
		for (NamespaceInventory namespace : namespaces.values()) {
			if (!namespace.hasEnUs()) {
				continue;
			}
			CoverageStats stats = namespace.stats(targetLocale);
			if (stats.coverage() < threshold) {
				result.add(namespace);
			}
		}
		return result;
	}

	public CoverageStats overallStats(String targetLocale) {
		int total = 0;
		int translated = 0;
		int extra = 0;
		for (NamespaceInventory namespace : namespaces.values()) {
			CoverageStats stats = namespace.stats(targetLocale);
			total += stats.enUsKeys();
			translated += stats.translatedKeys();
			extra += stats.extraTargetKeys();
		}
		double coverage = total == 0 ? 0.0 : (double) translated / total;
		return new CoverageStats(total, translated, total - translated, extra, coverage);
	}

	public int missingKeyCount(String targetLocale) {
		int count = 0;
		for (NamespaceInventory namespace : namespaces.values()) {
			count += namespace.stats(targetLocale).missingKeys();
		}
		return count;
	}
}
