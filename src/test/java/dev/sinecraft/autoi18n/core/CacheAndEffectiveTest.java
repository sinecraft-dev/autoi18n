package dev.sinecraft.autoi18n.core;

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
import static org.junit.jupiter.api.Assertions.assertTrue;

class CacheAndEffectiveTest {
	@TempDir
	Path temp;

	private AutoI18nPaths paths() {
		return new AutoI18nPaths(temp.resolve("game"));
	}

	private CacheEntry entry(String key, String source, String translation, String origin) {
		CacheEntry entry = new CacheEntry();
		entry.key = key;
		entry.source = source;
		entry.sourceHash = Hashing.sha256(source);
		entry.translation = translation;
		entry.origin = origin;
		entry.providerType = "openai_compatible";
		entry.model = "test-model";
		entry.updatedAt = "2026-01-01T00:00:00Z";
		return entry;
	}

	@Test
	void cacheHitIsUsedOnlyWhileSourceHashMatches() {
		CacheFile cache = new CacheFile("alpha", "openai", "zh_cn");
		cache.put(entry("a", "Hello", "你好", "machine"));
		Map<String, String> source = Map.of("a", "Hello", "b", "World");
		EffectiveTranslations hit = EffectiveTranslations.resolve("alpha", "zh_cn", source, Map.of(),
			cache, Map.of(), new ProtectionRules(), false);
		assertEquals(Map.of("a", "你好"), hit.freshMachineCache());
		assertEquals(List.of("a", "b"), hit.candidateKeys().stream().sorted().toList());
		assertEquals(Map.of("a", "你好"), hit.resolved());
		assertEquals(List.of("b"), hit.keysNeedingApi());
		assertEquals(1, hit.cacheHitCount());

		EffectiveTranslations changed = EffectiveTranslations.resolve("alpha", "zh_cn", Map.of("a", "Hello again", "b", "World"),
			Map.of(), cache, Map.of(), new ProtectionRules(), false);
		assertTrue(changed.freshMachineCache().isEmpty());
		assertEquals(List.of("a", "b"), changed.keysNeedingApi());
	}

	@Test
	void cacheRoundTripAndManualCacheEditIsPreserved() throws IOException {
		AutoI18nPaths paths = paths();
		CacheStore store = new CacheStore(paths);
		CacheFile cache = new CacheFile("alpha", "openai", "zh_cn");
		cache.put(entry("a", "Hello", "你好", "machine"));
		cache.put(entry("b", "World", "世界", "machine"));
		store.save(cache);

		CacheFile loaded = store.load("openai", "zh_cn", "alpha");
		assertEquals("你好", loaded.entries.get("a").translation);
		assertFalse(loaded.entries.get("a").isManual());

		Path file = paths.cacheFile("openai", "zh_cn", "alpha");
		String json = Files.readString(file).replace("\"世界\"", "\"世界！\"");
		Files.writeString(file, json);

		CacheFile edited = store.load("openai", "zh_cn", "alpha");
		assertEquals("世界！", edited.entries.get("b").translation);
		assertTrue(edited.entries.get("b").isManual(), "editing a cache file must promote the entry to manual");
		assertFalse(edited.entries.get("a").isManual());

		EffectiveTranslations resolved = EffectiveTranslations.resolve("alpha", "zh_cn", Map.of("b", "World changed in mod"),
			Map.of(), edited, Map.of(), new ProtectionRules(), false);
		assertEquals(Map.of("b", "世界！"), resolved.manualCache());
		assertEquals(Map.of("b", "世界！"), resolved.resolved());
		assertTrue(resolved.candidateKeys().contains("b"));
		assertTrue(resolved.keysNeedingApi().isEmpty());
	}

