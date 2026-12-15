package dev.sinecraft.autoi18n.client.mc;

import dev.sinecraft.autoi18n.client.ui.ConfigUi;
import dev.sinecraft.autoi18n.client.ui.UiHost;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.GuiGraphicsExtractor;
import net.minecraft.client.gui.screens.Screen;
import net.minecraft.client.input.CharacterEvent;
import net.minecraft.client.input.KeyEvent;
import net.minecraft.client.input.MouseButtonEvent;
import net.minecraft.network.chat.Component;

/**
 * Vanilla Screen host for {@link ConfigUi} on Minecraft 26.x.
 */
public final class ModernConfigScreen extends Screen {
	private final Screen parent;
	private final ConfigUi ui;
	private final ModernCanvas canvas = new ModernCanvas();

	public ModernConfigScreen(Screen parent, UiHost host) {
		super(Component.translatable("autoi18n.config.title"));
		this.parent = parent;
		this.ui = new ConfigUi(host);
		this.ui.setCloseAction(() -> {
			Minecraft client = Minecraft.getInstance();
			if (client != null) {
				client.gui.setScreen(parent);
			}
		});
	}

	public static void open(UiHost host) {
		Minecraft client = Minecraft.getInstance();
		if (client != null) {
			client.gui.setScreen(new ModernConfigScreen(client.gui.screen(), host));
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
	public void extractRenderState(GuiGraphicsExtractor graphics) {
		canvas.bind(graphics, font);
		ui.render(canvas, graphics.mouseX(), graphics.mouseY());
		super.extractRenderState(graphics);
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
	public void onClose() {
		ui.onClose();
		Minecraft client = Minecraft.getInstance();
		if (client != null) {
			client.gui.setScreen(parent);
		}
	}

	@Override
	public boolean isPauseScreen() {
		return false;
	}
}
