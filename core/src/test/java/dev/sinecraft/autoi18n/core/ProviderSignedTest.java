package dev.sinecraft.autoi18n.core;

import com.google.gson.JsonObject;
import com.google.gson.JsonParser;
import dev.sinecraft.autoi18n.core.provider.AliyunMtProvider;
import dev.sinecraft.autoi18n.core.provider.AwsTranslateProvider;
import dev.sinecraft.autoi18n.core.provider.BaiduProvider;
import dev.sinecraft.autoi18n.core.provider.ProviderContext;
import dev.sinecraft.autoi18n.core.provider.ProviderDescriptor;
import dev.sinecraft.autoi18n.core.provider.ProviderException;
import dev.sinecraft.autoi18n.core.provider.ProviderRegistry;
import dev.sinecraft.autoi18n.core.provider.SigningSupport;
import dev.sinecraft.autoi18n.core.provider.TencentTmtProvider;
import dev.sinecraft.autoi18n.core.provider.TranslationItem;
import dev.sinecraft.autoi18n.core.provider.TranslationProvider;
import dev.sinecraft.autoi18n.core.provider.VolcengineMtProvider;
import dev.sinecraft.autoi18n.core.provider.YoudaoProvider;
import org.junit.jupiter.api.Test;

import java.net.URLDecoder;
import java.nio.charset.StandardCharsets;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.TreeMap;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

class ProviderSignedTest {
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

	private Map<String, String> parseForm(String body) {
		Map<String, String> fields = new LinkedHashMap<>();
		for (String pair : body.split("&")) {
			int equals = pair.indexOf('=');
			if (equals > 0) {
				fields.put(URLDecoder.decode(pair.substring(0, equals), StandardCharsets.UTF_8),
					URLDecoder.decode(pair.substring(equals + 1), StandardCharsets.UTF_8));
			}
		}
		return fields;
	}

	@Test
	void baiduUsesMd5SignatureOverFormFields() throws Exception {
		FakeTransport transport = new FakeTransport("{\"trans_result\":[{\"dst\":\"甲\"}]}");
		ProviderProfile profile = profile("baidu", "baseUrl", "https://baidu.test/api/trans/vip/translate",
			"appId", "app-id", "appSecret", "app-secret");
		Map<String, String> result = new BaiduProvider(profile, context(transport)).translateBatch(
			List.of(new TranslationItem("a", "A")), "en_us", "zh_cn", CancellationToken.none());
		assertEquals(Map.of("a", "甲"), result);
		var request = transport.requests.get(0);
		assertEquals("POST", request.method());
		assertTrue(request.headers().get("Content-Type").contains("application/x-www-form-urlencoded"));
		Map<String, String> form = parseForm(request.body());
		assertEquals("A", form.get("q"));
		assertEquals("app-id", form.get("appid"));
		assertEquals("en", form.get("from"));
		assertEquals("zh", form.get("to"));
		assertEquals(SigningSupport.md5Hex("app-id" + "A" + form.get("salt") + "app-secret"), form.get("sign"));
	}

	@Test
	void youdaoSha256SignatureIncludesTruncatedQuerySaltAndCurtime() throws Exception {
		FakeTransport transport = new FakeTransport("{\"errorCode\":\"0\",\"translation\":[\"甲\"]}");
		ProviderProfile profile = profile("youdao", "baseUrl", "https://youdao.test/api",
			"appId", "yd-app", "appSecret", "yd-secret");
		Map<String, String> result = new YoudaoProvider(profile, context(transport)).translateBatch(
			List.of(new TranslationItem("a", "A")), "en_us", "zh_cn", CancellationToken.none());
		assertEquals(Map.of("a", "甲"), result);
		Map<String, String> form = parseForm(transport.requests.get(0).body());
		assertEquals("yd-app", form.get("appKey"));
		assertEquals("v3", form.get("signType"));
		assertEquals("zh-CHS", form.get("to"));
		String expected = SigningSupport.sha256Hex("yd-app" + YoudaoProvider.truncate("A") + form.get("salt")
			+ form.get("curtime") + "yd-secret");
		assertEquals(expected, form.get("sign"));
		assertEquals("abcdefghij360123456789", YoudaoProvider.truncate("abcdefghijklmnopqrstuvwxyz0123456789"));
		assertEquals("short", YoudaoProvider.truncate("short"));
	}

