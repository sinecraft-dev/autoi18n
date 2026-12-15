package dev.sinecraft.autoi18n.core;

import com.google.gson.JsonArray;
import com.google.gson.JsonParser;
import dev.sinecraft.autoi18n.core.provider.BingFreeProvider;
import dev.sinecraft.autoi18n.core.provider.GoogleFreeProvider;
import dev.sinecraft.autoi18n.core.provider.MyMemoryProvider;
import dev.sinecraft.autoi18n.core.provider.ProviderContext;
import dev.sinecraft.autoi18n.core.provider.ProviderException;
import dev.sinecraft.autoi18n.core.provider.TranslationItem;
import org.junit.jupiter.api.Test;

import java.net.URLDecoder;
import java.nio.charset.StandardCharsets;
import java.util.List;
import java.util.Map;
import java.util.concurrent.atomic.AtomicInteger;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

class FreeProviderTest {
	private ProviderProfile profile(String type, String... pairs) {
		ProviderProfile profile = new ProviderProfile("free-profile", type);
		for (int i = 0; i + 1 < pairs.length; i += 2) {
			profile.settings.put(pairs[i], pairs[i + 1]);
		}
		return profile;
	}

	private ProviderContext context(FakeTransport transport) {
		return new ProviderContext(transport, 10, 0);
	}

	private static String queryParam(String rawQuery, String name) {
		if (rawQuery == null) {
			return "";
		}
		for (String part : rawQuery.split("&")) {
			int eq = part.indexOf('=');
			if (eq > 0 && part.substring(0, eq).equals(name)) {
				return URLDecoder.decode(part.substring(eq + 1), StandardCharsets.UTF_8);
			}
		}
		return "";
	}

	@Test
	void googleFreeBatchesShortTextsAndPreservesPlaceholders() throws Exception {
		FakeTransport transport = new FakeTransport(request -> FakeTransport.json(
			"[[[\"你好 %s\\n\",\"Hello %s\\n\"],[\"世界\",\"World\"]],null,\"en\"]"));
		ProviderProfile profile = profile("google_free", "baseUrl", "https://mirror.test/google/",
			"proxy", "http://127.0.0.1:7890");
		GoogleFreeProvider provider = new GoogleFreeProvider(profile, context(transport));

		Map<String, String> result = provider.translateBatch(
			List.of(new TranslationItem("a", "Hello %s"), new TranslationItem("b", "World")), "en_us", "zh_cn",
			CancellationToken.none());

		assertEquals(Map.of("a", "你好 %s", "b", "世界"), result);
		assertEquals(1, transport.requests.size());
		var request = transport.requests.get(0);
		assertTrue(request.uri().toString().startsWith("https://mirror.test/google/translate_a/single?"));
		assertEquals("gtx", queryParam(request.uri().getRawQuery(), "client"));
		assertEquals("en", queryParam(request.uri().getRawQuery(), "sl"));
		assertEquals("zh-CN", queryParam(request.uri().getRawQuery(), "tl"));
		assertEquals("Hello %s\nWorld", queryParam(request.uri().getRawQuery(), "q"));
		assertNotNull(request.proxy());
		assertEquals("http://127.0.0.1:7890", request.proxy().toString());
	}

	@Test
	void googleFreePreservesNewlinesInSingleText() throws Exception {
		FakeTransport transport = new FakeTransport(request -> FakeTransport.json(
			"[[[\"第一行\\n\",\"Line 1\\n\"],[\"第二行\",\"Line 2\"]],null,\"en\"]"));
		GoogleFreeProvider provider = new GoogleFreeProvider(profile("google_free"), context(transport));

		Map<String, String> result = provider.translateBatch(
			List.of(new TranslationItem("a", "Line 1\nLine 2")), "en_us", "zh_cn", CancellationToken.none());

		assertEquals(Map.of("a", "第一行\n第二行"), result);
		assertEquals(1, transport.requests.size());
		assertEquals("https://translate.googleapis.com/translate_a/single?client=gtx&sl=en&tl=zh-CN&dt=t&q=Line%201%0ALine%202",
			transport.requests.get(0).uri().toString());
	}

