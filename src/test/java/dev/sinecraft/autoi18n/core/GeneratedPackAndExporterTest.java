package dev.sinecraft.autoi18n.core;

import com.google.gson.JsonObject;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;

import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.List;
import java.util.Map;
import java.util.TreeMap;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertTrue;

class GeneratedPackAndExporterTest {
	@TempDir
	Path temp;

	private void writeLang(Path modRoot, String namespace, String locale, String json) throws IOException {
		Path file = modRoot.resolve("assets").resolve(namespace).resolve("lang").resolve(locale + ".json");
		Files.createDirectories(file.getParent());
		Files.writeString(file, json);
	}

	private CacheEntry cacheEntry(String key, String source, String sourceHash, String translation, String origin) {
		CacheEntry entry = new CacheEntry();
		entry.key = key;
		entry.source = source;
		entry.sourceHash = sourceHash;
		entry.translation = translation;
		entry.origin = origin;
		entry.providerType = "openai_compatible";
		entry.model = "test-model";
		entry.updatedAt = "2026-01-01T00:00:00Z";
		return entry;
	}

	@Test
	void buildsRuntimePackExportsMergedFilesAndWritesReport() throws IOException {
		Path gameDir = temp.resolve("game");
		Path alphaRoot = temp.resolve("mods/alpha");
		writeLang(alphaRoot, "alpha", "en_us",
			"{\"a\":\"Official A\",\"b\":\"Hello %s\",\"c\":\"Count %d\",\"d\":\"Never\",\"e\":\"Covered\"}");
		writeLang(alphaRoot, "alpha", "zh_cn", "{\"a\":\"官方 A\",\"c\":\"官方 C\"}");

		LanguageInventory inventory = LanguageScanner.scan(List.of(
			new ModRoot("alpha_mod", "Alpha Mod", List.of(alphaRoot)),
			new ModRoot("idle_mod", "Idle Mod", List.of(temp.resolve("mods/idle")))
		));
		AutoI18nPaths paths = new AutoI18nPaths(gameDir);
		CacheStore cacheStore = new CacheStore(paths);
		OverrideStore overrideStore = new OverrideStore(paths);
		FailureStore failureStore = new FailureStore(paths);

		CacheFile cache = new CacheFile("alpha", "openai", "zh_cn");
		cache.put(cacheEntry("b", "Hello %s", Hashing.sha256("Hello %s"), "你好 %s", "machine"));
		cache.put(cacheEntry("c", "Count %d", Hashing.sha256("Count %d"), "官方 C", "machine"));
		cache.put(cacheEntry("d", "Never", Hashing.sha256("Old source"), "旧译文", "machine"));
		cache.put(cacheEntry("e", "Covered", Hashing.sha256("Covered"), "手动 E", "manual"));
		cacheStore.save(cache);

		Map<String, String> overrides = new TreeMap<>();
		overrides.put("a", "覆盖 A");
		overrides.put("b", "覆盖 B %s");
		overrides.put("c", "错误 C");
		JsonSupport.writePretty(paths.overrideFile("zh_cn", "alpha"), overrides);

		Map<String, FailureRecord> failures = new TreeMap<>();
		failures.put("d", new FailureRecord("d", "Provider error: HTTP 500", Hashing.sha256("Never"), "2026-01-01T00:00:00Z"));
		failureStore.save("openai", "zh_cn", "alpha", failures);

		AutoI18nConfig config = AutoI18nConfig.defaults();
		config.activeProvider = "openai";

		GeneratedPackBuilder packBuilder = new GeneratedPackBuilder(paths, cacheStore, overrideStore);
		GeneratedPackBuilder.Result pack = packBuilder.rebuild(inventory, config, "zh_cn", "openai");
		assertTrue(pack.changed());
		assertEquals(1, pack.namespaceFiles());
		assertEquals(3, pack.keyCount());
		JsonObject meta = JsonSupport.parseObject(paths.generatedDirectory().resolve("pack.mcmeta"));
		assertEquals(104, meta.getAsJsonObject("pack").get("pack_format").getAsInt());
		assertEquals(Map.of("a", "覆盖 A", "b", "覆盖 B %s", "e", "手动 E"),
			JsonSupport.readStringMap(paths.generatedLangFile("alpha", "zh_cn")));

		GeneratedPackBuilder.Result unchanged = packBuilder.rebuild(inventory, config, "zh_cn", "openai");
		assertFalse(unchanged.changed());
		assertEquals(3, unchanged.keyCount());

		Exporter exporter = new Exporter(paths, cacheStore, overrideStore, failureStore);
		ExportReport report = exporter.exportAll(inventory, config, "zh_cn", "openai");
		Path exportDir = paths.exportDirectory(config.exportDirectory);
		assertEquals(Map.of("a", "覆盖 A", "b", "覆盖 B %s", "c", "官方 C", "e", "手动 E"),
			JsonSupport.readStringMap(exportDir.resolve("alpha/zh_cn.json")));
		assertEquals(1, report.totalNamespaces);
		assertEquals(5, report.totalEnUsKeys);
		assertEquals(2, report.totalOriginalTranslated);
		assertEquals(1, report.totalAddedTranslations);
		assertEquals(1, report.totalFailedKeys);
		assertEquals(2, report.totalOverridesApplied);
		assertEquals(0.4, report.overallCoverageBefore, 0.0001);
		assertEquals(0.8, report.overallCoverageAfter, 0.0001);
		assertEquals(1, report.modsWithoutEnUsLang.size());
		assertEquals("idle_mod", report.modsWithoutEnUsLang.getFirst().id);
		assertEquals(1, report.failures.size());
		assertEquals("d", report.failures.getFirst().key);
		assertTrue(report.failures.getFirst().reason.contains("HTTP 500"));
		ExportReport.NamespaceReport alpha = report.namespaces.getFirst();
		assertEquals("alpha", alpha.namespace);
		assertEquals(4, alpha.exportedKeys);
		assertEquals("alpha/zh_cn.json", alpha.outputFile);
		assertEquals(1, alpha.overrideErrors.size());
		assertTrue(alpha.overrideErrors.getFirst().contains("c:"));
		assertTrue(report.warnings.stream().anyMatch(warning -> warning.contains("hardcoded")));
		JsonObject rawReport = JsonSupport.parseObject(exportDir.resolve("report.json"));
		assertEquals("zh_cn", rawReport.get("targetLocale").getAsString());

		// Missing-only export keeps overrides but drops official existing values that were not overridden.
		config.exportMissingOnly = true;
		ExportReport missingOnly = exporter.exportAll(inventory, config, "zh_cn", "openai");
		assertEquals(Map.of("a", "覆盖 A", "b", "覆盖 B %s", "e", "手动 E"),
			JsonSupport.readStringMap(exportDir.resolve("alpha/zh_cn.json")));
		assertEquals(3, missingOnly.namespaces.getFirst().exportedKeys);
		assertEquals(1, missingOnly.totalFailedKeys);
	}