	@Test
	void tencentTmtUsesTc3SignatureHeadersAndParsesResponse() throws Exception {
		FakeTransport transport = new FakeTransport("{\"Response\":{\"TargetText\":\"甲\",\"RequestId\":\"r-1\"}}");
		ProviderProfile profile = profile("tencent_tmt", "baseUrl", "https://tmt.test",
			"secretId", "sid", "secretKey", "skey", "region", "ap-guangzhou");
		Map<String, String> result = new TencentTmtProvider(profile, context(transport)).translateBatch(
			List.of(new TranslationItem("a", "A")), "en_us", "zh_cn", CancellationToken.none());
		assertEquals(Map.of("a", "甲"), result);
		var request = transport.requests.get(0);
		JsonObject body = JsonParser.parseString(request.body()).getAsJsonObject();
		assertEquals("A", body.get("SourceText").getAsString());
		assertEquals("en", body.get("Source").getAsString());
		assertEquals("zh", body.get("Target").getAsString());
		assertEquals("TextTranslate", request.headers().get("X-TC-Action"));
		assertEquals("2018-03-21", request.headers().get("X-TC-Version"));
		assertEquals("ap-guangzhou", request.headers().get("X-TC-Region"));
		String authorization = request.headers().get("Authorization");
		assertTrue(authorization.startsWith("TC3-HMAC-SHA256 Credential=sid/"));
		assertTrue(authorization.contains("/tmt/tc3_request"));
		assertTrue(authorization.contains("SignedHeaders=content-type;host"));
		String again = TencentTmtProvider.signAuthorization("sid", "skey", "tmt.test", "/",
			body.toString(), "1767225600", "2026-01-01", "ap-guangzhou");
		assertTrue(again.contains("Credential=sid/2026-01-01/tmt/tc3_request"));
		assertFalse(again.contains("skey"));
	}

	@Test
	void tencentVendorErrorIsReportedWithoutRetryingAuthFailures() {
		FakeTransport transport = new FakeTransport("{\"Response\":{\"Error\":{\"Code\":\"AuthFailure.SignatureFailure\",\"Message\":\"bad signature\"}}}");
		ProviderProfile profile = profile("tencent_tmt", "baseUrl", "https://tmt.test",
			"secretId", "sid", "secretKey", "skey");
		ProviderException error = assertThrows(ProviderException.class,
			() -> new TencentTmtProvider(profile, context(transport)).translateBatch(
				List.of(new TranslationItem("a", "A")), "en_us", "zh_cn", CancellationToken.none()));
		assertEquals("vendor_error", error.code());
		assertFalse(error.retryable());
		assertTrue(error.getMessage().contains("AuthFailure.SignatureFailure"));
		assertFalse(error.getMessage().contains("skey"));
	}

	@Test
	void aliyunUsesRpcHmacSha1SignatureAndParsesDataTranslated() throws Exception {
		FakeTransport transport = new FakeTransport("{\"Code\":\"200\",\"Data\":{\"Translated\":\"甲\"}}");
		ProviderProfile profile = profile("aliyun_mt", "baseUrl", "https://mt.test",
			"accessKeyId", "ak-id", "accessKeySecret", "ak-secret", "region", "cn-hangzhou");
		Map<String, String> result = new AliyunMtProvider(profile, context(transport)).translateBatch(
			List.of(new TranslationItem("a", "A")), "en_us", "zh_cn", CancellationToken.none());
		assertEquals(Map.of("a", "甲"), result);
		var request = transport.requests.get(0);
		Map<String, String> form = parseForm(request.body());
		assertEquals("TranslateGeneral", form.get("Action"));
		assertEquals("2018-10-12", form.get("Version"));
		assertEquals("ak-id", form.get("AccessKeyId"));
		assertEquals("A", form.get("SourceText"));
		assertEquals("zh", form.get("TargetLanguage"));
		assertEquals("cn-hangzhou", form.get("RegionId"));
		String signature = form.remove("Signature");
		assertNotNull(signature);
		String expected = AliyunMtProvider.sign("ak-secret", new TreeMap<>(form), "POST");
		assertEquals(expected, signature);
		assertFalse(request.body().contains("ak-secret"));
	}

