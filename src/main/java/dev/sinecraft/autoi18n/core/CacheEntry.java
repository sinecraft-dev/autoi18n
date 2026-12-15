package dev.sinecraft.autoi18n.core;

public final class CacheEntry {
	public String key = "";
	public String source = "";
	public String sourceHash = "";
	public String translation = "";
	public String providerType = "";
	public String model = "";
	public String origin = "machine";
	public String updatedAt = "";
	public String replacedTargetHash;

	public CacheEntry() {
	}

	public CacheEntry copy() {
		CacheEntry copy = new CacheEntry();
		copy.key = key;
		copy.source = source;
		copy.sourceHash = sourceHash;
		copy.translation = translation;
		copy.providerType = providerType;
		copy.model = model;
		copy.origin = origin;
		copy.updatedAt = updatedAt;
		copy.replacedTargetHash = replacedTargetHash;
		return copy;
	}

	public boolean isManual() {
		return "manual".equalsIgnoreCase(origin);
	}

	public String translationHash() {
		return Hashing.sha256(translation == null ? "" : translation);
	}
}
