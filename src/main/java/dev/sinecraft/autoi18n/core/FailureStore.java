package dev.sinecraft.autoi18n.core;

import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.Map;
import java.util.TreeMap;

public final class FailureStore {
	private final AutoI18nPaths paths;

	public FailureStore(AutoI18nPaths paths) {
		this.paths = paths;
	}

	public Map<String, FailureRecord> load(String provider, String locale, String namespace) throws IOException {
		Path file = paths.failureFile(provider, locale, namespace);
		Map<String, FailureRecord> result = new TreeMap<>();
		if (!Files.isRegularFile(file)) {
			return result;
		}
		FailureFile parsed = JsonSupport.COMPACT_GSON.fromJson(JsonSupport.parseObject(file), FailureFile.class);
		if (parsed != null && parsed.failures != null) {
			for (Map.Entry<String, FailureRecord> entry : parsed.failures.entrySet()) {
				if (entry.getValue() != null) {
					if (entry.getValue().key == null || entry.getValue().key.isBlank()) {
						entry.getValue().key = entry.getKey();
					}
					result.put(entry.getKey(), entry.getValue());
				}
			}
		}
		return result;
	}

	public void save(String provider, String locale, String namespace, Map<String, FailureRecord> failures) throws IOException {
		Path file = paths.failureFile(provider, locale, namespace);
		if (failures == null || failures.isEmpty()) {
			Files.deleteIfExists(file);
			return;
		}
		FailureFile data = new FailureFile();
		data.namespace = namespace;
		data.provider = provider;
		data.locale = LocaleUtil.normalize(locale);
		data.failures = new TreeMap<>(failures);
		JsonSupport.writePretty(file, data);
	}

	public static Map<String, FailureRecord> merge(Map<String, FailureRecord> previous,
			java.util.Collection<String> clearedKeys, Map<String, FailureRecord> current) {
		Map<String, FailureRecord> merged = new TreeMap<>();
		if (previous != null) {
			merged.putAll(previous);
		}
		if (clearedKeys != null) {
			for (String key : clearedKeys) {
				merged.remove(key);
			}
		}
		if (current != null) {
			merged.putAll(current);
		}
		return merged;
	}
}
