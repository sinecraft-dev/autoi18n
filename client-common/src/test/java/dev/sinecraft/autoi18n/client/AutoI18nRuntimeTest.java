package dev.sinecraft.autoi18n.client;

import dev.sinecraft.autoi18n.core.ModRoot;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;

import java.nio.file.Path;
import java.util.List;
import java.util.concurrent.atomic.AtomicInteger;
import java.util.function.Consumer;

import static org.junit.jupiter.api.Assertions.assertEquals;

class AutoI18nRuntimeTest {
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
	void openConfigWaitsForNextClientTick(@TempDir Path gameDirectory) {
		FakePlatform platform = new FakePlatform(gameDirectory);
		AutoI18nRuntime.initialize(platform);

		AutoI18nRuntime.openConfig();
		assertEquals(0, platform.openedConfigScreens.get());

		AutoI18nRuntime.onClientTick();
		assertEquals(1, platform.openedConfigScreens.get());

		AutoI18nRuntime.onClientTick();
		assertEquals(1, platform.openedConfigScreens.get());
	}
}
