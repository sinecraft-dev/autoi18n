package dev.sinecraft.autoi18n.core;

import com.google.gson.JsonArray;
import com.google.gson.JsonObject;
import com.google.gson.JsonParser;
import dev.sinecraft.autoi18n.core.provider.AnthropicProvider;
import dev.sinecraft.autoi18n.core.provider.AzureTranslatorProvider;
import dev.sinecraft.autoi18n.core.provider.CustomHttpProvider;
import dev.sinecraft.autoi18n.core.provider.DeepLProvider;
import dev.sinecraft.autoi18n.core.provider.GeminiProvider;
import dev.sinecraft.autoi18n.core.provider.GoogleV2Provider;
import dev.sinecraft.autoi18n.core.provider.LibreTranslateProvider;
import dev.sinecraft.autoi18n.core.provider.OllamaProvider;
import dev.sinecraft.autoi18n.core.provider.OpenAiCompatibleProvider;
import dev.sinecraft.autoi18n.core.provider.ProviderContext;
import dev.sinecraft.autoi18n.core.provider.ProviderException;
import dev.sinecraft.autoi18n.core.provider.TranslationItem;
import org.junit.jupiter.api.Test;

import java.util.List;
import java.util.Map;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

class ProviderHttpTest {
	private ProviderProfile profile(String type, String... pairs) {
		ProviderProfile profile = new ProviderProfile("test-profile", type);
		for (int i = 0; i + 1 < pairs.length; i += 2) {
			profile.settings.put(pairs[i], pairs[i + 1]);
		}
		return profile;
	}

	private ProviderContext context(FakeTransport transport) {
		return new ProviderContext(transport, 10, 0);
	}

	@Test
	void openAiCompatibleBuildsChatCompletionsRequestAndParsesFencedJson() throws Exception {
		FakeTransport transport = new FakeTransport("""
			{"choices":[{"message":{"content":"```json\\n{\\"a\\":\\"你好 %s\\",\\"b\\":\\"世界\\"}\\n```"}}]}
			""");
		ProviderProfile profile = profile("openai_compatible",
			"baseUrl", "https://llm.test/v1/", "model", "test-model", "apiKey", "sk-test-key", "temperature", "0.1",
			"extraBodyJson", "{\"response_format\":{\"type\":\"json_object\"},\"max_tokens\":512}");
		OpenAiCompatibleProvider provider = new OpenAiCompatibleProvider(profile, context(transport));
		Map<String, String> result = provider.translateBatch(
			List.of(new TranslationItem("a", "Hello %s"), new TranslationItem("b", "World")), "en_us", "zh_cn",
			CancellationToken.none());

		assertEquals(Map.of("a", "你好 %s", "b", "世界"), result);
		assertEquals(1, transport.requests.size());
		var request = transport.requests.get(0);
		assertEquals("POST", request.method());
		assertEquals("https://llm.test/v1/chat/completions", request.uri().toString());
		assertEquals("Bearer sk-test-key", request.headers().get("Authorization"));
		JsonObject body = JsonParser.parseString(request.body()).getAsJsonObject();
		assertEquals("test-model", body.get("model").getAsString());
		assertEquals(0.1, body.get("temperature").getAsDouble(), 0.0001);
		assertEquals("json_object", body.getAsJsonObject("response_format").get("type").getAsString());
		assertEquals(512, body.get("max_tokens").getAsInt());
		assertEquals(2, body.getAsJsonArray("messages").size());
		String userContent = body.getAsJsonArray("messages").get(1).getAsJsonObject().get("content").getAsString();
		assertTrue(userContent.contains("\"Hello %s\""));
		assertTrue(userContent.contains("zh_cn"));
	}

	@Test
	void openAiHttpErrorsAreRedactedAndNonRetryable401() {
		FakeTransport transport = new FakeTransport(request -> FakeTransport.status(401,
			"{\"error\":{\"message\":\"Incorrect API key provided: sk-secret-value\"}}"));
		ProviderProfile profile = profile("openai_compatible", "baseUrl", "https://llm.test/v1",
			"model", "m", "apiKey", "sk-secret-value");
		ProviderException error = assertThrows(ProviderException.class,
			() -> new OpenAiCompatibleProvider(profile, context(transport)).translateBatch(
				List.of(new TranslationItem("a", "Hello")), "en_us", "zh_cn", CancellationToken.none()));
		assertFalse(error.retryable());
		assertEquals(401, error.httpStatus());
		assertFalse(error.getMessage().contains("sk-secret-value"));
		assertTrue(error.getMessage().contains("***"));
	}

