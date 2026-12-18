package dev.sinecraft.autoi18n.core;

import dev.sinecraft.autoi18n.core.provider.ProviderException;
import dev.sinecraft.autoi18n.core.provider.TranslationItem;
import dev.sinecraft.autoi18n.core.provider.TranslationProvider;
import org.junit.jupiter.api.Test;

import java.util.ArrayList;
import java.util.HashSet;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.TreeMap;
import java.util.function.Function;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertTrue;

class NamespaceTranslationEngineTest {
	private static final ProviderProfile PROFILE = new ProviderProfile("fake", "fake");

	private AutoI18nConfig config(int batchSize, int retries) {
		AutoI18nConfig config = AutoI18nConfig.defaults();
		config.batchSize = batchSize;
		config.maxRetries = retries;
		config.retryBackoffMs = 0;
		config.requestDelayMs = 0;
		return config;
	}

	private Map<String, String> source() {
		Map<String, String> source = new TreeMap<>();
		source.put("a", "Hello %s");
		source.put("b", "World");
		source.put("c", "Line 1\nLine 2");
		source.put("d", "§aGreen text");
		source.put("e", "Never returned");
		return source;
	}

	@Test
	void retriesTransientErrorsRejectsInvalidPlaceholdersAndFallsBackForMissingKeys() {
		List<Integer> batches = new ArrayList<>();
		int[] requests = {0};
		int[] failOnce = {0};
		TranslationProvider provider = new TranslationProvider() {
			@Override
			public String typeId() {
				return "fake";
			}

			@Override
			public Map<String, String> translateBatch(List<TranslationItem> items, String sourceLocale,
					String targetLocale, dev.sinecraft.autoi18n.core.CancellationToken cancel) throws ProviderException {
				requests[0]++;
				batches.add(items.size());
				Set<String> ids = new HashSet<>();
				for (TranslationItem item : items) {
					ids.add(item.id());
				}
				if (ids.contains("a") && failOnce[0] == 0) {
					failOnce[0]++;
					throw new ProviderException("http_error", "HTTP 503", true);
				}
				Map<String, String> result = new LinkedHashMap<>();
				if (ids.contains("a")) {
					result.put("a", "你好 %s");
				}
				if (ids.contains("b")) {
					result.put("b", "世界");
				}
				if (ids.contains("c")) {
					result.put("c", "第一行\n第二行");
				}
				if (ids.contains("d")) {
					result.put("d", "§b绿色文本");
				}
				// "e" is deliberately never returned.
				return result;
			}
		};

		List<TranslationProgress> progressEvents = new ArrayList<>();
		NamespaceTranslationEngine engine = new NamespaceTranslationEngine();
		NamespaceTranslationResult result = engine.translate("alpha", "zh_cn", source(), Map.of(),
			new CacheFile("alpha", "fake", "zh_cn"), Map.of(), PROFILE, provider, config(2, 2),
			new CancellationToken(), progressEvents::add);

		assertEquals(5, result.candidates());
		assertEquals(3, result.translated());
		assertEquals(2, result.failed());
		assertEquals(3, result.batches());
		assertEquals(6, result.requests(), "1 failed + 1 retry for [a,b], 1 for [c,d], 3 attempts for missing e");
		assertEquals(List.of(2, 2, 2, 1, 1, 1), batches);
		assertEquals(Set.of("d", "e"), result.failures().keySet());
		assertTrue(result.failures().get("d").reason.contains("Validation failed"));
		assertTrue(result.failures().get("d").reason.contains("formatting"));
		assertTrue(result.failures().get("e").reason.contains("missing this key"));
		assertEquals(Set.of("a", "b", "c"), result.cache().entries.keySet());
		assertEquals("你好 %s", result.cache().entries.get("a").translation);
		assertEquals(Hashing.sha256("Line 1\nLine 2"), result.cache().entries.get("c").sourceHash);
		assertEquals("machine", result.cache().entries.get("a").origin);
		assertEquals(5, result.clearedFailureKeys().size());
		assertFalse(result.cancelled());
		assertEquals(0, result.unprocessed());

		TranslationProgress last = progressEvents.get(progressEvents.size() - 1);
		assertEquals(5, last.processed());
		assertEquals(5, last.total());
		assertEquals(3, last.translated());
		assertEquals(2, last.failed());
		assertEquals(6, last.requests());

		// A second resolution sees the cached valid translations as hits and only retries the failed keys.
		EffectiveTranslations effective = EffectiveTranslations.resolve("alpha", "zh_cn", source(), Map.of(),
			result.cache(), Map.of(), new ProtectionRules(), false);
		assertEquals(List.of("d", "e"), effective.keysNeedingApi());
		assertEquals("世界", effective.resolved().get("b"));
	}

