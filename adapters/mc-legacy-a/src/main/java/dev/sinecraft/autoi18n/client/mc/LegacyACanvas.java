package dev.sinecraft.autoi18n.client.mc;

import dev.sinecraft.autoi18n.client.ui.UiCanvas;
import net.minecraft.client.gui.Font;
import net.minecraft.client.gui.GuiGraphics;

/**
 * UiCanvas implementation for the 1.20.x / 1.21.x GuiGraphics pipeline.
 */
public final class LegacyACanvas implements UiCanvas {
	private GuiGraphics graphics;
	private Font font;

	public void bind(GuiGraphics graphics, Font font) {
		this.graphics = graphics;
		this.font = font;
	}

	@Override
	public int textWidth(String text) {
		return font.width(text);
	}

	@Override
	public int lineHeight() {
		return font.lineHeight;
	}

	@Override
	public void fill(int x1, int y1, int x2, int y2, int argb) {
		graphics.fill(x1, y1, x2, y2, argb);
	}

	@Override
	public void text(String text, int x, int y, int color, boolean shadow) {
		graphics.drawString(font, text, x, y, color, shadow);
	}
}
