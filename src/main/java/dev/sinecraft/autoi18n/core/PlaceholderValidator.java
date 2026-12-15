package dev.sinecraft.autoi18n.core;

import java.util.ArrayList;
import java.util.Collections;
import java.util.List;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

public final class PlaceholderValidator {
	private static final Pattern TOKENS = Pattern.compile(
		"(?<percent>%[A-Za-z0-9_.-]+%)"
			+ "|(?<printf>%%|%(?:\\d+\\$)?[-#+0,(<]*\\d*(?:\\.\\d+)?[A-Za-z])"
			+ "|(?<dollar>\\$\\{[^{}]+\\})"
			+ "|(?<brace>\\{[A-Za-z0-9_.-]+\\})"
			+ "|(?<format>§[0-9a-fk-orx])",
		Pattern.CASE_INSENSITIVE
	);

	private PlaceholderValidator() {
	}

	public static ValidationResult validate(String source, String translation) {
		return validate(source, translation, new ProtectionRules());
	}

	public static ValidationResult validate(String source, String translation, ProtectionRules rules) {
		List<String> issues = new ArrayList<>();
		if (translation == null || translation.isBlank()) {
			issues.add("empty translation");
			return new ValidationResult(false, issues);
		}
		if (source == null) {
			source = "";
		}
		ProtectionRules active = rules == null ? new ProtectionRules() : rules;

		if (active.checkPrintf) {
			compare("printf placeholders", tokens(source, "printf"), tokens(translation, "printf"), issues);
		}
		if (active.checkNewlines) {
			int sourceNewlines = countNewlines(source);
			int targetNewlines = countNewlines(translation);
			if (sourceNewlines != targetNewlines) {
				issues.add("newline count differs: " + sourceNewlines + " -> " + targetNewlines);
			}
		}
		if (active.checkFormattingCodes) {
			compare("formatting codes", tokens(source, "format"), tokens(translation, "format"), issues);
		}
		if (active.checkBracePlaceholders) {
			compare("brace placeholders", tokens(source, "brace"), tokens(translation, "brace"), issues);
		}
		if (active.checkDollarPlaceholders) {
			compare("dollar placeholders", tokens(source, "dollar"), tokens(translation, "dollar"), issues);
		}
		if (active.checkPercentPlaceholders) {
			compare("percent placeholders", tokens(source, "percent"), tokens(translation, "percent"), issues);
		}
		return new ValidationResult(issues.isEmpty(), issues);
	}

	private static void compare(String label, List<String> expected, List<String> actual, List<String> issues) {
		if (!expected.equals(actual)) {
			issues.add(label + " differ: " + expected + " -> " + actual);
		}
	}

	private static List<String> tokens(String text, String group) {
		List<String> result = new ArrayList<>();
		Matcher matcher = TOKENS.matcher(text);
		while (matcher.find()) {
			if (matcher.group(group) != null) {
				result.add(matcher.group(group));
			}
		}
		Collections.sort(result);
		return result;
	}

	private static int countNewlines(String text) {
		int count = 0;
		for (int i = 0; i < text.length(); i++) {
			if (text.charAt(i) == '\n') {
				count++;
			}
		}
		return count;
	}
}