	@Test
	void volcengineUsesHmacSha256SignatureAndParsesTranslationList() throws Exception {
		FakeTransport transport = new FakeTransport("{\"TranslationList\":[{\"Translation\":\"甲\",\"DetectedSourceLanguage\":\"en\"}]}");
		ProviderProfile profile = profile("volcengine_mt", "baseUrl", "https://translate.volc.test",
			"accessKeyId", "ak-id", "accessKeySecret", "ak-secret", "region", "cn-north-1");
		Map<String, String> result = new VolcengineMtProvider(profile, context(transport)).translateBatch(
			List.of(new TranslationItem("a", "A")), "en_us", "zh_cn", CancellationToken.none());
		assertEquals(Map.of("a", "甲"), result);
		var request = transport.requests.get(0);
		assertEquals("https://translate.volc.test/?Action=TranslateText&Version=2020-06-01", request.uri().toString());
		assertNotNull(request.headers().get("X-Date"));
		assertEquals(64, request.headers().get("X-Content-Sha256").length());
		String authorization = request.headers().get("Authorization");
		assertTrue(authorization.startsWith("HMAC-SHA256 Credential=ak-id/"));
		assertTrue(authorization.contains("/cn-north-1/translate/request"));
		assertFalse(authorization.contains("ak-secret"));
		JsonObject body = JsonParser.parseString(request.body()).getAsJsonObject();
		assertEquals("en", body.get("SourceLanguage").getAsString());
		assertEquals("zh", body.get("TargetLanguage").getAsString());
		assertEquals("A", body.getAsJsonArray("TextList").get(0).getAsString());
	}

	@Test
	void awsTranslateUsesSigV4HeadersAndParsesTranslatedText() throws Exception {
		FakeTransport transport = new FakeTransport("{\"TranslatedText\":\"甲\"}");
		ProviderProfile profile = profile("aws_translate", "baseUrl", "https://translate.us-east-1.amazonaws.com/",
			"region", "us-east-1", "accessKeyId", "AKIDEXAMPLE", "accessKeySecret", "aws-secret",
			"sessionToken", "session-token");
		Map<String, String> result = new AwsTranslateProvider(profile, context(transport)).translateBatch(
			List.of(new TranslationItem("a", "A")), "en_us", "zh_cn", CancellationToken.none());
		assertEquals(Map.of("a", "甲"), result);
		var request = transport.requests.get(0);
		assertEquals("POST", request.method());
		assertEquals("AWSShineFrontendService_20170701.TranslateText", request.headers().get("X-Amz-Target"));
		assertEquals("session-token", request.headers().get("X-Amz-Security-Token"));
		String authorization = request.headers().get("Authorization");
		assertTrue(authorization.startsWith("AWS4-HMAC-SHA256 Credential=AKIDEXAMPLE/"));
		assertTrue(authorization.contains("/us-east-1/translate/aws4_request"));
		assertTrue(authorization.contains("SignedHeaders=content-type;host;x-amz-date;x-amz-security-token;x-amz-target"));
		assertFalse(authorization.contains("aws-secret"));
		JsonObject body = JsonParser.parseString(request.body()).getAsJsonObject();
		assertEquals("A", body.get("Text").getAsString());
		assertEquals("en", body.get("SourceLanguageCode").getAsString());
		assertEquals("zh", body.get("TargetLanguageCode").getAsString());
	}

	@Test
	void builtinRegistryExposesAllProvidersAndSupportsRegistration() throws Exception {
		ProviderRegistry registry = ProviderRegistry.builtin();
		for (String type : List.of("openai_compatible", "free_auto", "google_free", "bing_free", "mymemory", "anthropic", "gemini",
			"deepl", "google_v2", "azure_translator", "aws_translate", "baidu", "youdao", "tencent_tmt", "aliyun_mt",
			"volcengine_mt", "libretranslate", "ollama", "custom_http")) {
			ProviderDescriptor descriptor = registry.descriptor(type);
			assertNotNull(descriptor, type);
			assertEquals(type, descriptor.typeId());
			assertFalse(descriptor.fields().isEmpty());
		}
		ProviderDescriptor custom = new ProviderDescriptor("unit_test_custom", "label", "desc", List.of(),
			(profile, context) -> new TranslationProvider() {
				@Override
				public String typeId() {
					return "unit_test_custom";
				}

				@Override
				public Map<String, String> translateBatch(List<TranslationItem> items, String sourceLocale,
						String targetLocale, CancellationToken cancel) {
					return Map.of();
				}
			});
		registry.register(custom);
		ProviderProfile profile = new ProviderProfile("custom", "unit_test_custom");
		assertEquals("unit_test_custom", registry.create(profile, context(new FakeTransport("{}"))).typeId());
		assertThrows(IllegalArgumentException.class, () -> registry.register(custom));
		ProviderException unknown = assertThrows(ProviderException.class,
			() -> registry.create(new ProviderProfile("bad", "does_not_exist"), context(new FakeTransport("{}"))));
		assertEquals("config_error", unknown.code());
	}
}
