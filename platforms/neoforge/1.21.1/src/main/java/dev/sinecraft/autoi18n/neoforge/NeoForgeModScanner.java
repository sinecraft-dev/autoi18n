package dev.sinecraft.autoi18n.neoforge;

import cpw.mods.jarhandling.SecureJar;
import dev.sinecraft.autoi18n.core.ModRoot;
import net.neoforged.fml.ModList;
import net.neoforged.neoforgespi.language.IModFileInfo;
import net.neoforged.neoforgespi.language.IModInfo;
import net.neoforged.neoforgespi.locating.IModFile;

import java.nio.file.Path;
import java.util.ArrayList;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Set;

/**
 * Collects mod roots from the NeoForge mod list. Both the SecureJar root (a directory or union
 * filesystem that spans the development output folders) and the mod file path (a jar in
 * production) are provided to the language scanner.
 */
public final class NeoForgeModScanner {
	private static final Set<String> BUILTIN_GAME_CONTAINERS = Set.of("minecraft", "neoforge", "fml", "java");

	private NeoForgeModScanner() {
	}

	public static List<ModRoot> scan() {
		List<ModRoot> roots = new ArrayList<>();
		for (IModInfo info : ModList.get().getMods()) {
			String modId = info.getModId();
			if (modId == null || BUILTIN_GAME_CONTAINERS.contains(modId)) {
				continue;
			}
			IModFileInfo fileInfo = info.getOwningFile();
			if (fileInfo == null) {
				continue;
			}
			IModFile file = fileInfo.getFile();
			if (file == null) {
				continue;
			}
			LinkedHashSet<Path> contentRoots = new LinkedHashSet<>();
			try {
				SecureJar jar = file.getSecureJar();
				if (jar != null && jar.getRootPath() != null) {
					contentRoots.add(jar.getRootPath());
				}
			} catch (RuntimeException | LinkageError ignored) {
				// Fall back to the mod file path below.
			}
			if (file.getFilePath() != null) {
				contentRoots.add(file.getFilePath());
			}
			if (!contentRoots.isEmpty()) {
				roots.add(new ModRoot(modId, info.getDisplayName(), new ArrayList<>(contentRoots)));
			}
		}
		return roots;
	}
}
