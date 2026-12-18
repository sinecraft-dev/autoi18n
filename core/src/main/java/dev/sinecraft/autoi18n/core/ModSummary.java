package dev.sinecraft.autoi18n.core;

import java.util.Set;
import java.util.TreeSet;

public record ModSummary(String modId, String modName, Set<String> namespaces, boolean hasEnUsLang, boolean hasAnyLang,
		Set<String> locales) {
	public ModSummary {
		namespaces = Set.copyOf(new TreeSet<>(namespaces));
		locales = Set.copyOf(new TreeSet<>(locales == null ? Set.of() : locales));
	}
}