	@Test
	void anthropicMessagesRequestAndParsing() throws Exception {
		FakeTransport transport = new FakeTransport("""
			{"content":[{"type":"text","text":"{\\"a\\":\\"甲\\"}"}]}
			""");
		ProviderProfile profile = profile("anthropic", "baseUrl", "https://anthropic.test/v1/messages",
			"model", "claude-test", "apiKey", "ant-key", "maxTokens", "2048");
		AnthropicProvider provider = new AnthropicProvider(profile, context(transport));
		Map<String, String> result = provider.translateBatch(List.of(new TranslationItem("a", "A")), "en_us", "zh_cn",
			CancellationToken.none());
		assertEquals(Map.of("a", "甲"), result);
		var request = transport.requests.get(0);
		assertEquals("https://anthropic.test/v1/messages", request.uri().toString());
		assertEquals("ant-key", request.headers().get("x-api-key"));
		assertEquals("2023-06-01", request.headers().get("anthropic-version"));
		JsonObject body = JsonParser.parseString(request.body()).getAsJsonObject();
		assertEquals("claude-test", body.get("model").getAsString());
		assertEquals(2048, body.get("max_tokens").getAsInt());
		assertTrue(body.has("system"));
		assertEquals("user", body.getAsJsonArray("messages").get(0).getAsJsonObject().get("role").getAsString());
	}

	@Test
	void geminiBuildsModelGenerateContentUrlAndReadsCandidates() throws Exception {
		FakeTransport transport = new FakeTransport("""
			{"candidates":[{"content":{"parts":[{"text":"{\\"a\\":\\"甲\\"}"}]}}]}
			""");
		ProviderProfile profile = profile("gemini", "baseUrl", "https://gemini.test/v1beta",
			"model", "gemini-test", "apiKey", "gem-key");
		GeminiProvider provider = new GeminiProvider(profile, context(transport));
		Map<String, String> result = provider.translateBatch(List.of(new TranslationItem("a", "A")), "en_us", "zh_cn",
			CancellationToken.none());
		assertEquals(Map.of("a", "甲"), result);
		var request = transport.requests.get(0);
		assertEquals("https://gemini.test/v1beta/models/gemini-test:generateContent", request.uri().toString());
		assertEquals("gem-key", request.headers().get("x-goog-api-key"));
		JsonObject body = JsonParser.parseString(request.body()).getAsJsonObject();
		assertEquals("application/json", body.getAsJsonObject("generationConfig").get("responseMimeType").getAsString());
		assertTrue(body.getAsJsonArray("contents").get(0).getAsJsonObject().getAsJsonArray("parts").get(0)
			.getAsJsonObject().get("text").getAsString().contains("zh_cn"));
	}

	@Test
	void deepLTranslatesArrayInOrderAndMapsLocale() throws Exception {
		FakeTransport transport = new FakeTransport("""
			{"translations":[{"text":"甲"},{"text":"乙"}]}
			""");
		ProviderProfile profile = profile("deepl", "baseUrl", "https://deepl.test/v2/translate", "apiKey", "deepl-key");
		DeepLProvider provider = new DeepLProvider(profile, context(transport));
		Map<String, String> result = provider.translateBatch(
			List.of(new TranslationItem("a", "A"), new TranslationItem("b", "B")), "en_us", "zh_cn",
			CancellationToken.none());
		assertEquals(Map.of("a", "甲", "b", "乙"), result);
		var request = transport.requests.get(0);
		assertEquals("DeepL-Auth-Key deepl-key", request.headers().get("Authorization"));
		JsonObject body = JsonParser.parseString(request.body()).getAsJsonObject();
		assertEquals(2, body.getAsJsonArray("text").size());
		assertEquals("ZH-HANS", body.get("target_lang").getAsString());
		assertEquals("EN", body.get("source_lang").getAsString());
	}

	@Test
	void googleV2UsesHeaderKeyAndParsesTranslations() throws Exception {
		FakeTransport transport = new FakeTransport("""
			{"data":{"translations":[{"translatedText":"甲"},{"translatedText":"乙"}]}}
			""");
		ProviderProfile profile = profile("google_v2", "baseUrl", "https://google.test/language/translate/v2",
			"apiKey", "goog-key");
		GoogleV2Provider provider = new GoogleV2Provider(profile, context(transport));
		Map<String, String> result = provider.translateBatch(
			List.of(new TranslationItem("a", "A"), new TranslationItem("b", "B")), "en_us", "zh_cn",
			CancellationToken.none());
		assertEquals(Map.of("a", "甲", "b", "乙"), result);
		var request = transport.requests.get(0);
		assertEquals("goog-key", request.headers().get("X-Goog-Api-Key"));
		assertFalse(request.uri().toString().contains("goog-key"), "API key must not be placed in the URL");
		JsonObject body = JsonParser.parseString(request.body()).getAsJsonObject();
		assertEquals("zh-CN", body.get("target").getAsString());
		assertEquals("en", body.get("source").getAsString());
		assertEquals(2, body.getAsJsonArray("q").size());
	}

