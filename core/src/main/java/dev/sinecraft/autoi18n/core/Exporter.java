package dev.sinecraft.autoi18n.core;

import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.time.Clock;
import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import java.util.TreeMap;

public final class Exporter {
	private final AutoI18nPaths paths;
	private final CacheStore cacheStore;
	private final OverrideStore overrideStore;
	private final FailureStore failureStore;
	private final Clock clock;

	public Exporter(AutoI18nPaths paths, CacheStore cacheStore, OverrideStore overrideStore, FailureStore failureStore) {
		this(paths, cacheStore, overrideStore, failureStore, Clock.systemUTC());
	}

	public Exporter(AutoI18nPaths paths, CacheStore cacheStore, OverrideStore overrideStore, FailureStore failureStore,
			Clock clock) {
		this.paths = paths;
		this.cacheStore = cacheStore;
		this.overrideStore = overrideStore;
		this.failureStore = failureStore;
		this.clock = clock == null ? Clock.systemUTC() : clock;
	}

	public ExportReport exportAll(LanguageInventory inventory, AutoI18nConfig inputConfig, String targetLocale,
			String providerName) throws IOException {
		AutoI18nConfig config = inputConfig.copy();
		String locale = LocaleUtil.normalize(targetLocale);
		Path exportDirectory = paths.exportDirectory(config.exportDirectory);
		Files.createDirectories(exportDirectory);

		ExportReport report = new ExportReport();
		report.generatedAt = clock.instant().toString();
		report.targetLocale = locale;
		report.provider = providerName;
		report.exportMissingOnly = config.exportMissingOnly;
		report.useOverridesOnExport = config.useOverridesOnExport;
		report.exportDirectory = config.exportDirectory;

		int totalEnUs = 0;
		int totalBeforeTranslated = 0;
		int totalAfterTranslated = 0;
		int totalAdded = 0;
		int totalFailed = 0;
		int totalOverrides = 0;

		for (NamespaceInventory namespace : inventory.namespaces().values()) {
			if (!namespace.hasEnUs()) {
				continue;
			}
			CacheFile cache = cacheStore.load(providerName, locale, namespace.namespace());
			Map<String, String> overrides = config.useOverridesOnExport
				? overrideStore.load(locale, namespace.namespace())
				: Map.of();
			Map<String, FailureRecord> storedFailures = failureStore.load(providerName, locale, namespace.namespace());
			EffectiveTranslations effective = EffectiveTranslations.resolve(namespace.namespace(), locale,
				namespace.enUs(), namespace.language(locale), cache, overrides, config.protection,
				config.overwriteExistingMachineTranslations);

			Map<String, String> full = effective.exportEntries(false, config.useOverridesOnExport);
			Map<String, String> exported = effective.exportEntries(config.exportMissingOnly, config.useOverridesOnExport);

			ExportReport.NamespaceReport namespaceReport = new ExportReport.NamespaceReport();
			namespaceReport.namespace = namespace.namespace();
			namespaceReport.locale = locale;
			for (Map.Entry<String, String> mod : namespace.modNames().entrySet()) {
				namespaceReport.mods.add(new ExportReport.ModRef(mod.getKey(), mod.getValue()));
			}

			CoverageStats before = namespace.stats(locale);
			int afterTranslated = 0;
			int added = 0;
			int overrideApplied = 0;
			for (Map.Entry<String, String> sourceEntry : namespace.enUs().entrySet()) {
				String key = sourceEntry.getKey();
				String beforeText = namespace.language(locale).get(key);
				String afterText = full.get(key);
				boolean beforePresent = NamespaceInventory.isPresent(beforeText);
				boolean afterPresent = NamespaceInventory.isPresent(afterText);
				if (afterPresent) {
					afterTranslated++;
				}
				boolean isOverride = config.useOverridesOnExport && effective.overridesValid().containsKey(key)
					&& afterPresent && afterText.equals(effective.overridesValid().get(key));
				if (isOverride && (!beforePresent || !afterText.equals(beforeText))) {
					overrideApplied++;
				} else if (afterPresent) {
					if (!beforePresent) {
						added++;
					} else if (effective.overwriteKeys().contains(key) && !afterText.equals(beforeText)) {
						added++;
					}
				}
				if (!afterPresent) {
					FailureRecord stored = storedFailures.get(key);
					String sourceHash = Hashing.sha256(sourceEntry.getValue());
					String reason = stored != null && sourceHash.equals(stored.sourceHash) && stored.reason != null && !stored.reason.isBlank()
						? stored.reason
						: "not translated yet";
					report.failures.add(new ExportReport.FailureReport(namespace.namespace(), key,
						namespace.ownerOf(key), reason));
				}
			}
			namespaceReport.enUsKeys = before.enUsKeys();
			namespaceReport.originalTranslated = before.translatedKeys();
			namespaceReport.addedTranslations = added;
			namespaceReport.overridesApplied = overrideApplied;
			namespaceReport.failedKeys = before.enUsKeys() - afterTranslated;
			namespaceReport.coverageBefore = before.coverage();
			namespaceReport.coverageAfter = before.enUsKeys() == 0 ? 1.0 : (double) afterTranslated / before.enUsKeys();
			namespaceReport.exportedKeys = exported.size();
			for (Map.Entry<String, String> error : effective.invalidOverrides().entrySet()) {
				namespaceReport.overrideErrors.add(error.getKey() + ": " + error.getValue());
			}

			Path exportFile = paths.exportFile(config.exportDirectory, namespace.namespace(), locale);
			if (exported.isEmpty() && config.exportMissingOnly) {
				Files.deleteIfExists(exportFile);
				namespaceReport.outputFile = "";
			} else {
				JsonSupport.writePretty(exportFile, new TreeMap<>(exported));
				namespaceReport.outputFile = exportDirectory.relativize(exportFile).toString().replace('\\', '/');
			}
			report.namespaces.add(namespaceReport);

			totalEnUs += before.enUsKeys();
			totalBeforeTranslated += before.translatedKeys();
			totalAfterTranslated += afterTranslated;
			totalAdded += added;
			totalFailed += namespaceReport.failedKeys;
			totalOverrides += overrideApplied;

			if (before.enUsKeys() > 0 && namespaceReport.coverageAfter < config.lowCoverageThreshold) {
				ExportReport.LowCoverageReport low = new ExportReport.LowCoverageReport();
				low.namespace = namespace.namespace();
				low.mods.addAll(namespaceReport.mods);
				low.enUsKeys = before.enUsKeys();
				low.translatedKeys = afterTranslated;
				low.coverage = namespaceReport.coverageAfter;
				report.lowCoverageNamespaces.add(low);
			}
		}

		for (ModSummary mod : inventory.modsWithoutEnUsLang()) {
			report.modsWithoutEnUsLang.add(new ExportReport.ModRef(mod.modId(), mod.modName()));
		}

		report.totalNamespaces = report.namespaces.size();
		report.totalEnUsKeys = totalEnUs;
		report.totalOriginalTranslated = totalBeforeTranslated;
		report.totalAddedTranslations = totalAdded;
		report.totalFailedKeys = totalFailed;
		report.totalOverridesApplied = totalOverrides;
		report.overallCoverageBefore = totalEnUs == 0 ? 0.0 : (double) totalBeforeTranslated / totalEnUs;
		report.overallCoverageAfter = totalEnUs == 0 ? 0.0 : (double) totalAfterTranslated / totalEnUs;
		report.warnings.add("Machine translations are drafts. Review them by a human before opening an upstream pull request.");
		report.warnings.add("AutoI18n can only translate existing lang keys. Strings hardcoded in Java code cannot be translated; mods without an en_us lang file or with very low coverage still need source-level key extraction.");
		report.warnings.add("Keys that failed translation are omitted from exported files. The game falls back to en_us for those keys at runtime.");
		report.warnings.addAll(inventory.warnings());
		report.notes.add("Full exports contain every official target-language key plus AutoI18n additions. 'Export missing keys only' writes only the newly supplied/overridden keys.");
		report.notes.add("Manual overrides are read from config/autoi18n/overrides/<locale>/<namespace>.json when 'Use overrides on export' is enabled.");
		report.notes.add("Cached translations can be hand-edited under config/autoi18n/cache/<provider>/<locale>/<namespace>.json; edited entries are preserved as manual translations.");

		JsonSupport.writePretty(paths.exportReportFile(config.exportDirectory), report);
		return report;
	}
}
