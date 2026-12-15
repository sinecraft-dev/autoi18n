package dev.sinecraft.autoi18n.core;

import com.google.gson.JsonObject;
import org.junit.jupiter.api.Test;

import java.io.IOException;
import java.io.InputStream;
import java.nio.charset.StandardCharsets;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertTrue;

class LanguageResourcesTest {
	private JsonObject load(String locale) throws IOException {
		String path = "assets/autoi18n/lang/" + locale + ".json";
		try (InputStream stream = getClass().getClassLoader().getResourceAsStream(path)) {
			assertNotNull(stream, "Missing language resource " + path);
			return com.google.gson.JsonParser.parseString(new String(stream.readAllBytes(), StandardCharsets.UTF_8))
				.getAsJsonObject();
		}
	}

	@Test
	void englishAndChineseLanguageFilesHaveIdenticalKeysAndMatchingPlaceholders() throws IOException {
		JsonObject en = load("en_us");
		JsonObject zh = load("zh_cn");
		assertEquals(en.keySet(), zh.keySet());
		assertTrue(en.size() > 150, "language files should cover the complete UI");
		for (String key : en.keySet()) {
			String english = en.get(key).getAsString();
			String chinese = zh.get(key).getAsString();
			assertFalse(english.isBlank(), "empty English text: " + key);
			assertFalse(chinese.isBlank(), "empty Chinese text: " + key);
			ValidationResult validation = PlaceholderValidator.validate(english, chinese);
			assertTrue(validation.valid(), "placeholder mismatch for " + key + ": " + validation.summary());
		}
	}
}