	@Test
	void cacheHitsAvoidProviderCallsAndOnlyChangedKeysAreSent() {
		Map<String, String> source = source();
		source.remove("d");
		source.remove("e");
		CacheFile cache = new CacheFile("alpha", "fake", "zh_cn");
		for (String key : List.of("a", "b")) {
			CacheEntry entry = new CacheEntry();
			entry.key = key;
			entry.source = source.get(key);
			entry.sourceHash = Hashing.sha256(source.get(key));
			entry.translation = key.equals("a") ? "你好 %s" : "世界";
			entry.origin = "machine";
			cache.put(entry);
		}
		List<String> sent = new ArrayList<>();
		TranslationProvider provider = new TranslationProvider() {
			@Override
			public String typeId() {
				return "fake";
			}

			@Override
			public Map<String, String> translateBatch(List<TranslationItem> items, String sourceLocale,
					String targetLocale, dev.sinecraft.autoi18n.core.CancellationToken cancel) {
				for (TranslationItem item : items) {
					sent.add(item.id());
				}
				return Map.of("c", "第一行\n第二行");
			}
		};
		NamespaceTranslationResult result = new NamespaceTranslationEngine().translate("alpha", "zh_cn", source,
			Map.of(), cache, Map.of(), PROFILE, provider, config(10, 0), new CancellationToken(), null);
		assertEquals(List.of("c"), sent);
		assertEquals(2, result.cacheHits());
		assertEquals(1, result.translated());
		assertEquals(1, result.requests());
		assertTrue(result.failures().isEmpty());
	}

	@Test
	void missingKeysAreRetriedWhenTheProviderMakesPartialProgress() {
		Map<String, String> source = new TreeMap<>(Map.of("a", "A", "b", "B"));
		int[] calls = {0};
		List<Set<String>> requestedIds = new ArrayList<>();
		TranslationProvider provider = new TranslationProvider() {
			@Override
			public String typeId() {
				return "fake";
			}

			@Override
			public Map<String, String> translateBatch(List<TranslationItem> items, String sourceLocale,
					String targetLocale, dev.sinecraft.autoi18n.core.CancellationToken cancel) {
				calls[0]++;
				Set<String> ids = new HashSet<>();
				for (TranslationItem item : items) {
					ids.add(item.id());
				}
				requestedIds.add(ids);
				if (calls[0] == 1) {
					return Map.of("a", "甲");
				}
				return Map.of("b", "乙");
			}
		};
		NamespaceTranslationResult result = new NamespaceTranslationEngine().translate("alpha", "zh_cn", source,
			Map.of(), new CacheFile(), Map.of(), PROFILE, provider, config(5, 0), new CancellationToken(), null);
		assertEquals(2, result.requests());
		assertEquals(2, result.translated());
		assertTrue(result.failures().isEmpty());
		assertEquals(Set.of("a", "b"), requestedIds.get(0));
		assertEquals(Set.of("b"), requestedIds.get(1));
	}

	@Test
	void nonRetryableProviderErrorFailsFastWithoutRetries() {
		Map<String, String> source = new TreeMap<>(Map.of("a", "A", "b", "B"));
		int[] calls = {0};
		TranslationProvider provider = new TranslationProvider() {
			@Override
			public String typeId() {
				return "fake";
			}

			@Override
			public Map<String, String> translateBatch(List<TranslationItem> items, String sourceLocale,
					String targetLocale, dev.sinecraft.autoi18n.core.CancellationToken cancel) throws ProviderException {
				calls[0]++;
				throw ProviderException.config("baseUrl is missing");
			}
		};
		NamespaceTranslationResult result = new NamespaceTranslationEngine().translate("alpha", "zh_cn", source,
			Map.of(), new CacheFile(), Map.of(), PROFILE, provider, config(10, 5), new CancellationToken(), null);
		assertEquals(1, calls[0]);
		assertEquals(2, result.failed());
		assertTrue(result.failures().get("a").reason.contains("baseUrl is missing"));
		assertTrue(result.cache().entries.isEmpty());
	}

	@Test
	void cancelledTokenSkipsNetworkAndReportsUnprocessedKeys() {
		Map<String, String> source = new TreeMap<>(Map.of("a", "A", "b", "B"));
		CancellationToken token = new CancellationToken();
		token.cancel();
		int[] calls = {0};
		TranslationProvider provider = new TranslationProvider() {
			@Override
			public String typeId() {
				return "fake";
			}

			@Override
			public Map<String, String> translateBatch(List<TranslationItem> items, String sourceLocale,
					String targetLocale, dev.sinecraft.autoi18n.core.CancellationToken cancel) {
				calls[0]++;
				return Map.of();
			}
		};
		NamespaceTranslationResult result = new NamespaceTranslationEngine().translate("alpha", "zh_cn", source,
			Map.of(), new CacheFile(), Map.of(), PROFILE, provider, config(10, 2), token, null);
		assertTrue(result.cancelled());
		assertEquals(0, calls[0]);
		assertEquals(0, result.translated());
		assertEquals(2, result.unprocessed());
		assertEquals(2, result.candidates());
	}

