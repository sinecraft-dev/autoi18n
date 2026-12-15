package dev.sinecraft.autoi18n.core;

import java.util.Map;
import java.util.TreeMap;

public final class CacheFile {
	public String namespace = "";
	public String provider = "";
	public String locale = "";
	public Map<String, CacheEntry> entries = new TreeMap<>();

	public CacheFile() {
	}

	public CacheFile(String namespace, String provider, String locale) {
		this.namespace = namespace;
		this.provider = provider;
		this.locale = locale;
	}

	public CacheFile copy() {
		CacheFile copy = new CacheFile(namespace, provider, locale);
		for (Map.Entry<String, CacheEntry> entry : entries.entrySet()) {
			if (entry.getValue() != null) {
				copy.entries.put(entry.getKey(), entry.getValue().copy());
			}
		}
		return copy;
	}

	public void put(CacheEntry entry) {
		if (entry != null && entry.key != null) {
			entries.put(entry.key, entry);
		}
	}
}
