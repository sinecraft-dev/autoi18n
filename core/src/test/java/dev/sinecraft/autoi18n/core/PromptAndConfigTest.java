package dev.sinecraft.autoi18n.core;

import dev.sinecraft.autoi18n.core.provider.PromptSupport;
import dev.sinecraft.autoi18n.core.provider.ProviderException;
import dev.sinecraft.autoi18n.core.provider.SecretResolver;
import dev.sinecraft.autoi18n.core.provider.SecretRedactor;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;

import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.Map;
import java.util.Set;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

class PromptAndConfigTest {
	@TempDir
	Path temp;

	@Test
	void parsesPlainFencedAndWrappedJsonMappings() throws Exception {
		Set<String> expected = Set.of("a", "b");
		assertEquals(Map.of("a", "甲", "b", "乙"), PromptSupport.parseMapping("{\"a\":\"甲\",\"b\":\"乙\"}", expected));
		String fenced = "Here is the result:\n```json\n{\"a\":\"甲\",\"b\":\"乙\"}\n```\nDone.";
		assertEquals(Map.of("a", "甲", "b", "乙"), PromptSupport.parseMapping(fenced, expected));
		assertEquals(Map.of("a", "甲", "b", "乙"),
			PromptSupport.parseMapping("{\"translations\":{\"a\":\"甲\",\"b\":\"乙\"}}", expected));
		Map<String, String> partial = PromptSupport.parseMapping("{\"a\":\"甲\"}", expected);
		assertEquals(1, partial.size());
		assertFalse(partial.containsKey("b"));
	}

	@Test
	void malformedOrNonStringModelResponsesThrowParseErrors() {
		ProviderException noJson = assertThrows(ProviderException.class,
			() -> PromptSupport.parseMapping("Sorry, I cannot translate this.", Set.of("a")));
		assertEquals("parse_error", noJson.code());
		assertTrue(noJson.retryable());
		ProviderException nested = assertThrows(ProviderException.class,
			() -> PromptSupport.parseMapping("{\"a\":{\"text\":\"甲\"}}", Set.of("a")));
		assertEquals("parse_error", nested.code());
		assertThrows(ProviderException.class, () -> PromptSupport.parseMapping("", Set.of("a")));
	}

	@Test
	void configStoreCreatesDefaultsRoundTripsAndBacksUpBrokenJson() throws IOException {
		Path configFile = temp.resolve("config/autoi18n/config.json");
		ConfigStore.LoadResult created = ConfigStore.load(configFile);
		assertTrue(created.created());
		assertTrue(Files.isRegularFile(configFile));
		assertNotNull(created.config().activeProfile());
		assertEquals("free_auto", created.config().activeProfile().type);
		assertEquals("", created.config().activeProfile().setting("baseUrl"), "endpoints are never hardcoded");
		assertEquals("", created.config().activeProfile().setting("apiKey"), "secrets are never hardcoded");

		AutoI18nConfig config = created.config();
		config.batchSize = 17;
		ProviderProfile openai = config.providers.stream()
			.filter(profile -> "openai_compatible".equals(profile.type)).findFirst().orElseThrow();
		openai.settings.put("baseUrl", "https://example.test/v1");
		openai.settings.put("apiKey", "env:MY_TEST_KEY");
		ConfigStore.save(configFile, config);
		ConfigStore.LoadResult loaded = ConfigStore.load(configFile);
		assertFalse(loaded.created());
		assertEquals(17, loaded.config().batchSize);
		// The target locale always follows the game language now.
		assertEquals("ja_jp", loaded.config().effectiveTargetLocale("JA-JP"));
		ProviderProfile loadedOpenai = loaded.config().providers.stream()
			.filter(profile -> "openai_compatible".equals(profile.type)).findFirst().orElseThrow();
		assertEquals("https://example.test/v1", loadedOpenai.setting("baseUrl"));
		assertEquals("env:MY_TEST_KEY", loadedOpenai.setting("apiKey"));

		Files.writeString(configFile, "{ definitely broken");
		ConfigStore.LoadResult broken = ConfigStore.load(configFile);
		assertNotNull(broken.warning());
		assertTrue(broken.created());
		assertEquals(AutoI18nConfig.defaults().batchSize, broken.config().batchSize);
		try (var stream = Files.list(configFile.getParent())) {
			assertTrue(stream.anyMatch(path -> path.getFileName().toString().contains(".broken-")));
		}
	}

