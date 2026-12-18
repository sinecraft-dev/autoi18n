package dev.sinecraft.autoi18n.core;

import java.io.IOException;
import java.io.InputStream;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.Enumeration;
import java.util.LinkedHashMap;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Map;
import java.util.TreeMap;
import java.util.TreeSet;
import java.util.stream.Stream;
import java.util.zip.ZipEntry;
import java.util.zip.ZipFile;

/**
 * Reads {@code assets/<namespace>/lang/<locale>.json} from mod roots. A root may be a directory
 * (Fabric root paths, NeoForge content roots, development output folders) or a jar archive
 * (NeoForge / Forge mod files).
 */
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
			ModScan modScan = new ModScan(mod, namespaces, warnings);
			List<Path> roots = new ArrayList<>(new LinkedHashSet<>(mod.roots()));
			roots.sort(Comparator.comparing(Path::toString));
			for (Path root : roots) {
				if (root == null) {
					continue;
				}
				try {
					if (Files.isDirectory(root)) {
						scanDirectory(modScan, root);
					} else if (Files.isRegularFile(root)) {
						scanArchive(modScan, root);
					}
				} catch (RuntimeException e) {
					warnings.add("Could not scan " + root + " in mod " + mod.modId() + ": " + e.getMessage());
				}
			}
			mods.add(new ModSummary(mod.modId(), mod.modName(), modScan.modNamespaces, modScan.hasEnUs, modScan.hasAnyLang,
				modScan.locales));
		}

		Map<String, NamespaceInventory> inventoryNamespaces = new LinkedHashMap<>();
		for (NamespaceAccumulator accumulator : namespaces.values()) {
			inventoryNamespaces.put(accumulator.namespace, accumulator.toInventory());
		}
		return new LanguageInventory(inventoryNamespaces, mods, warnings);
	}

	private static void scanDirectory(ModScan modScan, Path root) {
		Path assets = root.resolve("assets");
		if (!Files.isDirectory(assets)) {
			return;
		}
		List<Path> namespaceDirs = listChildren(assets, modScan.warnings, modScan.mod.modId());
		for (Path namespaceDir : namespaceDirs) {
			if (!Files.isDirectory(namespaceDir)) {
				continue;
			}
			String namespace = namespaceDir.getFileName().toString();
			Path langDir = namespaceDir.resolve("lang");
			if (!Files.isDirectory(langDir)) {
				continue;
			}
			List<Path> langFiles = listChildren(langDir, modScan.warnings, modScan.mod.modId());
			for (Path langFile : langFiles) {
				String fileName = langFile.getFileName().toString();
				if (!Files.isRegularFile(langFile) || !fileName.endsWith(".json")) {
					continue;
				}
				String locale = LocaleUtil.normalize(fileName.substring(0, fileName.length() - ".json".length()));
				if (!LocaleUtil.isValidLocale(locale)) {
					modScan.warnings.add("Skipped invalid locale file " + langFile + " in mod " + modScan.mod.modId());
					continue;
				}
				try {
					modScan.accept(namespace, locale, JsonSupport.readStringMap(langFile));
				} catch (IOException e) {
					modScan.warnings.add("Could not read " + langFile + " in mod " + modScan.mod.modId() + ": " + e.getMessage());
				}
			}
		}
	}

	private static void scanArchive(ModScan modScan, Path archive) {
		try (ZipFile zip = new ZipFile(archive.toFile())) {
			Enumeration<? extends ZipEntry> entries = zip.entries();
			while (entries.hasMoreElements()) {
				ZipEntry entry = entries.nextElement();
				if (entry.isDirectory()) {
					continue;
				}
				String name = entry.getName();
				if (!name.startsWith("assets/") || !name.endsWith(".json")) {
					continue;
				}
				String[] parts = name.split("/");
				if (parts.length != 4 || !"lang".equals(parts[2])) {
					continue;
				}
				String namespace = parts[1];
				String fileName = parts[3];
				String locale = LocaleUtil.normalize(fileName.substring(0, fileName.length() - ".json".length()));
				if (!LocaleUtil.isValidLocale(locale)) {
					modScan.warnings.add("Skipped invalid locale file " + name + " in " + archive + " (mod " + modScan.mod.modId() + ")");
					continue;
				}
				try (InputStream input = zip.getInputStream(entry)) {
					modScan.accept(namespace, locale, JsonSupport.readStringMap(input, name + " in " + archive));
				} catch (IOException e) {
					modScan.warnings.add("Could not read " + name + " in " + archive + " (mod " + modScan.mod.modId() + "): " + e.getMessage());
				}
			}
		} catch (IOException e) {
			modScan.warnings.add("Could not read " + archive + " in mod " + modScan.mod.modId() + ": " + e.getMessage());
		}
	}

	private static List<Path> listChildren(Path directory, List<String> warnings, String modId) {
		try (Stream<Path> stream = Files.list(directory)) {
			return stream.sorted(Comparator.comparing(path -> path.getFileName().toString())).toList();
		} catch (IOException | RuntimeException e) {
			warnings.add("Could not list " + directory + " in mod " + modId + ": " + e.getMessage());
			return List.of();
		}
	}

	private static final class ModScan {
		private final ModRoot mod;
		private final Map<String, NamespaceAccumulator> namespaces;
		private final List<String> warnings;
		private final TreeSet<String> modNamespaces = new TreeSet<>();
		private final TreeSet<String> locales = new TreeSet<>();
		private boolean hasEnUs;
		private boolean hasAnyLang;

		private ModScan(ModRoot mod, Map<String, NamespaceAccumulator> namespaces, List<String> warnings) {
			this.mod = mod;
			this.namespaces = namespaces;
			this.warnings = warnings;
		}

		private void accept(String namespace, String locale, Map<String, String> entries) {
			NamespaceAccumulator accumulator = namespaces.computeIfAbsent(namespace, NamespaceAccumulator::new);
			accumulator.modNames.putIfAbsent(mod.modId(), mod.modName());
			Map<String, String> language = accumulator.languages.computeIfAbsent(locale, ignored -> new TreeMap<>());
			for (Map.Entry<String, String> entry : entries.entrySet()) {
				language.put(entry.getKey(), entry.getValue());
				accumulator.keyOwners.putIfAbsent(entry.getKey(), mod.modId());
			}
			modNamespaces.add(namespace);
			locales.add(locale);
			hasAnyLang = true;
			if (AutoI18nConstants.SOURCE_LOCALE.equals(locale)) {
				hasEnUs = true;
			}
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
