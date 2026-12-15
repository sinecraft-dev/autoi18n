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
}
