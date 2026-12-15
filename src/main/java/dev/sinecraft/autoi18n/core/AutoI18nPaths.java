package dev.sinecraft.autoi18n.core;

import java.nio.file.Path;

public final class AutoI18nPaths {
	private final Path gameDirectory;

	public AutoI18nPaths(Path gameDirectory) {
		this.gameDirectory = gameDirectory.toAbsolutePath().normalize();
	}

	public Path gameDirectory() {
		return gameDirectory;
	}

	public Path rootDirectory() {
		return gameDirectory.resolve(AutoI18nConstants.ROOT_DIRECTORY).normalize();
	}

	public Path configFile() {
		return gameDirectory.resolve(AutoI18nConstants.CONFIG_FILE).normalize();
	}

	public Path generatedDirectory() {
		return rootDirectory().resolve("generated");
	}

	public Path generatedLangFile(String namespace, String locale) {
		return generatedDirectory()
			.resolve("assets")
			.resolve(SafeNames.namespace(namespace))
			.resolve("lang")
			.resolve(safeLocale(locale) + ".json");
	}

	public Path cacheDirectory() {
		return rootDirectory().resolve("cache");
	}

	public Path cacheFile(String provider, String locale, String namespace) {
		return cacheDirectory()
			.resolve(SafeNames.segment(provider))
			.resolve(safeLocale(locale))
			.resolve(SafeNames.namespace(namespace) + ".json");
	}

	public Path cacheIndexFile(String provider, String locale, String namespace) {
		return cacheDirectory()
			.resolve(".index")
			.resolve(SafeNames.segment(provider))
			.resolve(safeLocale(locale))
			.resolve(SafeNames.namespace(namespace) + ".json");
	}

	public Path failureFile(String provider, String locale, String namespace) {
		return cacheDirectory()
			.resolve(".failures")
			.resolve(SafeNames.segment(provider))
			.resolve(safeLocale(locale))
			.resolve(SafeNames.namespace(namespace) + ".json");
	}

	public Path overridesDirectory() {
		return rootDirectory().resolve("overrides");
	}

	public Path overrideFile(String locale, String namespace) {
		return overridesDirectory()
			.resolve(safeLocale(locale))
			.resolve(SafeNames.namespace(namespace) + ".json");
	}

	public Path exportDirectory(String configuredDirectory) {
		String value = configuredDirectory == null || configuredDirectory.isBlank()
			? AutoI18nConstants.ROOT_DIRECTORY + "/exports"
			: configuredDirectory.trim();
		Path configured = Path.of(value);
		return (configured.isAbsolute() ? configured : gameDirectory.resolve(configured)).normalize();
	}

	public Path exportFile(String configuredDirectory, String namespace, String locale) {
		return exportDirectory(configuredDirectory)
			.resolve(SafeNames.namespace(namespace))
			.resolve(safeLocale(locale) + ".json");
	}

	public Path exportReportFile(String configuredDirectory) {
		return exportDirectory(configuredDirectory).resolve("report.json");
	}

	private static String safeLocale(String locale) {
		String normalized = LocaleUtil.normalize(locale);
		return normalized.isEmpty() ? "unknown" : SafeNames.segment(normalized);
	}
}