	@Test
	void googleFreeFallsBackToSingleRequestsWhenLineCountChanges() throws Exception {
		FakeTransport transport = new FakeTransport(request -> {
			String q = queryParam(request.uri().getRawQuery(), "q");
			if (q.contains("\n")) {
				return FakeTransport.json("[[[\"合并\",\"ignored\"]],null,\"en\"]");
			}
			if ("Hello".equals(q)) {
				return FakeTransport.json("[[[\"你好\",\"Hello\"]],null,\"en\"]");
			}
			return FakeTransport.json("[[[\"世界\",\"World\"]],null,\"en\"]");
		});
		GoogleFreeProvider provider = new GoogleFreeProvider(profile("google_free"), context(transport));

		Map<String, String> result = provider.translateBatch(
			List.of(new TranslationItem("a", "Hello"), new TranslationItem("b", "World")), "en_us", "zh_cn",
			CancellationToken.none());

		assertEquals(Map.of("a", "你好", "b", "世界"), result);
		assertEquals(3, transport.requests.size());
	}

	@Test
	void googleFreeRejectsInvalidProxySetting() {
		FakeTransport transport = new FakeTransport("[]");
		ProviderProfile profile = profile("google_free", "proxy", "localhost");
		ProviderException error = assertThrows(ProviderException.class,
			() -> new GoogleFreeProvider(profile, context(transport)).translateBatch(
				List.of(new TranslationItem("a", "Hello")), "en_us", "zh_cn", CancellationToken.none()));
		assertFalse(error.retryable());
		assertTrue(error.getMessage().contains("Proxy"));
		assertTrue(transport.requests.isEmpty());
	}

	@Test
	void bingFreeFetchesTokenThenBatchTranslates() throws Exception {
		FakeTransport transport = new FakeTransport(request -> {
			if (request.uri().toString().endsWith("/translate/auth")) {
				return FakeTransport.json("token-1");
			}
			return FakeTransport.json("""
				[{"translations":[{"text":"你好 %s","to":"zh-Hans"}]},
				 {"translations":[{"text":"世界","to":"zh-Hans"}]}]
				""");
		});
		ProviderProfile profile = profile("bing_free", "proxy", "http://127.0.0.1:7689");
		BingFreeProvider provider = new BingFreeProvider(profile, context(transport));

		Map<String, String> result = provider.translateBatch(
			List.of(new TranslationItem("a", "Hello %s"), new TranslationItem("b", "World")), "en_us", "zh_cn",
			CancellationToken.none());

		assertEquals(Map.of("a", "你好 %s", "b", "世界"), result);
		assertEquals(2, transport.requests.size());
		var tokenRequest = transport.requests.get(0);
		assertEquals("GET", tokenRequest.method());
		assertEquals("https://edge.microsoft.com/translate/auth", tokenRequest.uri().toString());
		var translateRequest = transport.requests.get(1);
		assertEquals("POST", translateRequest.method());
		assertTrue(translateRequest.uri().toString().startsWith("https://api-edge.cognitive.microsofttranslator.com/translate?"));
		assertEquals("3.0", queryParam(translateRequest.uri().getRawQuery(), "api-version"));
		assertEquals("en", queryParam(translateRequest.uri().getRawQuery(), "from"));
		assertEquals("zh-Hans", queryParam(translateRequest.uri().getRawQuery(), "to"));
		assertEquals("Bearer token-1", translateRequest.headers().get("Authorization"));
		assertEquals("http://127.0.0.1:7689", translateRequest.proxy().toString());
		JsonArray body = JsonParser.parseString(translateRequest.body()).getAsJsonArray();
		assertEquals(2, body.size());
		assertEquals("Hello %s", body.get(0).getAsJsonObject().get("Text").getAsString());
		assertEquals("World", body.get(1).getAsJsonObject().get("Text").getAsString());
	}