	@Test
	void useOverridesOnExportFalseIgnoresOverrideFiles() throws IOException {
		Path gameDir = temp.resolve("game2");
		Path modRoot = temp.resolve("mods/only");
		writeLang(modRoot, "only", "en_us", "{\"a\":\"A\",\"b\":\"B\"}");
		writeLang(modRoot, "only", "zh_cn", "{\"a\":\"官方甲\"}");
		LanguageInventory inventory = LanguageScanner.scan(List.of(new ModRoot("only", "Only", List.of(modRoot))));
		AutoI18nPaths paths = new AutoI18nPaths(gameDir);
		CacheStore cacheStore = new CacheStore(paths);
		OverrideStore overrideStore = new OverrideStore(paths);
		FailureStore failureStore = new FailureStore(paths);
		CacheFile cache = new CacheFile("only", "openai", "zh_cn");
		cache.put(cacheEntry("b", "B", Hashing.sha256("B"), "乙", "machine"));
		cacheStore.save(cache);
		JsonSupport.writePretty(paths.overrideFile("zh_cn", "only"), Map.of("a", "覆盖甲", "b", "覆盖乙"));
		AutoI18nConfig config = AutoI18nConfig.defaults();
		config.useOverridesOnExport = false;

		ExportReport report = new Exporter(paths, cacheStore, overrideStore, failureStore)
			.exportAll(inventory, config, "zh_cn", "openai");
		assertEquals(Map.of("a", "官方甲", "b", "乙"),
			JsonSupport.readStringMap(paths.exportFile(config.exportDirectory, "only", "zh_cn")));
		assertEquals(0, report.totalOverridesApplied);
		assertEquals(1, report.totalAddedTranslations);
		assertEquals(0, report.totalFailedKeys);
	}
}
