package dev.sinecraft.autoi18n.client.mc;

import dev.sinecraft.autoi18n.client.ui.ConfigUi;
import dev.sinecraft.autoi18n.client.ui.UiHost;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.GuiGraphicsExtractor;
import net.minecraft.client.gui.screens.Screen;
import net.minecraft.client.input.CharacterEvent;
import net.minecraft.client.input.KeyEvent;
import net.minecraft.client.input.MouseButtonEvent;
import net.minecraft.client.input.MouseButtonInfo;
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
		int[] center = ui.tabCenterForSmoke(index);
		if (center == null) {
			return false;
		}
		// Drive the real 26.4 event path (SDL button 1 = left) so the smoke run verifies click handling.
		return mouseClicked(new MouseButtonEvent(center[0], center[1], new MouseButtonInfo(1, 0)), false);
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
		if (ui.keyPressed(toLogicalKey(event), event.hasControlDown() ? ConfigUi.MODIFIER_CONTROL : 0)) {
			return true;
		}
		return super.keyPressed(event);
	}

	private static int toLogicalKey(KeyEvent event) {
		if (event.isEscape()) {
			return 256;
		}
		if (event.isConfirmation()) {
			return 257;
		}
		if (event.isCycleFocus()) {
			return 258;
		}
		// Minecraft 26.4 delivers SDL/HID usage codes; ConfigUi and UiTextField use the
		// GLFW-style key codes shared with the other Minecraft versions.
		int mapped = switch (event.input()) {
			case 42 -> 259; // backspace
			case 76 -> 261; // delete
			case 80 -> 262; // left
			case 79 -> 263; // right
			case 74 -> 268; // home
			case 77 -> 269; // end
			default -> -1;
		};
		if (mapped >= 0) {
			return mapped;
		}
		int shortcut = event.shortcutKey();
		if (shortcut >= 'a' && shortcut <= 'z') {
			return Character.toUpperCase(shortcut);
		}
		if (shortcut >= 'A' && shortcut <= 'Z') {
			return shortcut;
		}
		return event.input();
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
		// Minecraft 26.4 uses SDL button numbering where the left button is 1; ConfigUi expects 0.
		int logicalButton = event.isLeftMouse() ? 0 : 1;
		if (ui.mouseClicked(event.x(), event.y(), logicalButton)) {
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
