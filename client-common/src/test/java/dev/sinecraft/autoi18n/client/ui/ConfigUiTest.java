package dev.sinecraft.autoi18n.client.ui;

import dev.sinecraft.autoi18n.client.LocalizedText;
import org.junit.jupiter.api.Test;

import java.util.concurrent.atomic.AtomicBoolean;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;

class ConfigUiTest {
	private static final class FakeCanvas implements UiCanvas {
		@Override
		public int textWidth(String text) {
			return text == null ? 0 : text.length() * 6;
		}

		@Override
		public int lineHeight() {
			return 9;
		}

		@Override
		public void fill(int x1, int y1, int x2, int y2, int argb) {
		}

		@Override
		public void text(String text, int x, int y, int color, boolean shadow) {
		}
	}

	private static final class FakeHost implements UiHost {
		private String clipboard = "";

		@Override
		public String clipboardGet() {
			return clipboard;
		}

		@Override
		public void clipboardSet(String text) {
			this.clipboard = text;
		}

		@Override
		public String translate(LocalizedText text) {
			if (text == null) {
				return "";
			}
			if (text.isLiteral()) {
				return text.literal();
			}
			StringBuilder builder = new StringBuilder("autoi18n.test.").append(text.key());
			for (Object arg : text.copyArgs()) {
				builder.append('|').append(arg instanceof LocalizedText nested ? translate(nested) : String.valueOf(arg));
			}
			return builder.toString();
		}
	}

	@Test
	void rendersAllFourTabsAndClosesThroughDoneButton() {
		FakeCanvas canvas = new FakeCanvas();
		ConfigUi ui = new ConfigUi(new FakeHost());
		AtomicBoolean closed = new AtomicBoolean();
		ui.setCloseAction(() -> closed.set(true));
		ui.resize(800, 500);
		ui.render(canvas, 0, 0);
		assertEquals(ConfigUi.Tab.GENERAL, ui.tab());

		assertTrue(ui.selectTabForSmoke(1));
		assertEquals(ConfigUi.Tab.PROVIDERS, ui.tab());
		ui.render(canvas, 300, 200);
		assertTrue(ui.selectTabForSmoke(2));
		assertEquals(ConfigUi.Tab.NAMESPACES, ui.tab());
		ui.render(canvas, 300, 200);
		assertTrue(ui.selectTabForSmoke(3));
		assertEquals(ConfigUi.Tab.REPORT, ui.tab());
		ui.render(canvas, 300, 200);

		ui.tick();
		ui.render(canvas, 600, 480);
		assertTrue(ui.mouseClicked(600, 480, 0));
		assertTrue(closed.get());
	}

	@Test
	void generalTabScrollsWhenWindowIsShort() {
		FakeCanvas canvas = new FakeCanvas();
		ConfigUi ui = new ConfigUi(new FakeHost());
		ui.resize(495, 256);
		ui.render(canvas, 0, 0);
		assertTrue(ui.generalScrollMax() > 0);
		assertEquals(0, ui.generalScrollTop());

		assertTrue(ui.mouseScrolled(100, 100, -1));
		ui.render(canvas, 100, 100);
		assertEquals(1, ui.generalScrollTop());
		for (int i = 0; i < 20; i++) {
			ui.mouseScrolled(100, 100, -1);
		}
		ui.render(canvas, 100, 100);
		assertEquals(ui.generalScrollMax(), ui.generalScrollTop());
		for (int i = 0; i < 20; i++) {
			ui.mouseScrolled(100, 100, 1);
		}
		ui.render(canvas, 100, 100);
		assertEquals(0, ui.generalScrollTop());
	}

	@Test
	void providerListScrollsWithMouseWheelInsteadOfPaging() {
		dev.sinecraft.autoi18n.core.AutoI18nConfig previous = dev.sinecraft.autoi18n.client.AutoI18nRuntime.configCopy();
		try {
			dev.sinecraft.autoi18n.core.AutoI18nConfig config = dev.sinecraft.autoi18n.core.AutoI18nConfig.defaults();
			config.providers.clear();
			for (int i = 0; i < 8; i++) {
				config.providers.add(new dev.sinecraft.autoi18n.core.ProviderProfile("p" + i, "openai_compatible"));
			}
			config.activeProvider = "p0";
			dev.sinecraft.autoi18n.client.AutoI18nRuntime.applyConfig(config, false);

			FakeCanvas canvas = new FakeCanvas();
			ConfigUi ui = new ConfigUi(new FakeHost());
			ui.resize(495, 256);
			assertTrue(ui.selectTabForSmoke(1));
			ui.render(canvas, 100, 80);
			assertTrue(ui.providerScrollMax() > 0);
			assertEquals(0, ui.providerScrollTop());

			// scrolling inside the list moves it without snapping back to the selected profile
			assertTrue(ui.mouseScrolled(20, 80, -1));
			ui.render(canvas, 20, 80);
			assertEquals(1, ui.providerScrollTop());
			for (int i = 0; i < 10; i++) {
				assertTrue(ui.mouseScrolled(20, 80, -1));
			}
			ui.render(canvas, 20, 80);
			assertEquals(ui.providerScrollMax(), ui.providerScrollTop());
			for (int i = 0; i < 10; i++) {
				assertTrue(ui.mouseScrolled(20, 80, 1));
			}
			ui.render(canvas, 20, 80);
			assertEquals(0, ui.providerScrollTop());

			// wheel outside the list is ignored
			assertTrue(!ui.mouseScrolled(300, 80, -1));
			assertEquals(0, ui.providerScrollTop());
		} finally {
			dev.sinecraft.autoi18n.client.AutoI18nRuntime.applyConfig(previous, false);
		}
	}

	@Test
	void tabButtonsSwitchTabsOnClick() {
		FakeCanvas canvas = new FakeCanvas();
		ConfigUi ui = new ConfigUi(new FakeHost());
		ui.resize(800, 500);
		ui.render(canvas, 0, 0);
		int left = 20;
		int tabWidth = (760 - 4 * 3) / 4;
		assertTrue(ui.mouseClicked(left + tabWidth + 4 + tabWidth / 2, 34, 0));
		assertEquals(ConfigUi.Tab.PROVIDERS, ui.tab());
		ui.render(canvas, 0, 0);

		assertTrue(ui.mouseClicked(left + (tabWidth + 4) * 2 + tabWidth / 2, 34, 0));
		assertEquals(ConfigUi.Tab.NAMESPACES, ui.tab());
		ui.render(canvas, 0, 0);

		assertTrue(ui.mouseClicked(left + (tabWidth + 4) * 3 + tabWidth / 2, 34, 0));
		assertEquals(ConfigUi.Tab.REPORT, ui.tab());
		ui.render(canvas, 0, 0);
	}
}
