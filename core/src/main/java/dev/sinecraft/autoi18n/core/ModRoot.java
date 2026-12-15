package dev.sinecraft.autoi18n.core;

import java.nio.file.Path;
import java.util.List;

public record ModRoot(String modId, String modName, List<Path> roots) {
	public ModRoot {
		roots = List.copyOf(roots);
	}
}
