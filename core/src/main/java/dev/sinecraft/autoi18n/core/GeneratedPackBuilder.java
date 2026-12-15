package dev.sinecraft.autoi18n.core;

import com.google.gson.JsonObject;

import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.List;
import java.util.Map;
import java.util.stream.Stream;

public final class GeneratedPackBuilder {
	private final AutoI18nPaths paths;
	private final CacheStore cacheStore;
	private final OverrideStore overrideStore;

	public GeneratedPackBuilder(AutoI18nPaths paths, CacheStore cacheStore, OverrideStore overrideStore) {
		this.paths = paths;
		this.cacheStore = cacheStore;
		this.overrideStore = overrideStore;
	}

	public record Result(boolean changed, int namespaceFiles, int keyCount) {
	}

	public static void ensurePackMeta(Path generatedDirectory) throws IOException {
		Path meta = generatedDirectory.resolve("pack.mcmeta");
		if (!Files.isRegularFile(meta)) {
			JsonSupport.writePretty(meta, packMeta("AutoI18n runtime translations"));
		}
	}

	public Result rebuild(LanguageInventory inventory, AutoI18nConfig config, String targetLocale, String providerName)
			throws IOException {
		String locale = LocaleUtil.normalize(targetLocale);
		Path generated = paths.generatedDirectory();
		ensurePackMeta(generated);
		String before = fingerprint(generated);

		Path assets = generated.resolve("assets");
		deleteRecursively(assets);

		int namespaceFiles = 0;
		int keyCount = 0;
		for (NamespaceInventory namespace : inventory.namespaces().values()) {
			if (!namespace.hasEnUs()) {
				continue;
			}
			CacheFile cache = cacheStore.load(providerName, locale, namespace.namespace());
			Map<String, String> overrides = overrideStore.load(locale, namespace.namespace());
			EffectiveTranslations effective = EffectiveTranslations.resolve(namespace.namespace(), locale,
				namespace.enUs(), namespace.language(locale), cache, overrides, config.protection,
				config.overwriteExistingMachineTranslations);
			Map<String, String> entries = effective.runtimeEntries();
			if (entries.isEmpty()) {
				continue;
			}
			Path target = paths.generatedLangFile(namespace.namespace(), locale);
			JsonSupport.writePretty(target, entries);
			namespaceFiles++;
			keyCount += entries.size();
		}

		JsonSupport.writePretty(generated.resolve("pack.mcmeta"),
			packMeta("AutoI18n generated translations [" + locale + " / " + providerName + "]"));
		String after = fingerprint(generated);
		return new Result(!before.equals(after), namespaceFiles, keyCount);
	}

	public static JsonObject packMeta(String description) {
		JsonObject pack = new JsonObject();
		// Minecraft 26.4 requires min_format/max_format for pack format versions above 64;
		// pack_format is kept for tools and loaders that still read the legacy field.
		pack.addProperty("pack_format", AutoI18nConstants.GENERATED_PACK_FORMAT);
		pack.addProperty("min_format", AutoI18nConstants.GENERATED_PACK_FORMAT);
		pack.addProperty("max_format", 999);
		pack.addProperty("description", description);
		JsonObject root = new JsonObject();
		root.add("pack", pack);
		return root;
	}

	public static String fingerprint(Path root) {
		if (!Files.isDirectory(root)) {
			return "";
		}
		List<String> lines = new ArrayList<>();
		try (Stream<Path> stream = Files.walk(root)) {
			stream.filter(Files::isRegularFile)
				.sorted(Comparator.comparing(path -> root.relativize(path).toString()))
				.forEach(path -> {
					try {
						String relative = root.relativize(path).toString().replace('\\', '/');
						byte[] bytes = Files.readAllBytes(path);
						lines.add(relative + ":" + Hashing.sha256(new String(bytes, StandardCharsets.UTF_8)));
					} catch (IOException e) {
						lines.add(root.relativize(path).toString().replace('\\', '/') + ":unreadable");
					}
				});
		} catch (IOException e) {
			return "";
		}
		return Hashing.sha256(String.join("\n", lines));
	}

	public static void deleteRecursively(Path path) throws IOException {
		if (!Files.exists(path)) {
			return;
		}
		try (Stream<Path> stream = Files.walk(path)) {
			List<Path> entries = stream.sorted(Comparator.reverseOrder()).toList();
			for (Path entry : entries) {
				Files.deleteIfExists(entry);
			}
		}
	}
}