	@Test
	void manualFlagInCacheFileIsHonouredWithoutIndex() throws IOException {
		AutoI18nPaths paths = paths();
		Path file = paths.cacheFile("openai", "zh_cn", "alpha");
		Files.createDirectories(file.getParent());
		Files.writeString(file, """
			{"namespace":"alpha","provider":"openai","locale":"zh_cn","entries":{
			  "a":{"key":"a","source":"Hello","sourceHash":"%s","translation":"手动译文","origin":"manual"}
			}}
			""".formatted(Hashing.sha256("Hello")));
		CacheFile loaded = new CacheStore(paths).load("openai", "zh_cn", "alpha");
		assertTrue(loaded.entries.get("a").isManual());
	}

	@Test
	void overridesWinOverCacheAndInvalidOverridesAreReported() {
		CacheFile cache = new CacheFile("alpha", "openai", "zh_cn");
		cache.put(entry("a", "Hello %s", "你好 %s", "machine"));
		Map<String, String> overrides = new TreeMap<>();
		overrides.put("a", "您好 %s");
		overrides.put("b", "坏掉的 %d");
		EffectiveTranslations resolved = EffectiveTranslations.resolve("alpha", "zh_cn",
			Map.of("a", "Hello %s", "b", "Count %s"), Map.of(), cache, overrides, new ProtectionRules(), false);
		assertEquals("您好 %s", resolved.overridesValid().get("a"));
		assertEquals("您好 %s", resolved.resolved().get("a"));
		assertTrue(resolved.invalidOverrides().containsKey("b"));
		assertFalse(resolved.resolved().containsKey("b"));
		assertFalse(resolved.keysNeedingApi().contains("b"), "an invalid override must fail instead of being silently regenerated");
		assertTrue(resolved.invalidManualKeys().contains("b"));
	}

	@Test
	void overwriteExistingMachineTranslationOnlyHappensWhenEnabledAndTracked() {
		CacheFile cache = new CacheFile("alpha", "openai", "zh_cn");
		CacheEntry existing = entry("a", "Hello", "旧机器译文", "machine");
		cache.put(existing);
		Map<String, String> source = Map.of("a", "Hello");
		Map<String, String> officialTarget = Map.of("a", "旧机器译文");

		EffectiveTranslations disabled = EffectiveTranslations.resolve("alpha", "zh_cn", source, officialTarget,
			cache, Map.of(), new ProtectionRules(), false);
		assertTrue(disabled.machineExistingKeys().contains("a"));
		assertTrue(disabled.overwriteKeys().isEmpty());
		assertTrue(disabled.candidateKeys().isEmpty());
		assertTrue(disabled.runtimeEntries().isEmpty());

		EffectiveTranslations enabled = EffectiveTranslations.resolve("alpha", "zh_cn", source, officialTarget,
			cache, Map.of(), new ProtectionRules(), true);
		assertTrue(enabled.overwriteKeys().contains("a"));
		assertEquals(Map.of("a", "旧机器译文"), enabled.resolved());

		// Simulate the engine storing a refreshed machine translation for the overwritten key.
		CacheEntry refreshed = entry("a", "Hello", "新机器译文", "machine");
		refreshed.replacedTargetHash = Hashing.sha256("旧机器译文");
		CacheFile updated = new CacheFile("alpha", "openai", "zh_cn");
		updated.put(refreshed);
		EffectiveTranslations afterRefresh = EffectiveTranslations.resolve("alpha", "zh_cn", source, officialTarget,
			updated, Map.of(), new ProtectionRules(), true);
		assertTrue(afterRefresh.machineExistingKeys().contains("a"));
		assertEquals("新机器译文", afterRefresh.resolved().get("a"));
		assertTrue(afterRefresh.keysNeedingApi().isEmpty());

		// If the official file changes to a genuinely new human translation, it is no longer tracked as machine.
		EffectiveTranslations officialChanged = EffectiveTranslations.resolve("alpha", "zh_cn", source,
			Map.of("a", "人工新译文"), updated, Map.of(), new ProtectionRules(), true);
		assertFalse(officialChanged.machineExistingKeys().contains("a"));
		assertTrue(officialChanged.candidateKeys().isEmpty());
	}
}
