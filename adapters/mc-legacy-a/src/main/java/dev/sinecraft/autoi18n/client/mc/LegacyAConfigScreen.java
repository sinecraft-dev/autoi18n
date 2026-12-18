package dev.sinecraft.autoi18n.client.mc;

import dev.sinecraft.autoi18n.client.ui.ConfigUi;
import dev.sinecraft.autoi18n.client.ui.UiHost;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.client.gui.screens.Screen;
import net.minecraft.network.chat.Component;

/**
 * Vanilla Screen host for {@link ConfigUi} on Minecraft 1.20.1 and 1.21.1.
 */
public final class LegacyAConfigScreen extends Screen {
	private final Screen parent;
	private final ConfigUi ui;
	private final LegacyACanvas canvas = new LegacyACanvas();

	public LegacyAConfigScreen(Screen parent, UiHost host) {
		super(Component.translatable("autoi18n.config.title"));
		this.parent = parent;
		this.ui = new ConfigUi(host);
		this.ui.setCloseAction(() -> {
			Minecraft client = Minecraft.getInstance();
			if (client != null) {
				client.setScreen(parent);
			}
		});
	}

	public static void open(UiHost host) {
		Minecraft client = Minecraft.getInstance();
		if (client != null) {
			client.setScreen(new LegacyAConfigScreen(client.screen, host));
		}
	}

	public boolean selectTabForSmoke(int index) {
		return ui.selectTabForSmoke(index);
	}

	@Override
	protected void init() {
		ui.resize(width, height);
	}

	@Override
	public void tick() {
		super.tick();
		ui.tick();
	}

	@Override
	public void render(GuiGraphics graphics, int mouseX, int mouseY, float partialTick) {
		canvas.bind(graphics, font);
		ui.render(canvas, mouseX, mouseY);
		super.render(graphics, mouseX, mouseY, partialTick);
	}

	@Override
	public boolean keyPressed(int keyCode, int scanCode, int modifiers) {
		if (ui.keyPressed(keyCode, modifiers)) {
			return true;
		}
		return super.keyPressed(keyCode, scanCode, modifiers);
	}

	@Override
	public boolean charTyped(char codePoint, int modifiers) {
		if (ui.charTyped(codePoint)) {
			return true;
		}
		return super.charTyped(codePoint, modifiers);
	}

	@Override
	public boolean mouseClicked(double mouseX, double mouseY, int button) {
		if (ui.mouseClicked(mouseX, mouseY, button)) {
			return true;
		}
		return super.mouseClicked(mouseX, mouseY, button);
	}

	@Override
	public boolean mouseScrolled(double mouseX, double mouseY, double scrollY) {
		if (ui.mouseScrolled(mouseX, mouseY, scrollY)) {
			return true;
		}
		return super.mouseScrolled(mouseX, mouseY, scrollY);
	}

	@Override
	public void onClose() {
		ui.onClose();
		Minecraft client = Minecraft.getInstance();
		if (client != null) {
			client.setScreen(parent);
		}
	}

	@Override
	public boolean isPauseScreen() {
		return false;
	}
}
