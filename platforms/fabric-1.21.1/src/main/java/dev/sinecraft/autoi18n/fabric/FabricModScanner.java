package dev.sinecraft.autoi18n.fabric;

import dev.sinecraft.autoi18n.core.ModRoot;
import net.fabricmc.loader.api.FabricLoader;
import net.fabricmc.loader.api.ModContainer;
import net.fabricmc.loader.api.metadata.ModMetadata;

import java.nio.file.Path;
import java.util.ArrayList;
import java.util.List;
import java.util.Set;

final class FabricModScanner {
	private static final Set<String> BUILTIN_GAME_CONTAINERS = Set.of("minecraft", "java", "fabricloader");

	private FabricModScanner() {
	}

	static List<ModRoot> scan() {
		List<ModRoot> roots = new ArrayList<>();
		for (ModContainer container : FabricLoader.getInstance().getAllMods()) {
			ModMetadata metadata = container.getMetadata();
			if (BUILTIN_GAME_CONTAINERS.contains(metadata.getId())) {
				continue;
			}
			List<Path> modRoots = new ArrayList<>(container.getRootPaths());
			roots.add(new ModRoot(metadata.getId(), metadata.getName(), modRoots));
		}
		return roots;
	}
}
