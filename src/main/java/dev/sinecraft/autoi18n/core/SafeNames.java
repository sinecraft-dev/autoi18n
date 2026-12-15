package dev.sinecraft.autoi18n.core;

public final class SafeNames {
	private SafeNames() {
	}

	public static String segment(String raw) {
		if (raw == null) {
			return "_";
		}
		String value = raw.trim().replaceAll("[^A-Za-z0-9._-]", "_");
		if (value.isEmpty()) {
			return "_";
		}
		if (value.equals(".") || value.equals("..")) {
			return "_" + value.replace('.', '_');
		}
		return value;
	}

	public static String namespace(String raw) {
		String value = segment(raw).toLowerCase(java.util.Locale.ROOT);
		return value.isEmpty() ? "unknown" : value;
	}
}
