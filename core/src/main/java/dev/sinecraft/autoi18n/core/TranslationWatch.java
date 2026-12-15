package dev.sinecraft.autoi18n.core;

import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.Collections;
import java.util.List;
import java.util.stream.Stream;

/**
 * Lightweight fingerprint of the user-editable translation files (cache and override JSON) used to
 * detect external edits and apply them to the running game without restarting.
 */
public final class TranslationWatch {
	private TranslationWatch() {
	}

	public static String fingerprint(AutoI18nPaths paths) {
		if (paths == null) {
			return "";
		}
		List<String> lines = new ArrayList<>();
		collect(paths.cacheDirectory(), "cache", lines);
		collect(paths.overridesDirectory(), "overrides", lines);
		Collections.sort(lines);
		return Hashing.sha256(String.join("\n", lines));
	}

	private static void collect(Path root, String prefix, List<String> lines) {
		if (root == null || !Files.isDirectory(root)) {
			return;
		}
		try (Stream<Path> stream = Files.walk(root)) {
			stream.filter(Files::isRegularFile).forEach(path -> {
				String relative = root.relativize(path).toString().replace('\\', '/');
				if (relative.startsWith(".index/") || relative.startsWith(".failures/")) {
					return;
				}
				try {
					lines.add(prefix + "/" + relative + ":" + Files.size(path) + ":"
						+ Files.getLastModifiedTime(path).toMillis());
				} catch (IOException e) {
					lines.add(prefix + "/" + relative + ":unreadable");
				}
			});
		} catch (IOException ignored) {
			// A concurrently changing directory yields a partial fingerprint; the next tick retries.
		}
	}
}
