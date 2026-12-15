package dev.sinecraft.autoi18n.client;

import dev.sinecraft.autoi18n.core.ModRoot;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;

import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.List;
import java.util.Map;
import java.util.concurrent.atomic.AtomicInteger;
import java.util.function.Consumer;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

class AutoI18nRuntimeTest {
	@TempDir
	static Path gameDirectory;
	private static FakePlatform platform;

	private static FakePlatform runtime() {
		if (platform == null) {
			platform = new FakePlatform(gameDirectory);
			AutoI18nRuntime.initialize(platform);
		}
		return platform;
	}

	private static final class FakePlatform implements ClientPlatform {
		private final Path gameDirectory;
		private final AtomicInteger openedConfigScreens = new AtomicInteger();

		private FakePlatform(Path gameDirectory) {
			this.gameDirectory = gameDirectory;
		}

		@Override
		public Path gameDirectory() {
			return gameDirectory;
		}

		@Override
		public String gameLocale() {
			return "en_us";
		}

		@Override
		public List<ModRoot> scanMods() {
			return List.of();
		}

		@Override
		public boolean isClientReady() {
			return true;
		}

		@Override
		public void requestResourceReload(Consumer<Throwable> completion) {
			completion.accept(null);
		}

		@Override
		public void notifyUser(LocalizedText title, LocalizedText message) {
		}

		@Override
		public void openConfigScreen() {
			openedConfigScreens.incrementAndGet();
		}

		@Override
		public String translate(LocalizedText text) {
			if (text == null) {
				return "";
			}
			return text.isLiteral() ? text.literal() : text.key();
		}

		@Override
		public String languageValue(String key) {
			return null;
		}

		@Override
		public String clipboardGet() {
			return "";
		}

		@Override
		public void clipboardSet(String text) {
		}
	}

	@Test
	void openConfigWaitsForNextClientTick() {
		FakePlatform fake = runtime();

		AutoI18nRuntime.openConfig();
		assertEquals(0, fake.openedConfigScreens.get());

		AutoI18nRuntime.onClientTick();
		assertEquals(1, fake.openedConfigScreens.get());

		AutoI18nRuntime.onClientTick();
		assertEquals(1, fake.openedConfigScreens.get());
	}

	@Test
	void savingOverridesPersistsManualTranslationsAndRemovesEmptyFile() throws IOException {
		runtime();
		Map<String, String> overrides = Map.of("demo.title", "示例标题");
		assertTrue(AutoI18nRuntime.saveOverrides("zh_cn", "demo", overrides));

		Path overrideFile = gameDirectory.resolve("config/autoi18n/overrides/zh_cn/demo.json");
		assertTrue(Files.isRegularFile(overrideFile));
		assertEquals(overrides, AutoI18nRuntime.editorOverrides("zh_cn", "demo"));

		assertTrue(AutoI18nRuntime.saveOverrides("zh_cn", "demo", Map.of()));
		assertFalse(Files.exists(overrideFile));
		assertTrue(AutoI18nRuntime.editorOverrides("zh_cn", "demo").isEmpty());
	}
}
