package dev.sinecraft.autoi18n.core.provider;

public final class SecretResolver {
	private SecretResolver() {
	}

	public static String resolve(String raw) throws ProviderException {
		if (raw == null) {
			return "";
		}
		String value = raw.trim();
		if (!value.startsWith("env:")) {
			return value;
		}
		String name = value.substring("env:".length()).trim();
		if (name.isEmpty()) {
			throw ProviderException.config("Environment variable reference is empty; use env:NAME");
		}
		String resolved = System.getenv(name);
		if (resolved == null || resolved.isBlank()) {
			throw ProviderException.config("Environment variable '" + name + "' is not set");
		}
		return resolved;
	}

	public static boolean isEnvReference(String raw) {
		return raw != null && raw.trim().startsWith("env:");
	}
}
