package dev.sinecraft.autoi18n.client.ui;

final class UiTextField {
	static final int KEY_BACKSPACE = 259;
	static final int KEY_ENTER = 257;
	static final int KEY_TAB = 258;
	static final int KEY_ESCAPE = 256;
	static final int KEY_DELETE = 261;
	static final int KEY_RIGHT = 262;
	static final int KEY_LEFT = 263;
	static final int KEY_HOME = 268;
	static final int KEY_END = 269;
	static final int KEY_A = 65;
	static final int KEY_C = 67;
	static final int KEY_V = 86;
	static final int KEY_X = 88;
	private static final int MOD_CONTROL = 2;

	final int x;
	final int y;
	final int width;
	final int height;
	private final int maxLength;
	private final boolean masked;
	private final String hint;
	private String value = "";
	private int cursor;
	private boolean editable = true;
	private boolean focused;

	UiTextField(int x, int y, int width, int height, int maxLength, boolean masked, String hint) {
		this.x = x;
		this.y = y;
		this.width = width;
		this.height = height;
		this.maxLength = Math.max(1, maxLength);
		this.masked = masked;
		this.hint = hint == null ? "" : hint;
	}

	String getValue() {
		return value;
	}

	void setValue(String newValue) {
		String safe = newValue == null ? "" : newValue;
		if (safe.length() > maxLength) {
			safe = safe.substring(0, maxLength);
		}
		this.value = safe;
		this.cursor = safe.length();
	}

	void setEditable(boolean editable) {
		this.editable = editable;
		if (!editable) {
			this.focused = false;
		}
	}

	boolean editable() {
		return editable;
	}

	boolean focused() {
		return focused;
	}

	void setFocused(boolean focused) {
		this.focused = focused && editable;
		if (this.focused) {
			cursor = Math.min(cursor, value.length());
		}
	}

	boolean hovered(int mouseX, int mouseY) {
		return mouseX >= x && mouseX < x + width && mouseY >= y && mouseY < y + height;
	}

	boolean mouseClicked(int mouseX, int mouseY, int button) {
		if (button == 0 && editable && hovered(mouseX, mouseY)) {
			focused = true;
			cursor = value.length();
			return true;
		}
		return false;
	}

	boolean keyPressed(int keyCode, int modifiers, UiHost host) {
		if (!focused || !editable) {
			return false;
		}
		boolean control = (modifiers & MOD_CONTROL) != 0;
		switch (keyCode) {
			case KEY_LEFT -> {
				if (cursor > 0) {
					cursor--;
				}
				return true;
			}
			case KEY_RIGHT -> {
				if (cursor < value.length()) {
					cursor++;
				}
				return true;
			}
			case KEY_HOME -> {
				cursor = 0;
				return true;
			}
			case KEY_END -> {
				cursor = value.length();
				return true;
			}
			case KEY_BACKSPACE -> {
				if (cursor > 0) {
					value = value.substring(0, cursor - 1) + value.substring(cursor);
					cursor--;
				}
				return true;
			}
			case KEY_DELETE -> {
				if (cursor < value.length()) {
					value = value.substring(0, cursor) + value.substring(cursor + 1);
				}
				return true;
			}
			default -> {
				if (!control) {
					return false;
				}
				if (keyCode == KEY_C) {
					host.clipboardSet(value);
					return true;
				}
				if (keyCode == KEY_X) {
					host.clipboardSet(value);
					value = "";
					cursor = 0;
					return true;
				}
				if (keyCode == KEY_V) {
					String clipboard = host.clipboardGet();
					if (clipboard != null && !clipboard.isEmpty()) {
						insert(clipboard);
					}
					return true;
				}
				if (keyCode == KEY_A) {
					cursor = value.length();
					return true;
				}
				return false;
			}
		}
	}

	boolean charTyped(char c) {
		if (!focused || !editable || Character.isISOControl(c)) {
			return false;
		}
		return insert(String.valueOf(c));
	}

	private boolean insert(String text) {
		StringBuilder filtered = new StringBuilder();
		for (int i = 0; i < text.length() && value.length() + filtered.length() < maxLength; i++) {
			char c = text.charAt(i);
			if (!Character.isISOControl(c)) {
				filtered.append(c);
			}
		}
		if (filtered.isEmpty()) {
			return false;
		}
		value = value.substring(0, cursor) + filtered + value.substring(cursor);
		cursor += filtered.length();
		return true;
	}

	void render(UiCanvas canvas) {
		canvas.fill(x, y, x + width, y + height, 0xE60C1016);
		int border = focused ? 0xFF66E0FF : 0xFF3E4754;
		canvas.fill(x, y, x + width, y + 1, border);
		canvas.fill(x, y + height - 1, x + width, y + height, border);
		canvas.fill(x, y, x + 1, y + height, border);
		canvas.fill(x + width - 1, y, x + width, y + height, border);
		int innerWidth = Math.max(8, width - 10);
		if (value.isEmpty() && !focused) {
			String shownHint = UiRender.truncate(canvas, hint, innerWidth);
			canvas.text(shownHint, x + 5, y + (height - 8) / 2 + 1, 0xFF6C7683, false);
			return;
		}
		String display = masked ? "*".repeat(value.length()) : value;
		int start = 0;
		int end = display.length();
		while (end > cursor && canvas.textWidth(display.substring(start, end)) > innerWidth) {
			end--;
		}
		while (start < cursor && canvas.textWidth(display.substring(start, end)) > innerWidth) {
			start++;
		}
		String visible = display.substring(start, end);
		int textY = y + (height - 8) / 2 + 1;
		canvas.text(visible, x + 5, textY, editable ? 0xFFFFFFFF : 0xFF9AA3AE, false);
		if (focused && (System.currentTimeMillis() / 500L) % 2 == 0) {
			int relativeCursor = Math.max(0, Math.min(cursor - start, visible.length()));
			int caret = x + 5 + canvas.textWidth(visible.substring(0, relativeCursor));
			canvas.fill(caret, y + 3, caret + 1, y + height - 3, 0xFFFFFFFF);
		}
	}
}
