package dev.sinecraft.autoi18n.core.provider;

import dev.sinecraft.autoi18n.core.ProviderProfile;
import dev.sinecraft.autoi18n.core.provider.ProviderDescriptor.FieldSpec;

import java.util.ArrayList;
import java.util.Collections;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

public final class ProviderRegistry {
	private static final ProviderRegistry BUILTIN = createBuiltin();

	private final Map<String, ProviderDescriptor> descriptors = new LinkedHashMap<>();

	public static ProviderRegistry builtin() {
		return BUILTIN;
	}

	public synchronized void register(ProviderDescriptor descriptor) {
		if (descriptor == null || descriptor.typeId() == null || descriptor.typeId().isBlank()) {
			throw new IllegalArgumentException("Provider descriptor and typeId are required");
		}
		if (descriptors.containsKey(descriptor.typeId())) {
			throw new IllegalArgumentException("Provider type already registered: " + descriptor.typeId());
		}
		List<FieldSpec> fields = new ArrayList<>(descriptor.fields());
		if (fields.stream().noneMatch(field -> "concurrency".equals(field.key()))) {
			fields.add(new FieldSpec("concurrency", "autoi18n.field.concurrency", false, false,
				"autoi18n.hint.concurrency"));
		}
		if (fields.stream().noneMatch(field -> "requestDelayMs".equals(field.key()))) {
			fields.add(new FieldSpec("requestDelayMs", "autoi18n.field.request_delay_ms", false, false,
				"autoi18n.hint.provider_request_delay"));
		}
		ProviderDescriptor withRateLimits = new ProviderDescriptor(descriptor.typeId(), descriptor.labelKey(),
			descriptor.descriptionKey(), fields, descriptor.factory());
		descriptors.put(descriptor.typeId(), withRateLimits);
	}

	public synchronized ProviderDescriptor descriptor(String typeId) {
		return descriptors.get(typeId);
	}

	public synchronized List<ProviderDescriptor> descriptors() {
		return Collections.unmodifiableList(new ArrayList<>(descriptors.values()));
	}

	public TranslationProvider create(ProviderProfile profile, ProviderContext context) throws ProviderException {
		if (profile == null) {
			throw ProviderException.config("No provider profile is selected");
		}
		ProviderDescriptor descriptor = descriptor(profile.type);
		if (descriptor == null) {
			throw ProviderException.config("Unknown provider type '" + profile.type + "' for profile '" + profile.name + "'");
		}
		validateProfile(profile, descriptor);
		TranslationProvider provider = descriptor.factory().create(profile.copy(), context);
		if (provider == null) {
			throw ProviderException.config("Provider factory returned no provider for type '" + profile.type + "'");
		}
		return provider;
	}

	private static void validateProfile(ProviderProfile profile, ProviderDescriptor descriptor) throws ProviderException {
		for (ProviderDescriptor.FieldSpec field : descriptor.fields()) {
			String raw = profile.setting(field.key()).trim();
			if (raw.isEmpty()) {
				if (field.required()) {
					throw ProviderException.config("Provider '" + profile.name + "' (" + profile.type
						+ ") is missing required setting '" + field.key() + "'");
				}
				continue;
			}
			if (SecretResolver.isEnvReference(raw)) {
				// Resolve now so a missing environment variable fails before any request is sent.
				SecretResolver.resolve(raw);
			}
		}
	}

