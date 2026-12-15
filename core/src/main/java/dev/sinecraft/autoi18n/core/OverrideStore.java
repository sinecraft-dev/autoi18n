package dev.sinecraft.autoi18n.core;

import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.Collections;
import java.util.Map;
import java.util.TreeMap;

public final class OverrideStore {
	private final AutoI18nPaths paths;

	public OverrideStore(AutoI18nPaths paths) {
		this.paths = paths;
	}

	public Map<String, String> load(String locale, String namespace) throws IOException {
		Path file = paths.overrideFile(locale, namespace);
		if (!Files.isRegularFile(file)) {
			return Collections.emptyMap();
		}
		return Collections.unmodifiableMap(new TreeMap<>(JsonSupport.readStringMap(file)));
	}

	/**
	 * Writes the manual translations for one namespace. Blank values are ignored and an empty map
	 * removes the override file so the namespace falls back to machine cache and official values.
	 */
	public void save(String locale, String namespace, Map<String, String> overrides) throws IOException {
		Path file = paths.overrideFile(locale, namespace);
		Map<String, String> sorted = new TreeMap<>();
		if (overrides != null) {
			for (Map.Entry<String, String> entry : overrides.entrySet()) {
				if (entry.getKey() == null || entry.getValue() == null || entry.getValue().isBlank()) {
					continue;
				}
				sorted.put(entry.getKey(), entry.getValue());
			}
		}
		if (sorted.isEmpty()) {
			Files.deleteIfExists(file);
			return;
		}
		JsonSupport.writePretty(file, sorted);
	}
}
