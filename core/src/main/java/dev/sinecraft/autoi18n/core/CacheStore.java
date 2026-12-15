package dev.sinecraft.autoi18n.core;

import com.google.gson.JsonElement;
import com.google.gson.JsonObject;

import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.Map;
import java.util.TreeMap;

public final class CacheStore {
	private final AutoI18nPaths paths;

	public CacheStore(AutoI18nPaths paths) {
		this.paths = paths;
	}

	public CacheFile load(String provider, String locale, String namespace) throws IOException {
		CacheFile cache = new CacheFile(namespace, provider, LocaleUtil.normalize(locale));
		Path file = paths.cacheFile(provider, locale, namespace);
		if (!Files.isRegularFile(file)) {
			return cache;
		}
		JsonObject root = JsonSupport.parseObject(file);
		JsonElement entriesElement = root.get("entries");
		if (entriesElement != null && entriesElement.isJsonObject()) {
			for (Map.Entry<String, JsonElement> entry : entriesElement.getAsJsonObject().entrySet()) {
				if (!entry.getValue().isJsonObject()) {
					continue;
				}
				CacheEntry value = JsonSupport.COMPACT_GSON.fromJson(entry.getValue(), CacheEntry.class);
				if (value == null) {
					continue;
				}
				if (value.key == null || value.key.isBlank()) {
					value.key = entry.getKey();
				}
				if (value.translation == null) {
					value.translation = "";
				}
				if (value.source == null) {
					value.source = "";
				}
				if (value.sourceHash == null) {
					value.sourceHash = "";
				}
				if (value.origin == null || value.origin.isBlank()) {
					value.origin = "machine";
				}
				cache.entries.put(entry.getKey(), value);
			}
		}

		Map<String, String> writtenHashes = readIndexHashes(paths.cacheIndexFile(provider, locale, namespace));
		for (CacheEntry entry : cache.entries.values()) {
			if (entry.isManual()) {
				entry.origin = "manual";
				continue;
			}
			String writtenHash = writtenHashes.get(entry.key);
			if (writtenHash != null && !writtenHash.equals(entry.translationHash())) {
				// The cache file was edited outside AutoI18n after its last write: keep the edit as manual.
				entry.origin = "manual";
			} else {
				entry.origin = "machine";
			}
		}
		return cache;
	}

	public void save(CacheFile cache) throws IOException {
		CacheFile toWrite = cache.copy();
		Path file = paths.cacheFile(cache.provider, cache.locale, cache.namespace);
		Path indexFile = paths.cacheIndexFile(cache.provider, cache.locale, cache.namespace);
		Map<String, String> written = new TreeMap<>();
		for (CacheEntry entry : toWrite.entries.values()) {
			if (entry.translation == null) {
				entry.translation = "";
			}
			written.put(entry.key, entry.translationHash());
		}
		JsonSupport.writePretty(file, toWrite);
		JsonObject indexRoot = new JsonObject();
		JsonObject hashes = new JsonObject();
		for (Map.Entry<String, String> entry : written.entrySet()) {
			hashes.addProperty(entry.getKey(), entry.getValue());
		}
		indexRoot.add("written", hashes);
		JsonSupport.writePretty(indexFile, indexRoot);
	}

	private static Map<String, String> readIndexHashes(Path indexFile) {
		Map<String, String> result = new TreeMap<>();
		if (!Files.isRegularFile(indexFile)) {
			return result;
		}
		try {
			JsonObject root = JsonSupport.parseObject(indexFile);
			JsonElement written = root.get("written");
			if (written != null && written.isJsonObject()) {
				for (Map.Entry<String, JsonElement> entry : written.getAsJsonObject().entrySet()) {
					if (entry.getValue().isJsonPrimitive()) {
						result.put(entry.getKey(), entry.getValue().getAsString());
					}
				}
			}
		} catch (IOException | RuntimeException ignored) {
			// A missing or broken write index only weakens manual-edit detection; it must not lose cache entries.
		}
		return result;
	}
}
