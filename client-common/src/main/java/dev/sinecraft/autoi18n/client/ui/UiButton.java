package dev.sinecraft.autoi18n.client.ui;

import java.util.function.Supplier;

final class UiButton {
	static final int BG = 0xD91B212B;
	static final int BG_HOVER = 0xE62B3646;
	static final int BG_ACTIVE = 0xE6255C8A;
	static final int BG_DISABLED = 0xB314181E;
	static final int BORDER = 0xFF07090C;
	static final int BORDER_HOVER = 0xFF66E0FF;
	static final int TEXT = 0xFFFFFFFF;
	static final int TEXT_DISABLED = 0xFF77808C;

	final int x;
	final int y;
	final int width;
	final int height;
	private final Supplier<String> label;
	private final Runnable action;
	private final Supplier<String> tooltip;
	boolean active = true;
	boolean highlighted;

	UiButton(int x, int y, int width, int height, Supplier<String> label, Runnable action, Supplier<String> tooltip) {
		this.x = x;
		this.y = y;
		this.width = width;
		this.height = height;
		this.label = label;
		this.action = action;
		this.tooltip = tooltip;
	}

	boolean hovered(int mouseX, int mouseY) {
		return mouseX >= x && mouseX < x + width && mouseY >= y && mouseY < y + height;
	}

	boolean mouseClicked(int mouseX, int mouseY, int button) {
		if (button == 0 && active && hovered(mouseX, mouseY)) {
			action.run();
			return true;
		}
		return false;
	}

	void render(UiCanvas canvas, int mouseX, int mouseY) {
		boolean hover = active && hovered(mouseX, mouseY);
		int background = !active ? BG_DISABLED : hover ? (highlighted ? BG_ACTIVE : BG_HOVER) : (highlighted ? BG_ACTIVE : BG);
		canvas.fill(x, y, x + width, y + height, background);
		int border = hover ? BORDER_HOVER : highlighted ? 0xFF3F8FBF : BORDER;
		canvas.fill(x, y, x + width, y + 1, border);
		canvas.fill(x, y + height - 1, x + width, y + height, border);
		canvas.fill(x, y, x + 1, y + height, border);
		canvas.fill(x + width - 1, y, x + width, y + height, border);
		String text = label.get();
		String shown = UiRender.truncate(canvas, text == null ? "" : text, width - 8);
		int textX = x + (width - canvas.textWidth(shown)) / 2;
		int textY = y + (height - 8) / 2 + 1;
		canvas.text(shown, Math.max(x + 2, textX), textY, active ? TEXT : TEXT_DISABLED, true);
	}

	String tooltipText() {
		return tooltip == null ? "" : tooltip.get();
	}
}