	@Test
	void invalidOverrideIsRecordedAndNeverSentToProvider() {
		Map<String, String> source = new TreeMap<>(Map.of("a", "Count %s"));
		List<String> sent = new ArrayList<>();
		TranslationProvider provider = new TranslationProvider() {
			@Override
			public String typeId() {
				return "fake";
			}

			@Override
			public Map<String, String> translateBatch(List<TranslationItem> items, String sourceLocale,
					String targetLocale, dev.sinecraft.autoi18n.core.CancellationToken cancel) {
				items.forEach(item -> sent.add(item.id()));
				return Map.of("a", "计数 %s");
			}
		};
		NamespaceTranslationResult result = new NamespaceTranslationEngine().translate("alpha", "zh_cn", source,
			Map.of(), new CacheFile(), Map.of("a", "错误 %d"), PROFILE, provider, config(10, 2),
			new CancellationToken(), null);
		assertTrue(sent.isEmpty());
		assertNotNull(result.failures().get("a"));
		assertTrue(result.failures().get("a").reason.contains("override failed validation"));
		assertEquals(0, result.translated());
		assertEquals(1, result.failed());
		assertNull(result.cache().entries.get("a"));
	}

	@Test
	void overwriteModeRecordsReplacedTargetHash() {
		Map<String, String> source = new TreeMap<>(Map.of("a", "Hello"));
		Map<String, String> officialTarget = new TreeMap<>(Map.of("a", "旧机器译文"));
		CacheFile cache = new CacheFile("alpha", "fake", "zh_cn");
		CacheEntry old = new CacheEntry();
		old.key = "a";
		old.source = "Hello";
		old.sourceHash = Hashing.sha256("Hello");
		old.translation = "旧机器译文";
		old.origin = "machine";
		cache.put(old);
		AutoI18nConfig config = config(10, 1);
		config.overwriteExistingMachineTranslations = true;
		TranslationProvider provider = new TranslationProvider() {
			@Override
			public String typeId() {
				return "fake";
			}

			@Override
			public Map<String, String> translateBatch(List<TranslationItem> items, String sourceLocale,
					String targetLocale, dev.sinecraft.autoi18n.core.CancellationToken cancel) {
				return Map.of("a", "新机器译文");
			}
		};
		// The cache entry still matches the source, so it is a cache hit (no provider call).
		NamespaceTranslationResult cached = new NamespaceTranslationEngine().translate("alpha", "zh_cn", source,
			officialTarget, cache, Map.of(), PROFILE, provider, config, new CancellationToken(), null);
		assertEquals(1, cached.cacheHits());
		assertEquals(0, cached.translated());

		// Make the cached machine translation stale, which forces a fresh overwrite translation.
		old.source = "Old source";
		old.sourceHash = Hashing.sha256("Old source");
		NamespaceTranslationResult refreshed = new NamespaceTranslationEngine().translate("alpha", "zh_cn", source,
			officialTarget, cache, Map.of(), PROFILE, provider, config, new CancellationToken(), null);
		assertEquals(1, refreshed.translated());
		assertEquals(Hashing.sha256("旧机器译文"), refreshed.cache().entries.get("a").replacedTargetHash);
		assertEquals("新机器译文", refreshed.cache().entries.get("a").translation);
	}

	@Test
	void singleItemProviderReportsEveryKeyAndCheckpointsIncrementally() {
		List<String> requestedKeys = new ArrayList<>();
		List<String> translatedKeys = new ArrayList<>();
		int[] checkpoints = {0};
		dev.sinecraft.autoi18n.core.provider.SingleItemTranslationProvider provider =
			new dev.sinecraft.autoi18n.core.provider.SingleItemTranslationProvider() {
				@Override
				public String typeId() {
					return "single";
				}

				@Override
				public String translateItem(String text, String sourceLocale, String targetLocale,
						dev.sinecraft.autoi18n.core.CancellationToken cancel) {
					return "[" + text + "]";
				}

				@Override
				public Map<String, String> translateBatch(List<TranslationItem> items, String sourceLocale,
						String targetLocale, dev.sinecraft.autoi18n.core.CancellationToken cancel) {
					throw new AssertionError("engine should drive single-item providers key by key");
				}
			};
		Map<String, String> source = new TreeMap<>();
		source.put("k1", "One");
		source.put("k2", "Two");
		source.put("k3", "Three");
		TranslationProgressListener listener = new TranslationProgressListener() {
			@Override
			public void onProgress(TranslationProgress progress) {
			}

			@Override
			public void onRequest(List<String> keys) {
				requestedKeys.addAll(keys);
			}

			@Override
			public void onKey(String key, String translation, String failureReason) {
				if (translation != null) {
					translatedKeys.add(key);
				}
			}

			@Override
			public void onCheckpoint(CacheFile cache, Map<String, FailureRecord> failures) {
				checkpoints[0]++;
			}
		};
		NamespaceTranslationResult result = new NamespaceTranslationEngine().translate("alpha", "zh_cn", source,
			Map.of(), new CacheFile("alpha", "single", "zh_cn"), Map.of(), PROFILE, provider, config(10, 1),
			new CancellationToken(), listener);

		assertEquals(3, result.translated());
		assertEquals(List.of("k1", "k2", "k3"), requestedKeys);
		assertEquals(List.of("k1", "k2", "k3"), translatedKeys);
		assertTrue(checkpoints[0] >= 3);
	}
}
