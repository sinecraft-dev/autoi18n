package dev.sinecraft.autoi18n.core;

import dev.sinecraft.autoi18n.core.provider.BingFreeProvider;
import dev.sinecraft.autoi18n.core.provider.FreeAutoProvider;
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

	private static String bingPage(String ig, String token) {
		return "<html><script>var IG:\"" + ig + "\";</script><div data-iid=\"translator.5023\"></div>"
			+ "<script>var params_AbusePreventionHelper = [1797421730682,\"" + token + "\",3600000];</script></html>";
	}

	@Test
	void bingFreeLoadsTranslatorPageThenTranslates() throws Exception {
		FakeTransport transport = new FakeTransport(request -> {
			if (request.method().equals("GET") && request.uri().toString().endsWith("/translator")) {
				return FakeTransport.json(bingPage("ABCD1234", "tok-1"));
			}
			String body = request.body();
			String text = body.contains("World") ? "世界" : "你好 %s";
			return FakeTransport.json("[{\"translations\":[{\"text\":\"" + text + "\",\"to\":\"zh-Hans\"}]}]");
		});
		ProviderProfile profile = profile("bing_free", "proxy", "http://127.0.0.1:7689");
		BingFreeProvider provider = new BingFreeProvider(profile, context(transport));

		Map<String, String> result = provider.translateBatch(
			List.of(new TranslationItem("a", "Hello %s"), new TranslationItem("b", "World")), "en_us", "zh_cn",
			CancellationToken.none());

		assertEquals(Map.of("a", "你好 %s", "b", "世界"), result);
		assertEquals(3, transport.requests.size());
		var pageRequest = transport.requests.get(0);
		assertEquals("GET", pageRequest.method());
		assertEquals("https://cn.bing.com/translator", pageRequest.uri().toString());
		var translateRequest = transport.requests.get(1);
		assertEquals("POST", translateRequest.method());
		assertTrue(translateRequest.uri().toString().startsWith("https://cn.bing.com/ttranslatev3?"));
		assertEquals("ABCD1234", queryParam(translateRequest.uri().getRawQuery(), "IG"));
		assertEquals("translator.5023", queryParam(translateRequest.uri().getRawQuery(), "IID"));
		assertEquals("http://127.0.0.1:7689", translateRequest.proxy().toString());
		String form = translateRequest.body();
		assertTrue(form.contains("fromLang=en"));
		assertTrue(form.contains("to=zh-Hans"));
		assertTrue(form.contains("token=tok-1"));
		assertTrue(form.contains("key=1797421730682"));
		assertTrue(form.contains("text=Hello"));
		// session is reused for the second text
		assertEquals(1, transport.requests.stream().filter(r -> r.method().equals("GET")).count());
	}

	@Test
	void bingFreeRefreshesSessionAfterUnauthorizedResponse() throws Exception {
		AtomicInteger pageRequests = new AtomicInteger();
		FakeTransport transport = new FakeTransport(request -> {
			if (request.method().equals("GET")) {
				int page = pageRequests.incrementAndGet();
				return FakeTransport.json(bingPage(page == 1 ? "AAAA1111" : "BBBB2222",
					page == 1 ? "tok-old" : "tok-new"));
			}
			if (request.body().contains("token=tok-old")) {
				return FakeTransport.status(401, "{\"error\":{\"code\":\"401\",\"message\":\"token expired\"}}");
			}
			return FakeTransport.json("[{\"translations\":[{\"text\":\"你好\",\"to\":\"zh-Hans\"}]}]");
		});
		BingFreeProvider provider = new BingFreeProvider(profile("bing_free"), context(transport));

		Map<String, String> result = provider.translateBatch(List.of(new TranslationItem("a", "Hello")), "en_us", "zh_cn",
			CancellationToken.none());

		assertEquals(Map.of("a", "你好"), result);
		assertEquals(4, transport.requests.size());
		assertEquals(2, pageRequests.get());
		assertTrue(transport.requests.get(3).body().contains("token=tok-new"));
	}

	@Test
	void providerRateLimitsUseTypeDefaultsAndPerProfileOverrides() {
		assertEquals(1, dev.sinecraft.autoi18n.core.provider.ProviderRateLimits.concurrency(profile("mymemory")));
		assertEquals(2, dev.sinecraft.autoi18n.core.provider.ProviderRateLimits.concurrency(profile("free_auto")));
		assertEquals(8, dev.sinecraft.autoi18n.core.provider.ProviderRateLimits.concurrency(profile("aliyun_mt")));
		assertEquals(2, dev.sinecraft.autoi18n.core.provider.ProviderRateLimits.concurrency(
			profile("aliyun_mt", "concurrency", "2")));
		assertEquals(300L, dev.sinecraft.autoi18n.core.provider.ProviderRateLimits.requestDelayMs(
			profile("free_auto"), 999L));
		assertEquals(500L, dev.sinecraft.autoi18n.core.provider.ProviderRateLimits.requestDelayMs(
			profile("mymemory", "requestDelayMs", "500"), 999L));
		assertEquals(999L, dev.sinecraft.autoi18n.core.provider.ProviderRateLimits.requestDelayMs(
			profile("unknown_type"), 999L));
	}

	@Test
	void freeAutoFallsBackToMyMemoryWhenBingFails() throws Exception {
		FakeTransport transport = new FakeTransport(request -> {
			if (request.uri().toString().contains("cn.bing.com")) {
				return FakeTransport.status(503, "unavailable");
			}
			return FakeTransport.json("{\"responseData\":{\"translatedText\":\"你好\"},\"responseStatus\":200,\"quotaFinished\":false}");
		});
		FreeAutoProvider provider = new FreeAutoProvider(profile("free_auto"), context(transport));
		Map<String, String> result = provider.translateBatch(List.of(new TranslationItem("a", "Hello")),
			"en_us", "zh_cn", CancellationToken.none());
		assertEquals(Map.of("a", "你好"), result);
		assertEquals(2, transport.requests.size());
		assertTrue(transport.requests.get(0).uri().toString().contains("cn.bing.com"));
		assertTrue(transport.requests.get(1).uri().toString().contains("api.mymemory.translated.net"));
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