	@Test
	void bingFreeRefreshesTokenAfterUnauthorizedResponse() throws Exception {
		AtomicInteger tokenRequests = new AtomicInteger();
		FakeTransport transport = new FakeTransport(request -> {
			if (request.uri().toString().endsWith("/translate/auth")) {
				return FakeTransport.json(tokenRequests.incrementAndGet() == 1 ? "token-old" : "token-new");
			}
			String auth = request.headers().getOrDefault("Authorization", "");
			if (auth.equals("Bearer token-old")) {
				return FakeTransport.status(401, "{\"error\":{\"code\":\"401\",\"message\":\"token expired\"}}");
			}
			return FakeTransport.json("[{\"translations\":[{\"text\":\"你好\",\"to\":\"zh-Hans\"}]}]");
		});
		BingFreeProvider provider = new BingFreeProvider(profile("bing_free"), context(transport));

		Map<String, String> result = provider.translateBatch(List.of(new TranslationItem("a", "Hello")), "en_us", "zh_cn",
			CancellationToken.none());

		assertEquals(Map.of("a", "你好"), result);
		assertEquals(4, transport.requests.size());
		assertEquals(2, tokenRequests.get());
		assertEquals("Bearer token-new", transport.requests.get(3).headers().get("Authorization"));
	}

	@Test
	void myMemoryTranslatesPerKeyAndSendsOptionalEmail() throws Exception {
		FakeTransport transport = new FakeTransport(request -> {
			String q = queryParam(request.uri().getRawQuery(), "q");
			String translated = "Hello".equals(q) ? "你好" : "世界";
			return FakeTransport.json("{\"responseData\":{\"translatedText\":\"" + translated
				+ "\"},\"responseStatus\":200,\"quotaFinished\":false}");
		});
		ProviderProfile profile = profile("mymemory", "email", "dev@example.com");
		MyMemoryProvider provider = new MyMemoryProvider(profile, context(transport));

		Map<String, String> result = provider.translateBatch(
			List.of(new TranslationItem("a", "Hello"), new TranslationItem("b", "World")), "en_us", "zh_cn",
			CancellationToken.none());

		assertEquals(Map.of("a", "你好", "b", "世界"), result);
		assertEquals(2, transport.requests.size());
		String query = transport.requests.get(0).uri().getRawQuery();
		assertEquals("en|zh-CN", queryParam(query, "langpair"));
		assertEquals("dev@example.com", queryParam(query, "de"));
		assertTrue(transport.requests.get(0).uri().toString().startsWith("https://api.mymemory.translated.net/get?"));
	}

	@Test
	void myMemoryReportsQuotaExhaustionWithoutRetry() {
		FakeTransport transport = new FakeTransport("""
			{"responseData":{"translatedText":"MYMEMORY WARNING: YOU USED ALL AVAILABLE FREE TRANSLATIONS FOR TODAY"},
			 "responseStatus":403,"quotaFinished":true}
			""");
		MyMemoryProvider provider = new MyMemoryProvider(profile("mymemory"), context(transport));
		ProviderException error = assertThrows(ProviderException.class,
			() -> provider.translateBatch(List.of(new TranslationItem("a", "Hello")), "en_us", "zh_cn",
				CancellationToken.none()));
		assertFalse(error.retryable());
		assertEquals("quota_exceeded", error.code());
	}

	@Test
	void myMemoryRateLimitIsRetryable() {
		FakeTransport transport = new FakeTransport("""
			{"responseData":{"translatedText":""},"responseStatus":429,"responseDetails":"Too many requests"}
			""");
		MyMemoryProvider provider = new MyMemoryProvider(profile("mymemory"), context(transport));
		ProviderException error = assertThrows(ProviderException.class,
			() -> provider.translateBatch(List.of(new TranslationItem("a", "Hello")), "en_us", "zh_cn",
				CancellationToken.none()));
		assertTrue(error.retryable());
	}
}
