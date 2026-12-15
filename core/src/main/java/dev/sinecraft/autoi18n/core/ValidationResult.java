package dev.sinecraft.autoi18n.core;

import java.util.List;

public record ValidationResult(boolean valid, List<String> issues) {
	public ValidationResult {
		issues = List.copyOf(issues);
	}

	public String summary() {
		return String.join("; ", issues);
	}
}
