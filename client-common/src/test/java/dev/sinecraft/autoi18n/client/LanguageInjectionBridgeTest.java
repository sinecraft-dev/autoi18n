package dev.sinecraft.autoi18n.client;

import org.junit.jupiter.api.Test;

import java.util.Map;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertSame;

class LanguageInjectionBridgeTest {
	@Test
	void mergesIntoImmutableLanguageMapWithoutMutatingIt() {
		Map<String, String> vanilla = Map.of("mod.key", "Original", "other.key", "Keep");
		Map<String, String> entries = Map.of("mod.key", "Injected", "mod.missing", "Added");

		Map<String, String> merged = LanguageInjectionBridge.mergeInto(vanilla, entries);

		assertEquals("Injected", merged.get("mod.key"));
		assertEquals("Added", merged.get("mod.missing"));
		assertEquals("Keep", merged.get("other.key"));
		assertEquals("Original", vanilla.get("mod.key"));
	}

	@Test
	void returnsOriginalMapWhenNothingIsInjected() {
		Map<String, String> vanilla = Map.of("mod.key", "Original");
		assertSame(vanilla, LanguageInjectionBridge.mergeInto(vanilla, Map.of()));
	}
}
