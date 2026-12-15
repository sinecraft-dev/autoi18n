package dev.sinecraft.autoi18n.client.ui;

/**
 * Minimal drawing surface implemented by each Minecraft version adapter. Coordinates are in
 * GUI-scaled pixels; colors are ARGB integers.
 */
public interface UiCanvas {
	int textWidth(String text);

	int lineHeight();

	void fill(int x1, int y1, int x2, int y2, int argb);

	void text(String text, int x, int y, int color, boolean shadow);

	default int drawText(String text, int x, int y, int color, boolean shadow) {
		text(text, x, y, color, shadow);
		return x + textWidth(text);
	}
}
