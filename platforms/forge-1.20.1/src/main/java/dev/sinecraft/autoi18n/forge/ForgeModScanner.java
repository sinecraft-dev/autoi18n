package dev.sinecraft.autoi18n.forge;

import cpw.mods.jarhandling.SecureJar;
import dev.sinecraft.autoi18n.core.ModRoot;
import net.minecraftforge.forgespi.language.IModFileInfo;
import net.minecraftforge.forgespi.language.IModInfo;
import net.minecraftforge.forgespi.locating.IModFile;
import net.minecraftforge.fml.ModList;

import java.nio.file.Path;
import java.util.ArrayList;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Set;

/**
 * Collects mod roots from the Forge 1.20.1 mod list: the SecureJar root (directory/union
 * filesystem) and the mod file path (jar archive in production).
 */
public final class ForgeModScanner {
	private static final Set<String> BUILTIN_GAME_CONTAINERS = Set.of("minecraft", "forge", "fml", "java");

	private ForgeModScanner() {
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
