package dev.sinecraft.autoi18n.core;

import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;

import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.List;
import java.util.Map;
import java.util.zip.ZipEntry;
import java.util.zip.ZipOutputStream;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertTrue;

class LanguageScannerTest {
	@TempDir
	Path temp;

	private void writeLang(Path modRoot, String namespace, String locale, String json) throws IOException {
		Path file = modRoot.resolve("assets").resolve(namespace).resolve("lang").resolve(locale + ".json");
		Files.createDirectories(file.getParent());
		Files.writeString(file, json);
	}

	@Test
	void scansMergesSharedNamespacesAndComputesMissingKeysAndCoverage() throws IOException {
		Path modA = temp.resolve("mods").resolve("a");
		Path modB = temp.resolve("mods").resolve("b");
		Path modC = temp.resolve("mods").resolve("c");
		writeLang(modA, "alpha", "en_us", "{\"a\":\"A\",\"b\":\"B\",\"c\":\"C\"}");
		writeLang(modA, "alpha", "zh_cn", "{\"a\":\"甲\",\"b\":\"\"}");
		writeLang(modB, "beta", "en_us", "{\"x\":\"X\"}");
		writeLang(modB, "beta", "zh_cn", "{\"x\":\"叉\",\"extra\":\"额外\"}");
		writeLang(modC, "alpha", "en_us", "{\"d\":\"D\"}");
		writeLang(modC, "alpha", "ja_jp", "{\"a\":\"ア\"}");

		LanguageInventory inventory = LanguageScanner.scan(List.of(
			new ModRoot("mod_a", "Mod A", List.of(modA)),
			new ModRoot("mod_b", "Mod B", List.of(modB)),
			new ModRoot("mod_c", "Mod C", List.of(modC)),
			new ModRoot("mod_idle", "Idle Mod", List.of(temp.resolve("mods").resolve("idle")))
		));

		NamespaceInventory alpha = inventory.namespace("alpha");
		assertNotNull(alpha);
		assertEquals(java.util.Set.of("mod_a", "mod_c"), alpha.modIds());
		assertEquals(Map.of("a", "A", "b", "B", "c", "C", "d", "D"), alpha.enUs());
		assertEquals("mod_a", alpha.ownerOf("a"));
		assertEquals("mod_c", alpha.ownerOf("d"));
		assertEquals("甲", alpha.language("zh_cn").get("a"));
		assertEquals(2, alpha.language("zh_cn").size());
		assertEquals("", alpha.language("zh_cn").get("b"));
		assertEquals(List.of("b", "c", "d"), alpha.missingKeys("zh_cn"));
		CoverageStats zh = alpha.stats("zh_cn");
		assertEquals(4, zh.enUsKeys());
		assertEquals(1, zh.translatedKeys());
		assertEquals(3, zh.missingKeys());
		assertEquals(0.25, zh.coverage(), 0.0001);
		assertTrue(alpha.locales().contains("ja_jp"));
		assertEquals(List.of("b", "c", "d"), alpha.missingKeys("ja_jp"));

		CoverageStats betaStats = inventory.namespace("beta").stats("zh_cn");
		assertEquals(1, betaStats.enUsKeys());
		assertEquals(1, betaStats.translatedKeys());
		assertEquals(1, betaStats.extraTargetKeys());
		assertEquals(1.0, betaStats.coverage(), 0.0001);

		assertEquals(3, inventory.missingKeyCount("zh_cn"));
		assertEquals(List.of("mod_idle"), inventory.modsWithoutEnUsLang().stream().map(ModSummary::modId).toList());
		ModSummary summaryA = inventory.mods().stream().filter(m -> m.modId().equals("mod_a")).findFirst().orElseThrow();
		assertTrue(summaryA.hasEnUsLang());
		assertEquals(java.util.Set.of("alpha"), summaryA.namespaces());
	}

	@Test
	void ignoresInvalidFilesAndReportsWarnings() throws IOException {
		Path mod = temp.resolve("broken");
		writeLang(mod, "alpha", "en_us", "{not json");
		writeLang(mod, "alpha", "not-a-locale-name-with-too-many-parts", "{}");
		LanguageInventory inventory = LanguageScanner.scan(List.of(new ModRoot("broken", "Broken", List.of(mod))));
		assertTrue(inventory.namespaces().isEmpty());
		assertFalse(inventory.warnings().isEmpty());
		assertEquals(List.of("broken"), inventory.modsWithoutEnUsLang().stream().map(ModSummary::modId).toList());
	}

	@Test
	void scansLangFilesInsideJarArchives() throws IOException {
		Path jar = temp.resolve("jar-mod-1.0.jar");
		try (ZipOutputStream out = new ZipOutputStream(Files.newOutputStream(jar))) {
			out.putNextEntry(new ZipEntry("META-INF/MANIFEST.MF"));
			out.write("Manifest-Version: 1.0\n".getBytes());
			out.closeEntry();
			out.putNextEntry(new ZipEntry("assets/jarmod/lang/en_us.json"));
			out.write("{\"greeting\":\"Hello\",\"chat\":\"Hi %s\"}".getBytes(java.nio.charset.StandardCharsets.UTF_8));
			out.closeEntry();
			out.putNextEntry(new ZipEntry("assets/jarmod/lang/zh_cn.json"));
			out.write("{\"greeting\":\"你好\"}".getBytes(java.nio.charset.StandardCharsets.UTF_8));
			out.closeEntry();
			out.putNextEntry(new ZipEntry("assets/jarmod/textures/icon.png"));
			out.write(new byte[] {1, 2, 3});
			out.closeEntry();
		}

		LanguageInventory inventory = LanguageScanner.scan(List.of(new ModRoot("jarmod", "Jar Mod", List.of(jar))));

		NamespaceInventory namespace = inventory.namespace("jarmod");
		assertNotNull(namespace);
		assertTrue(namespace.hasEnUs());
		assertEquals(Map.of("greeting", "Hello", "chat", "Hi %s"), namespace.enUs());
		assertEquals(Map.of("greeting", "你好"), namespace.language("zh_cn"));
		assertEquals(List.of("chat"), namespace.missingKeys("zh_cn"));
		assertEquals(java.util.Set.of("jarmod"), namespace.modIds());
		assertEquals("jarmod", namespace.ownerOf("chat"));
		ModSummary summary = inventory.mods().stream().filter(m -> m.modId().equals("jarmod")).findFirst().orElseThrow();
		assertTrue(summary.hasEnUsLang());
		assertTrue(inventory.warnings().isEmpty(), () -> "Unexpected warnings: " + inventory.warnings());
	}

	@Test
	void missingOrBlankTargetValuesCountAsMissing() throws IOException {
		Path mod = temp.resolve("blank");
		writeLang(mod, "alpha", "en_us", "{\"a\":\"A\",\"b\":\"B\"}");
		writeLang(mod, "alpha", "zh_cn", "{\"a\":\"\"}");
		LanguageInventory inventory = LanguageScanner.scan(List.of(new ModRoot("blank", "Blank", List.of(mod))));
		assertEquals(List.of("a", "b"), inventory.namespace("alpha").missingKeys("zh_cn"));
		assertEquals(0, inventory.namespace("alpha").stats("zh_cn").translatedKeys());
	}
}
