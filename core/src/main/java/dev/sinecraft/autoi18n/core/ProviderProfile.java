package dev.sinecraft.autoi18n.core;

import java.util.LinkedHashMap;
import java.util.Map;

public final class ProviderProfile {
	public String name = "openai";
	public String type = "openai_compatible";
	public boolean enabled = true;
	public Map<String, String> settings = new LinkedHashMap<>();

	public ProviderProfile() {
	}

	public ProviderProfile(String name, String type) {
		this.name = name;
		this.type = type;
	}

	public String setting(String key) {
		String value = settings.get(key);
		return value == null ? "" : value;
	}

	public ProviderProfile withSetting(String key, String value) {
		settings.put(key, value == null ? "" : value);
		return this;
	}

	public ProviderProfile copy() {
		ProviderProfile copy = new ProviderProfile(name, type);
		copy.enabled = enabled;
		copy.settings = new LinkedHashMap<>(settings);
		return copy;
	}
}