	@Test
	void azureTranslatorBuildsQueryHeadersAndReadsTranslations() throws Exception {
		FakeTransport transport = new FakeTransport("""
			[{"translations":[{"text":"甲","to":"zh-Hans"}]}]
			""");
		ProviderProfile profile = profile("azure_translator", "baseUrl", "https://azure.test",
			"apiKey", "azure-key", "region", "westeurope");
		AzureTranslatorProvider provider = new AzureTranslatorProvider(profile, context(transport));
		Map<String, String> result = provider.translateBatch(List.of(new TranslationItem("a", "A")), "en_us", "zh_cn",
			CancellationToken.none());
		assertEquals(Map.of("a", "甲"), result);
		var request = transport.requests.get(0);
		assertEquals("https://azure.test/translate?api-version=3.0&from=en&to=zh-Hans", request.uri().toString());
		assertEquals("azure-key", request.headers().get("Ocp-Apim-Subscription-Key"));
		assertEquals("westeurope", request.headers().get("Ocp-Apim-Subscription-Region"));
		JsonArray body = JsonParser.parseString(request.body()).getAsJsonArray();
		assertEquals("A", body.get(0).getAsJsonObject().get("Text").getAsString());
	}

	@Test
	void libreTranslateSendsBatchAndHandlesArrayOrSingleText() throws Exception {
		FakeTransport transport = new FakeTransport("""
			{"translatedText":["甲","乙"]}
			""");
		ProviderProfile profile = profile("libretranslate", "baseUrl", "http://libre.test:5000",
			"apiKey", "libre-key");
		LibreTranslateProvider provider = new LibreTranslateProvider(profile, context(transport));
		Map<String, String> result = provider.translateBatch(
			List.of(new TranslationItem("a", "A"), new TranslationItem("b", "B")), "en_us", "zh_cn",
			CancellationToken.none());
		assertEquals(Map.of("a", "甲", "b", "乙"), result);
		var request = transport.requests.get(0);
		assertEquals("http://libre.test:5000/translate", request.uri().toString());
		JsonObject body = JsonParser.parseString(request.body()).getAsJsonObject();
		assertEquals("zh", body.get("target").getAsString());
		assertEquals("libre-key", body.get("api_key").getAsString());
		assertEquals(2, body.getAsJsonArray("q").size());

		FakeTransport single = new FakeTransport("{\"translatedText\":\"甲\"}");
		Map<String, String> singleResult = new LibreTranslateProvider(profile, context(single)).translateBatch(
			List.of(new TranslationItem("a", "A")), "en_us", "zh_cn", CancellationToken.none());
		assertEquals(Map.of("a", "甲"), singleResult);
	}

	@Test
	void ollamaSupportsChatAndGenerateApiStyles() throws Exception {
		FakeTransport chat = new FakeTransport("""
			{"message":{"role":"assistant","content":"{\\"a\\":\\"甲\\"}"}}
			""");
		ProviderProfile profile = profile("ollama", "baseUrl", "http://ollama.test:11434", "model", "qwen-test");
		Map<String, String> chatResult = new OllamaProvider(profile, context(chat)).translateBatch(
			List.of(new TranslationItem("a", "A")), "en_us", "zh_cn", CancellationToken.none());
		assertEquals(Map.of("a", "甲"), chatResult);
		assertEquals("http://ollama.test:11434/api/chat", chat.requests.get(0).uri().toString());
		JsonObject chatBody = JsonParser.parseString(chat.requests.get(0).body()).getAsJsonObject();
		assertFalse(chatBody.get("stream").getAsBoolean());
		assertEquals("json", chatBody.get("format").getAsString());
		assertEquals(2, chatBody.getAsJsonArray("messages").size());

		FakeTransport generate = new FakeTransport("{\"response\":\"{\\\"a\\\":\\\"乙\\\"}\"}");
		ProviderProfile generateProfile = profile("ollama", "baseUrl", "http://ollama.test:11434",
			"model", "qwen-test", "apiPath", "/api/generate");
		Map<String, String> generateResult = new OllamaProvider(generateProfile, context(generate)).translateBatch(
			List.of(new TranslationItem("a", "A")), "en_us", "zh_cn", CancellationToken.none());
		assertEquals(Map.of("a", "乙"), generateResult);
		assertEquals("http://ollama.test:11434/api/generate", generate.requests.get(0).uri().toString());
		JsonObject generateBody = JsonParser.parseString(generate.requests.get(0).body()).getAsJsonObject();
		assertTrue(generateBody.has("prompt"));
		assertFalse(generateBody.has("messages"));
	}

