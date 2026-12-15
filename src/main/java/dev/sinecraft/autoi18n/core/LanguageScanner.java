package dev.sinecraft.autoi18n.core;

import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.TreeMap;
import java.util.TreeSet;
import java.util.stream.Stream;

public final class LanguageScanner {
	private LanguageScanner() {
	}

	public static LanguageInventory scan(List<ModRoot> modRoots) {
		Map<String, NamespaceAccumulator> namespaces = new TreeMap<>();
		List<ModSummary> mods = new ArrayList<>();
		List<String> warnings = new ArrayList<>();

		List<ModRoot> sortedRoots = new ArrayList<>(modRoots);
		sortedRoots.sort(Comparator.comparing(ModRoot::modId));

		for (ModRoot mod : sortedRoots) {
			TreeSet<String> modNamespaces = new TreeSet<>();
			boolean hasEnUs = false;
			boolean hasAnyLang = false;
			List<Path> roots = new ArrayList<>(mod.roots());
			roots.sort(Comparator.comparing(Path::toString));

			for (Path root : roots) {
				Path assets = root.resolve("assets");
				if (!Files.isDirectory(assets)) {
					continue;
				}
				List<Path> namespaceDirs = listChildren(assets, warnings, mod.modId());
				for (Path namespaceDir : namespaceDirs) {
					if (!Files.isDirectory(namespaceDir)) {
						continue;
					}
					String namespace = namespaceDir.getFileName().toString();
					Path langDir = namespaceDir.resolve("lang");
					if (!Files.isDirectory(langDir)) {
						continue;
					}
					List<Path> langFiles = listChildren(langDir, warnings, mod.modId());
					for (Path langFile : langFiles) {
						String fileName = langFile.getFileName().toString();
						if (!Files.isRegularFile(langFile) || !fileName.endsWith(".json")) {
							continue;
						}
						String locale = LocaleUtil.normalize(fileName.substring(0, fileName.length() - ".json".length()));
						if (!LocaleUtil.isValidLocale(locale)) {
							warnings.add("Skipped invalid locale file " + langFile + " in mod " + mod.modId());
							continue;
						}
						Map<String, String> entries;
						try {
							entries = JsonSupport.readStringMap(langFile);
						} catch (IOException e) {
							warnings.add("Could not read " + langFile + " in mod " + mod.modId() + ": " + e.getMessage());
							continue;
						}
						NamespaceAccumulator accumulator = namespaces.computeIfAbsent(namespace, NamespaceAccumulator::new);
						accumulator.modNames.putIfAbsent(mod.modId(), mod.modName());
						Map<String, String> language = accumulator.languages.computeIfAbsent(locale, ignored -> new TreeMap<>());
						for (Map.Entry<String, String> entry : entries.entrySet()) {
							language.put(entry.getKey(), entry.getValue());
							accumulator.keyOwners.putIfAbsent(entry.getKey(), mod.modId());
						}
						modNamespaces.add(namespace);
						hasAnyLang = true;
						if (AutoI18nConstants.SOURCE_LOCALE.equals(locale)) {
							hasEnUs = true;
						}
					}
				}
			}
			mods.add(new ModSummary(mod.modId(), mod.modName(), modNamespaces, hasEnUs, hasAnyLang));
		}

		Map<String, NamespaceInventory> inventoryNamespaces = new LinkedHashMap<>();
		for (NamespaceAccumulator accumulator : namespaces.values()) {
			inventoryNamespaces.put(accumulator.namespace, accumulator.toInventory());
		}
		return new LanguageInventory(inventoryNamespaces, mods, warnings);
	}

	private static List<Path> listChildren(Path directory, List<String> warnings, String modId) {
		try (Stream<Path> stream = Files.list(directory)) {
			return stream.sorted(Comparator.comparing(path -> path.getFileName().toString())).toList();
		} catch (IOException | RuntimeException e) {
			warnings.add("Could not list " + directory + " in mod " + modId + ": " + e.getMessage());
			return List.of();
		}
	}

	private static final class NamespaceAccumulator {
		private final String namespace;
		private final Map<String, String> modNames = new LinkedHashMap<>();
		private final Map<String, Map<String, String>> languages = new TreeMap<>();
		private final Map<String, String> keyOwners = new TreeMap<>();

		private NamespaceAccumulator(String namespace) {
			this.namespace = namespace;
		}

		private NamespaceInventory toInventory() {
			return new NamespaceInventory(namespace, modNames, languages, keyOwners);
		}
	}
}
