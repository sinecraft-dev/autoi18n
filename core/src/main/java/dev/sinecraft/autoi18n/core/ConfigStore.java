package dev.sinecraft.autoi18n.core;

import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.nio.file.StandardCopyOption;
import java.time.Instant;

public final class ConfigStore {
	private ConfigStore() {
	}

	public record LoadResult(AutoI18nConfig config, boolean created, String warning) {
	}

	public static LoadResult load(Path configFile) {
		if (!Files.exists(configFile)) {
			AutoI18nConfig config = AutoI18nConfig.defaults();
			try {
				save(configFile, config);
				return new LoadResult(config, true, null);
			} catch (IOException e) {
				return new LoadResult(config, true, "Could not write default config: " + e.getMessage());
			}
		}

		try {
			String text = Files.readString(configFile, StandardCharsets.UTF_8);
			AutoI18nConfig config = JsonSupport.COMPACT_GSON.fromJson(JsonSupport.stripBom(text), AutoI18nConfig.class);
			if (config == null) {
				throw new IOException("Config file is empty");
			}
			config.normalize();
			return new LoadResult(config, false, null);
		} catch (RuntimeException | IOException e) {
			Path backup = configFile.resolveSibling(configFile.getFileName() + ".broken-" + Instant.now().toEpochMilli());
			String backupNote = "";
			try {
				Files.move(configFile, backup, StandardCopyOption.REPLACE_EXISTING);
				backupNote = " A copy was moved to " + backup.getFileName() + ".";
			} catch (IOException moveError) {
				backupNote = " The broken file could not be backed up.";
			}
			AutoI18nConfig fallback = AutoI18nConfig.defaults();
			try {
				save(configFile, fallback);
			} catch (IOException saveError) {
				backupNote += " Defaults could not be written.";
			}
			return new LoadResult(fallback, true, "Could not parse config (" + e.getClass().getSimpleName() + ")." + backupNote);
		}
	}

	public static void save(Path configFile, AutoI18nConfig config) throws IOException {
		config.normalize();
		JsonSupport.writePretty(configFile, config);
	}
}