	@Test
	void customHttpSubstitutesPlaceholdersEscapesJsonAndReadsResponsePath() throws Exception {
		FakeTransport transport = new FakeTransport(request -> FakeTransport.json("{\"data\":{\"translations\":[{\"text\":\"你好 \\\"世界\\\"\"}]}}"));
		ProviderProfile profile = profile("custom_http",
			"baseUrl", "https://custom.test/api?text={{text}}&to={{to}}",
			"method", "POST",
			"headersJson", "{\"X-Token\":\"{{apiKey}}\",\"Accept-Language\":\"{{to}}\"}",
			"bodyTemplate", "{\"source\":\"{{from}}\",\"target\":\"{{to}}\",\"q\":\"{{text}}\",\"key\":\"{{apiKey}}\"}",
			"responsePath", "data.translations[0].text",
			"apiKey", "custom-key");
		CustomHttpProvider provider = new CustomHttpProvider(profile, context(transport));
		Map<String, String> result = provider.translateBatch(
			List.of(new TranslationItem("a", "Hello \"World\""), new TranslationItem("b", "B")), "en_us", "zh_cn",
			CancellationToken.none());
		assertEquals("你好 \"世界\"", result.get("a"));
		assertEquals("你好 \"世界\"", result.get("b"));
		assertEquals(2, transport.requests.size(), "custom HTTP templates without {{batchJson}} run once per key");
		var request = transport.requests.get(0);
		assertEquals("POST", request.method());
		assertTrue(request.uri().toString().contains("text=Hello%20%22World%22"));
		assertTrue(request.uri().toString().contains("to=zh_cn"));
		assertEquals("custom-key", request.headers().get("X-Token"));
		assertEquals("zh_cn", request.headers().get("Accept-Language"));
		assertEquals("Bearer custom-key", request.headers().get("Authorization"));
		JsonObject body = JsonParser.parseString(request.body()).getAsJsonObject();
		assertEquals("Hello \"World\"", body.get("q").getAsString());
		assertEquals("en_us", body.get("source").getAsString());
		assertEquals("zh_cn", body.get("target").getAsString());
		assertEquals("custom-key", body.get("key").getAsString());
	}

	@Test
	void autoSourceLocaleOmitsSourceParameterForAutoDetectingProviders() throws Exception {
		AutoI18nConfig config = new AutoI18nConfig();
		assertTrue(config.translateChatMessages, "chat translation is enabled by default");
		String source = AutoI18nConstants.AUTO_SOURCE_LOCALE;

		FakeTransport deepL = new FakeTransport("{\"translations\":[{\"text\":\"甲\"}]}");
		new DeepLProvider(profile("deepl", "baseUrl", "https://deepl.test/v2/translate", "apiKey", "k"), context(deepL))
			.translateBatch(List.of(new TranslationItem("a", "A")), source, "zh_cn", CancellationToken.none());
		JsonObject deepLBody = JsonParser.parseString(deepL.requests.get(0).body()).getAsJsonObject();
		assertFalse(deepLBody.has("source_lang"));
		assertEquals("ZH-HANS", deepLBody.get("target_lang").getAsString());

		FakeTransport google = new FakeTransport("{\"data\":{\"translations\":[{\"translatedText\":\"甲\"}]}}");
		new GoogleV2Provider(profile("google_v2", "baseUrl", "https://google.test/v2", "apiKey", "k"), context(google))
			.translateBatch(List.of(new TranslationItem("a", "A")), source, "zh_cn", CancellationToken.none());
		JsonObject googleBody = JsonParser.parseString(google.requests.get(0).body()).getAsJsonObject();
		assertFalse(googleBody.has("source"));

		FakeTransport azure = new FakeTransport("[{\"translations\":[{\"text\":\"甲\"}]}]");
		new AzureTranslatorProvider(profile("azure_translator", "baseUrl", "https://azure.test", "apiKey", "k"), context(azure))
			.translateBatch(List.of(new TranslationItem("a", "A")), source, "zh_cn", CancellationToken.none());
		assertFalse(azure.requests.get(0).uri().getRawQuery().contains("from="));
	}

	@Test
	void customHttpRequiresATextPlaceholder() {
		FakeTransport transport = new FakeTransport("{\"text\":\"x\"}");
		ProviderProfile profile = profile("custom_http", "baseUrl", "https://custom.test/api",
			"bodyTemplate", "{\"q\":\"fixed\"}", "responsePath", "text");
		ProviderException error = assertThrows(ProviderException.class,
			() -> new CustomHttpProvider(profile, context(transport)).translateBatch(
				List.of(new TranslationItem("a", "A")), "en_us", "zh_cn", CancellationToken.none()));
		assertEquals("config_error", error.code());
		assertTrue(transport.requests.isEmpty());
	}
}
