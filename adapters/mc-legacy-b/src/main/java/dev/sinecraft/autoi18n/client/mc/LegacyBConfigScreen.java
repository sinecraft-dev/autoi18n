package dev.sinecraft.autoi18n.client.mc;

import dev.sinecraft.autoi18n.client.ui.ConfigUi;
import dev.sinecraft.autoi18n.client.ui.UiHost;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.client.gui.screens.Screen;
import net.minecraft.client.input.CharacterEvent;
import net.minecraft.client.input.KeyEvent;
import net.minecraft.client.input.MouseButtonEvent;
import net.minecraft.network.chat.Component;

/**
 * Vanilla Screen host for {@link ConfigUi} on Minecraft 1.21.11.
 */
public final class LegacyBConfigScreen extends Screen {
	private final Screen parent;
	private final ConfigUi ui;
	private final LegacyBCanvas canvas = new LegacyBCanvas();

	public LegacyBConfigScreen(Screen parent, UiHost host) {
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
			client.setScreen(new LegacyBConfigScreen(client.screen, host));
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
	public boolean keyPressed(KeyEvent event) {
		if (ui.keyPressed(event.key(), event.modifiers())) {
			return true;
		}
		return super.keyPressed(event);
	}

	@Override
	public boolean charTyped(CharacterEvent event) {
		if (ui.charTyped((char) event.codepoint())) {
			return true;
		}
		return super.charTyped(event);
	}

	@Override
	public boolean mouseClicked(MouseButtonEvent event, boolean doubleClick) {
		if (ui.mouseClicked(event.x(), event.y(), event.button())) {
			return true;
		}
		return super.mouseClicked(event, doubleClick);
	}

	@Override
	public boolean mouseScrolled(double mouseX, double mouseY, double scrollX, double scrollY) {
		if (ui.mouseScrolled(mouseX, mouseY, scrollY)) {
			return true;
		}
		return super.mouseScrolled(mouseX, mouseY, scrollX, scrollY);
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
