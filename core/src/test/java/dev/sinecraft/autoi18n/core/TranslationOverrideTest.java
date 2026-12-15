package dev.sinecraft.autoi18n.core;

import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;

import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.nio.file.attribute.FileTime;
import java.util.Map;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNotEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;

class TranslationOverrideTest {
	@Test
	void overrideStoreSavesSortedValuesAndRemovesEmptyFile(@TempDir Path gameDirectory) throws IOException {
		AutoI18nPaths paths = new AutoI18nPaths(gameDirectory);
		OverrideStore store = new OverrideStore(paths);
		assertTrue(store.load("zh_cn", "demo").isEmpty());

		store.save("zh_cn", "demo", Map.of("demo.b", "乙", "demo.a", "甲", "demo.blank", " "));
		Path file = paths.overrideFile("zh_cn", "demo");
		assertTrue(Files.isRegularFile(file));
		String json = Files.readString(file);
		assertTrue(json.indexOf("demo.a") < json.indexOf("demo.b"));
		assertFalse(json.contains("demo.blank"));
		Map<String, String> loaded = store.load("zh_cn", "demo");
		assertEquals(Map.of("demo.a", "甲", "demo.b", "乙"), loaded);

		store.save("zh_cn", "demo", Map.of());
		assertFalse(Files.exists(file));
		assertTrue(store.load("zh_cn", "demo").isEmpty());
	}

	@Test
	void translationWatchFingerprintTracksEditsToCacheAndOverrides(@TempDir Path gameDirectory) throws IOException {
		AutoI18nPaths paths = new AutoI18nPaths(gameDirectory);
		String initial = TranslationWatch.fingerprint(paths);

		OverrideStore store = new OverrideStore(paths);
		store.save("zh_cn", "demo", Map.of("demo.a", "甲"));
		String afterOverride = TranslationWatch.fingerprint(paths);
		assertNotEquals(initial, afterOverride);

		Path overrideFile = paths.overrideFile("zh_cn", "demo");
		store.save("zh_cn", "demo", Map.of("demo.a", "乙"));
		Files.setLastModifiedTime(overrideFile, FileTime.fromMillis(Files.getLastModifiedTime(overrideFile).toMillis() + 5000L));
		String afterEdit = TranslationWatch.fingerprint(paths);
		assertNotEquals(afterOverride, afterEdit);

		CacheFile cache = new CacheFile("demo", "openai", "zh_cn");
		CacheEntry entry = new CacheEntry();
		entry.key = "demo.a";
		entry.source = "Hello";
		entry.sourceHash = Hashing.sha256("Hello");
		entry.translation = "你好";
		entry.origin = "machine";
		cache.entries.put("demo.a", entry);
		CacheStore cacheStore = new CacheStore(paths);
		cacheStore.save(cache);
		String afterCache = TranslationWatch.fingerprint(paths);
		assertNotEquals(afterEdit, afterCache);
		assertTrue(TranslationWatch.fingerprint(null).isEmpty());
	}
}
