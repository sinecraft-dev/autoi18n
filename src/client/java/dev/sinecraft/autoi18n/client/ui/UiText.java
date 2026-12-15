package dev.sinecraft.autoi18n.client.ui;

import net.minecraft.network.chat.Component;
import net.minecraft.network.chat.MutableComponent;

import java.util.ArrayList;
import java.util.List;
import java.util.Map;

final class UiText {
	static final int COLOR_WHITE = 0xFFFFFFFF;
	static final int COLOR_GRAY = 0xFFA8B0BC;
	static final int COLOR_DIM = 0xFF7C8490;
	static final int COLOR_CYAN = 0xFF66E0FF;
	static final int COLOR_GREEN = 0xFF7EE787;
	static final int COLOR_YELLOW = 0xFFFFD866;
	static final int COLOR_RED = 0xFFFF7B72;
	static final int COLOR_GOLD = 0xFFFFC857;
	static final int COLOR_PANEL = 0x66000000;
	static final int COLOR_SELECTED = 0x442A8BFF;

	private UiText() {
	}

	static MutableComponent optionLabel(String labelKey, Component value) {
		return Component.translatable(labelKey).append(": ").append(value);
	}

	static MutableComponent onOff(boolean value) {
		return Component.translatable(value ? "autoi18n.option.on" : "autoi18n.option.off");
	}

	static MutableComponent targetMode(boolean fixed) {
		return Component.translatable(fixed ? "autoi18n.option.target_mode.fixed" : "autoi18n.option.target_mode.follow_game");
	}

	static String percent(double ratio) {
		return Math.round(ratio * 100.0) + "%";
	}

	static String modNames(Map<String, String> modNames) {
		List<String> names = new ArrayList<>();
		for (Map.Entry<String, String> entry : modNames.entrySet()) {
			String name = entry.getValue();
			names.add(name == null || name.isBlank() ? entry.getKey() : name);
		}
		return String.join(", ", names);
	}
}