	private static ProviderRegistry createBuiltin() {
		ProviderRegistry registry = new ProviderRegistry();
		FieldSpec baseUrl = new FieldSpec("baseUrl", "autoi18n.field.base_url", false, true, "autoi18n.hint.base_url");
		FieldSpec model = new FieldSpec("model", "autoi18n.field.model", false, true, "autoi18n.hint.model");
		FieldSpec apiKeyOptional = new FieldSpec("apiKey", "autoi18n.field.api_key", true, false, "autoi18n.hint.api_key_optional");
		FieldSpec apiKeyRequired = new FieldSpec("apiKey", "autoi18n.field.api_key", true, true, "autoi18n.hint.api_key_required");
		FieldSpec regionOptional = new FieldSpec("region", "autoi18n.field.region", false, false, "autoi18n.hint.region_optional");
		FieldSpec regionRequired = new FieldSpec("region", "autoi18n.field.region", false, true, "autoi18n.hint.region_required");

		registry.register(new ProviderDescriptor("openai_compatible",
			"autoi18n.provider.type.openai_compatible", "autoi18n.provider.type.openai_compatible.desc",
			List.of(baseUrl, model, apiKeyOptional,
				new FieldSpec("temperature", "autoi18n.field.temperature", false, false, "autoi18n.hint.temperature"),
				new FieldSpec("extraBodyJson", "autoi18n.field.extra_body", false, false, "autoi18n.hint.extra_body")),
			OpenAiCompatibleProvider::new));
		FieldSpec proxyOptional = new FieldSpec("proxy", "autoi18n.field.proxy", false, false, "autoi18n.hint.proxy");
		registry.register(new ProviderDescriptor("google_free",
			"autoi18n.provider.type.google_free", "autoi18n.provider.type.google_free.desc",
			List.of(new FieldSpec("baseUrl", "autoi18n.field.base_url", false, false, "autoi18n.hint.google_free_base_url"),
				proxyOptional),
			GoogleFreeProvider::new));
		registry.register(new ProviderDescriptor("free_auto",
			"autoi18n.provider.type.free_auto", "autoi18n.provider.type.free_auto.desc",
			List.of(new FieldSpec("email", "autoi18n.field.email", false, false, "autoi18n.hint.mymemory_email"),
				proxyOptional),
			FreeAutoProvider::new));
		registry.register(new ProviderDescriptor("bing_free",
			"autoi18n.provider.type.bing_free", "autoi18n.provider.type.bing_free.desc",
			List.of(new FieldSpec("baseUrl", "autoi18n.field.base_url", false, false, "autoi18n.hint.bing_free_base_url"),
				proxyOptional),
			BingFreeProvider::new));
		registry.register(new ProviderDescriptor("mymemory",
			"autoi18n.provider.type.mymemory", "autoi18n.provider.type.mymemory.desc",
			List.of(new FieldSpec("baseUrl", "autoi18n.field.base_url", false, false, "autoi18n.hint.mymemory_base_url"),
				new FieldSpec("email", "autoi18n.field.email", false, false, "autoi18n.hint.mymemory_email"),
				proxyOptional),
			MyMemoryProvider::new));
		registry.register(new ProviderDescriptor("anthropic",
			"autoi18n.provider.type.anthropic", "autoi18n.provider.type.anthropic.desc",
			List.of(baseUrl, model, apiKeyRequired,
				new FieldSpec("apiVersion", "autoi18n.field.api_version", false, false, "autoi18n.hint.api_version"),
				new FieldSpec("maxTokens", "autoi18n.field.max_tokens", false, false, "autoi18n.hint.max_tokens"),
				new FieldSpec("temperature", "autoi18n.field.temperature", false, false, "autoi18n.hint.temperature")),
			AnthropicProvider::new));
		registry.register(new ProviderDescriptor("gemini",
			"autoi18n.provider.type.gemini", "autoi18n.provider.type.gemini.desc",
			List.of(baseUrl, model, apiKeyRequired,
				new FieldSpec("temperature", "autoi18n.field.temperature", false, false, "autoi18n.hint.temperature")),
			GeminiProvider::new));
		registry.register(new ProviderDescriptor("deepl",
			"autoi18n.provider.type.deepl", "autoi18n.provider.type.deepl.desc",
			List.of(baseUrl, apiKeyRequired), DeepLProvider::new));
		registry.register(new ProviderDescriptor("google_v2",
			"autoi18n.provider.type.google_v2", "autoi18n.provider.type.google_v2.desc",
			List.of(baseUrl, apiKeyRequired), GoogleV2Provider::new));
		registry.register(new ProviderDescriptor("azure_translator",
			"autoi18n.provider.type.azure_translator", "autoi18n.provider.type.azure_translator.desc",
			List.of(baseUrl, apiKeyRequired, regionOptional), AzureTranslatorProvider::new));
		registry.register(new ProviderDescriptor("aws_translate",
			"autoi18n.provider.type.aws_translate", "autoi18n.provider.type.aws_translate.desc",
			List.of(baseUrl, regionRequired,
				new FieldSpec("accessKeyId", "autoi18n.field.access_key_id", false, true, "autoi18n.hint.access_key_id"),
				new FieldSpec("accessKeySecret", "autoi18n.field.access_key_secret", true, true, "autoi18n.hint.secret_env"),
				new FieldSpec("sessionToken", "autoi18n.field.session_token", true, false, "autoi18n.hint.secret_env")),
			AwsTranslateProvider::new));
		registry.register(new ProviderDescriptor("baidu",
			"autoi18n.provider.type.baidu", "autoi18n.provider.type.baidu.desc",
			List.of(baseUrl,
				new FieldSpec("appId", "autoi18n.field.app_id", false, true, "autoi18n.hint.app_id"),
				new FieldSpec("appSecret", "autoi18n.field.app_secret", true, true, "autoi18n.hint.secret_env")),
			BaiduProvider::new));
		registry.register(new ProviderDescriptor("youdao",
			"autoi18n.provider.type.youdao", "autoi18n.provider.type.youdao.desc",
			List.of(baseUrl,
				new FieldSpec("appId", "autoi18n.field.app_id", false, true, "autoi18n.hint.app_id"),
				new FieldSpec("appSecret", "autoi18n.field.app_secret", true, true, "autoi18n.hint.secret_env")),
			YoudaoProvider::new));
		registry.register(new ProviderDescriptor("tencent_tmt",
			"autoi18n.provider.type.tencent_tmt", "autoi18n.provider.type.tencent_tmt.desc",
			List.of(baseUrl,
				new FieldSpec("secretId", "autoi18n.field.secret_id", false, true, "autoi18n.hint.secret_id"),
				new FieldSpec("secretKey", "autoi18n.field.secret_key", true, true, "autoi18n.hint.secret_env"),
				regionOptional),
			TencentTmtProvider::new));
		registry.register(new ProviderDescriptor("aliyun_mt",
			"autoi18n.provider.type.aliyun_mt", "autoi18n.provider.type.aliyun_mt.desc",
			List.of(baseUrl,
				new FieldSpec("accessKeyId", "autoi18n.field.access_key_id", false, true, "autoi18n.hint.access_key_id"),
				new FieldSpec("accessKeySecret", "autoi18n.field.access_key_secret", true, true, "autoi18n.hint.secret_env"),
				regionOptional),
			AliyunMtProvider::new));
		registry.register(new ProviderDescriptor("volcengine_mt",
			"autoi18n.provider.type.volcengine_mt", "autoi18n.provider.type.volcengine_mt.desc",
			List.of(baseUrl,
				new FieldSpec("accessKeyId", "autoi18n.field.access_key_id", false, true, "autoi18n.hint.access_key_id"),
				new FieldSpec("accessKeySecret", "autoi18n.field.access_key_secret", true, true, "autoi18n.hint.secret_env"),
				regionRequired),
			VolcengineMtProvider::new));
		registry.register(new ProviderDescriptor("libretranslate",
			"autoi18n.provider.type.libretranslate", "autoi18n.provider.type.libretranslate.desc",
			List.of(baseUrl, apiKeyOptional), LibreTranslateProvider::new));
		registry.register(new ProviderDescriptor("ollama",
			"autoi18n.provider.type.ollama", "autoi18n.provider.type.ollama.desc",
			List.of(baseUrl, model, apiKeyOptional,
				new FieldSpec("apiPath", "autoi18n.field.api_path", false, false, "autoi18n.hint.api_path")),
			OllamaProvider::new));
		registry.register(new ProviderDescriptor("custom_http",
			"autoi18n.provider.type.custom_http", "autoi18n.provider.type.custom_http.desc",
			List.of(baseUrl,
				new FieldSpec("method", "autoi18n.field.http_method", false, false, "autoi18n.hint.http_method"),
				new FieldSpec("headersJson", "autoi18n.field.headers_json", false, false, "autoi18n.hint.headers_json"),
				new FieldSpec("bodyTemplate", "autoi18n.field.body_template", false, false, "autoi18n.hint.body_template"),
				new FieldSpec("responsePath", "autoi18n.field.response_path", false, false, "autoi18n.hint.response_path"),
				apiKeyOptional),
			CustomHttpProvider::new));
		return registry;
	}
}
