package dev.sinecraft.autoi18n.core;

import org.junit.jupiter.api.Test;

import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

class PlaceholderValidatorTest {
	@Test
	void acceptsTranslationsThatPreserveAllDefaultProtectedTokens() {
		String source = "§a%s dealt %d damage in %.2f seconds (100%% of %1$s)";
		String translated = "§a%s 在 %.2f 秒内造成了 %d 点伤害（%1$s 的 100%%）";
		assertTrue(PlaceholderValidator.validate(source, translated).valid());
	}

	@Test
	void rejectsChangedPrintfPlaceholders() {
		ValidationResult result = PlaceholderValidator.validate("Dealt %s damage to %d mobs", "对 %s 个生物造成了伤害");
		assertFalse(result.valid());
		assertTrue(result.summary().contains("printf"));
	}

	@Test
	void comparesPlaceholderCountsNotJustPresence() {
		assertFalse(PlaceholderValidator.validate("%s and %s", "%s and %d").valid());
		assertFalse(PlaceholderValidator.validate("%1$s %2$d", "%1$s").valid());
		assertTrue(PlaceholderValidator.validate("%1$s %2$d", "%2$d %1$s").valid());
	}

	@Test
	void rejectsNewlineAndFormattingCodeChanges() {
		ValidationResult newline = PlaceholderValidator.validate("Line 1\nLine 2", "第一行第二行");
		assertFalse(newline.valid());
		assertTrue(newline.summary().contains("newline"));
		assertFalse(PlaceholderValidator.validate("§aGreen §rtext", "§b绿色文本").valid());
		assertTrue(PlaceholderValidator.validate("§aGreen §rtext", "§a绿色§r文本").valid());
	}

	@Test
	void checksBraceDollarAndPercentNamedTokens() {
		assertTrue(PlaceholderValidator.validate("{0} has ${amount} of %item%", "{0} 拥有 %item% 的 ${amount}").valid());
		assertFalse(PlaceholderValidator.validate("{0} has ${amount}", "{1} 拥有 ${amount}").valid());
		assertFalse(PlaceholderValidator.validate("{0} has ${amount}", "{0} 拥有 $amount").valid());
		assertFalse(PlaceholderValidator.validate("Value %item%", "值 %thing%").valid());
	}

	@Test
	void literalPercentSignsAreNotMistakenForPrintf() {
		assertTrue(PlaceholderValidator.validate("100% complete", "100% 完成").valid());
		assertTrue(PlaceholderValidator.validate("Progress: 50% done", "进度：已完成 50%").valid());
	}

	@Test
	void rulesCanBeDisabled() {
		ProtectionRules rules = new ProtectionRules();
		rules.checkPrintf = false;
		assertTrue(PlaceholderValidator.validate("Hello %s", "你好", rules).valid());
		rules.checkNewlines = false;
		assertTrue(PlaceholderValidator.validate("a\nb", "ab", rules).valid());
		assertFalse(PlaceholderValidator.validate("x", "   ").valid());
	}
}
