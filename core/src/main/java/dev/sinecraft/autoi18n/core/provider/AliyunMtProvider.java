package dev.sinecraft.autoi18n.core.provider;

import com.google.gson.JsonElement;
import com.google.gson.JsonObject;
import com.google.gson.JsonParser;
import dev.sinecraft.autoi18n.core.CancellationToken;
import dev.sinecraft.autoi18n.core.ProviderProfile;

import java.nio.charset.StandardCharsets;
import java.time.Instant;
import java.time.ZoneOffset;
import java.time.format.DateTimeFormatter;
import java.util.Map;
import java.util.TreeMap;
import java.util.UUID;

public final class AliyunMtProvider extends BaseSingleItemProvider {
	private static final DateTimeFormatter TIMESTAMP_FORMAT = DateTimeFormatter.ofPattern("yyyy-MM-dd'T'HH:mm:ss'Z'").withZone(ZoneOffset.UTC);

	public AliyunMtProvider(ProviderProfile profile, ProviderContext context) {
		super("aliyun_mt", profile, context);
	}

	@Override
	protected String translateOne(String text, String sourceLocale, String targetLocale, CancellationToken cancel)
			throws ProviderException {
		String url = requireSetting("baseUrl");
		String accessKeyId = requireSetting("accessKeyId");
		String accessKeySecret = requireSetting("accessKeySecret");
		String region = setting("region");
		Map<String, String> params = new TreeMap<>();
		params.put("Action", "TranslateGeneral");
		params.put("Version", "2018-10-12");
		params.put("Format", "JSON");
		params.put("AccessKeyId", accessKeyId);
		params.put("SignatureMethod", "HMAC-SHA1");
		params.put("SignatureNonce", UUID.randomUUID().toString());
		params.put("SignatureVersion", "1.0");
		params.put("Timestamp", TIMESTAMP_FORMAT.format(Instant.now()));
		params.put("FormatType", "text");
		params.put("SourceLanguage", ProviderLocales.language(sourceLocale));
		params.put("TargetLanguage", ProviderLocales.aliyunTarget(targetLocale));
		params.put("SourceText", text);
		params.put("Scene", "general");
		if (!region.isEmpty()) {
			params.put("RegionId", region);
		}
		String signature = sign(accessKeySecret, params, "POST");
		StringBuilder body = new StringBuilder();
		for (Map.Entry<String, String> entry : params.entrySet()) {
			if (!body.isEmpty()) {
				body.append('&');
			}
			body.append(SigningSupport.percentEncodeAliyun(entry.getKey())).append('=')
				.append(SigningSupport.percentEncodeAliyun(entry.getValue()));
		}
		body.append("&Signature=").append(SigningSupport.percentEncodeAliyun(signature));
		HttpResponseData response = send("POST", url,
			Map.of("Content-Type", "application/x-www-form-urlencoded; charset=UTF-8"), body.toString(), cancel);
		if (!response.successful()) {
			throw ProviderException.http(response.status(), response.body(), profile);
		}
		JsonObject root;
		try {
			JsonElement parsed = JsonParser.parseString(response.body());
			if (!parsed.isJsonObject()) {
				throw ProviderException.parse("Aliyun MT returned a non-object JSON response");
			}
			root = parsed.getAsJsonObject();
		} catch (ProviderException e) {
			throw e;
		} catch (RuntimeException e) {
			throw ProviderException.parse("Aliyun MT returned invalid JSON");
		}
		String code = root.has("Code") ? root.get("Code").getAsString() : "";
		if (!"200".equals(code)) {
			String message = root.has("Message") ? root.get("Message").getAsString() : "";
			boolean retryable = code.startsWith("Throttling") || code.startsWith("InternalError") || code.startsWith("ServiceUnavailable");
			throw new ProviderException("vendor_error", "Aliyun MT error " + code + ": "
				+ SecretRedactor.sanitize(message, profile), retryable);
		}
		JsonElement data = root.get("Data");
		if (data == null || !data.isJsonObject()) {
			throw ProviderException.parse("Aliyun MT response did not contain Data");
		}
		JsonElement translated = data.getAsJsonObject().get("Translated");
		if (translated == null || !translated.isJsonPrimitive() || translated.getAsString().isBlank()) {
			throw ProviderException.parse("Aliyun MT response did not contain Data.Translated");
		}
		return translated.getAsString();
	}

	public static String sign(String accessKeySecret, Map<String, String> params, String method) {
		StringBuilder canonicalizedQuery = new StringBuilder();
		for (Map.Entry<String, String> entry : new TreeMap<>(params).entrySet()) {
			if (!canonicalizedQuery.isEmpty()) {
				canonicalizedQuery.append('&');
			}
			canonicalizedQuery.append(SigningSupport.percentEncodeAliyun(entry.getKey())).append('=')
				.append(SigningSupport.percentEncodeAliyun(entry.getValue()));
		}
		String stringToSign = method + "&" + SigningSupport.percentEncodeAliyun("/") + "&"
			+ SigningSupport.percentEncodeAliyun(canonicalizedQuery.toString());
		byte[] signature = SigningSupport.hmacSha1((accessKeySecret + "&").getBytes(StandardCharsets.UTF_8), stringToSign);
		return SigningSupport.base64(signature);
	}
}