	@Test
	void configNormalizationClampsLimitsAndSelectsExistingProvider() {
		AutoI18nConfig config = new AutoI18nConfig();
		config.batchSize = 5000;
		config.timeoutSeconds = 1;
		config.maxRetries = 99;
		config.retryBackoffMs = -10;
		config.maxConcurrency = 5000;
		config.activeProvider = "missing";
		config.providers = new java.util.ArrayList<>();
		config.providers.add(new ProviderProfile("one", "openai_compatible"));
		config.normalize();
		assertEquals(100, config.batchSize);
		assertEquals(5, config.timeoutSeconds);
		assertEquals(10, config.maxRetries);
		assertEquals(0, config.retryBackoffMs);
		assertEquals(50, config.maxConcurrency);
		assertEquals("one", config.activeProvider);
		assertEquals("one", config.activeProfile().name);
	}

	@Test
	void autoSourceLocaleUsesDetectionPromptAndProviderLocalesHelper() {
		assertTrue(dev.sinecraft.autoi18n.core.provider.ProviderLocales.isAuto("AUTO"));
		assertFalse(dev.sinecraft.autoi18n.core.provider.ProviderLocales.isAuto("en_us"));
		String prompt = PromptSupport.systemPrompt(AutoI18nConstants.AUTO_SOURCE_LOCALE, "zh_cn");
		assertTrue(prompt.contains("Detect the source language"));
		assertTrue(prompt.contains("Simplified Chinese (zh_cn)"));
		assertFalse(prompt.contains("(auto)"));
	}

	@Test
	void secretResolverSupportsEnvReferencesWithoutLeakingValues() {
		assertEquals("plain-secret", assertDoesNotThrowConfig(() -> SecretResolver.resolve("plain-secret")));
		ProviderException missing = assertThrows(ProviderException.class,
			() -> SecretResolver.resolve("env:AUTOI18N_TEST_VARIABLE_THAT_DOES_NOT_EXIST_987654"));
		assertEquals("config_error", missing.code());
		assertTrue(missing.getMessage().contains("AUTOI18N_TEST_VARIABLE_THAT_DOES_NOT_EXIST_987654"));
		assertFalse(missing.getMessage().contains("sk-"));
		assertTrue(SecretResolver.isEnvReference(" env:FOO "));
	}

	@Test
	void errorBodiesAndExceptionsRedactConfiguredSecrets() {
		ProviderProfile profile = new ProviderProfile("openai", "openai_compatible");
		profile.settings.put("apiKey", "sk-super-secret-value-123");
		ProviderException error = ProviderException.http(401,
			"{\"error\":{\"message\":\"Invalid API key sk-super-secret-value-123; Authorization: Bearer abc.def\"}}", profile);
		assertFalse(error.getMessage().contains("sk-super-secret-value-123"));
		assertTrue(error.getMessage().contains("***"));
		assertFalse(error.retryable());
		ProviderException rateLimit = ProviderException.http(429, "{\"message\":\"slow down sk-super-secret-value-123\"}", profile);
		assertTrue(rateLimit.retryable());
		assertFalse(rateLimit.getMessage().contains("sk-super-secret-value-123"));
		assertFalse(SecretRedactor.sanitizeBody("x-api-key=abc123secret", profile).contains("abc123secret"));
	}

	@FunctionalInterface
	private interface ThrowingSupplier<T> {
		T get() throws ProviderException;
	}

	private static <T> T assertDoesNotThrowConfig(ThrowingSupplier<T> supplier) {
		try {
			return supplier.get();
		} catch (ProviderException e) {
			throw new AssertionError(e);
		}
	}
}
