package dev.sinecraft.autoi18n.core.provider;

import com.google.gson.JsonElement;
import com.google.gson.JsonObject;
import com.google.gson.JsonParser;
import dev.sinecraft.autoi18n.core.CancellationToken;
import dev.sinecraft.autoi18n.core.ProviderProfile;

import java.net.URI;
import java.nio.charset.StandardCharsets;
import java.time.Instant;
import java.time.ZoneOffset;
import java.time.format.DateTimeFormatter;
import java.util.LinkedHashMap;
import java.util.Map;

public final class TencentTmtProvider extends BaseSingleItemProvider {
	private static final DateTimeFormatter DATE_FORMAT = DateTimeFormatter.ofPattern("yyyy-MM-dd").withZone(ZoneOffset.UTC);

	public TencentTmtProvider(ProviderProfile profile, ProviderContext context) {
		super("tencent_tmt", profile, context);
	}

	@Override
	protected String translateOne(String text, String sourceLocale, String targetLocale, CancellationToken cancel)
			throws ProviderException {
		String baseUrl = requireSetting("baseUrl");
		String secretId = requireSetting("secretId");
		String secretKey = requireSetting("secretKey");
		String region = setting("region");
		URI base = JdkHttpTransport.parseUri(baseUrl);
		String host = JdkHttpTransport.hostHeader(base);
		String path = base.getRawPath() == null || base.getRawPath().isEmpty() ? "/" : base.getRawPath();
		String url = base.getScheme() + "://" + base.getRawAuthority() + path;
		JsonObject payload = new JsonObject();
		payload.addProperty("SourceText", text);
		payload.addProperty("Source", ProviderLocales.language(sourceLocale));
		payload.addProperty("Target", ProviderLocales.tencentTarget(targetLocale));
		payload.addProperty("ProjectId", 0);
		String payloadText = payload.toString();
		long epochSeconds = Instant.now().getEpochSecond();
		String timestamp = Long.toString(epochSeconds);
		String date = DATE_FORMAT.format(Instant.ofEpochSecond(epochSeconds));
		String authorization = signAuthorization(secretId, secretKey, host, path, payloadText, timestamp, date, region);

		Map<String, String> headers = new LinkedHashMap<>();
		headers.put("Content-Type", "application/json; charset=utf-8");
		headers.put("Authorization", authorization);
		headers.put("X-TC-Action", "TextTranslate");
		headers.put("X-TC-Timestamp", timestamp);
		headers.put("X-TC-Version", "2018-03-21");
		if (!region.isEmpty()) {
			headers.put("X-TC-Region", region);
		}
		HttpResponseData response = send("POST", url, headers, payloadText, cancel);
		if (!response.successful()) {
			throw ProviderException.http(response.status(), response.body(), profile);
		}
		JsonObject root;
		try {
			JsonElement parsed = JsonParser.parseString(response.body());
			if (!parsed.isJsonObject()) {
				throw ProviderException.parse("Tencent TMT returned a non-object JSON response");
			}
			root = parsed.getAsJsonObject();
		} catch (ProviderException e) {
			throw e;
		} catch (RuntimeException e) {
			throw ProviderException.parse("Tencent TMT returned invalid JSON");
		}
		JsonElement responseElement = root.get("Response");
		if (responseElement == null || !responseElement.isJsonObject()) {
			throw ProviderException.parse("Tencent TMT response did not contain Response");
		}
		JsonObject responseObject = responseElement.getAsJsonObject();
		JsonElement error = responseObject.get("Error");
		if (error != null && error.isJsonObject()) {
			String code = stringOr(error.getAsJsonObject().get("Code"), "UnknownError");
			String message = stringOr(error.getAsJsonObject().get("Message"), "");
			boolean retryable = code.contains("Limit") || code.contains("Internal") || code.contains("Timeout") || code.contains("Busy");
			throw new ProviderException("vendor_error", "Tencent TMT error " + code + ": "
				+ SecretRedactor.sanitize(message, profile), retryable);
		}
		JsonElement targetText = responseObject.get("TargetText");
		if (targetText == null || !targetText.isJsonPrimitive() || targetText.getAsString().isBlank()) {
			throw ProviderException.parse("Tencent TMT response did not contain TargetText");
		}
		return targetText.getAsString();
	}

	public static String signAuthorization(String secretId, String secretKey, String host, String path,
			String payload, String timestamp, String date, String region) {
		String contentType = "application/json; charset=utf-8";
		String canonicalHeaders = "content-type:" + contentType + "\nhost:" + host + "\n";
		String signedHeaders = "content-type;host";
		String canonicalRequest = "POST\n" + path + "\n\n" + canonicalHeaders + "\n" + signedHeaders + "\n"
			+ SigningSupport.sha256Hex(payload);
		String scope = date + "/tmt/tc3_request";
		String stringToSign = "TC3-HMAC-SHA256\n" + timestamp + "\n" + scope + "\n"
			+ SigningSupport.sha256Hex(canonicalRequest);
		byte[] secretDate = SigningSupport.hmacSha256(("TC3" + secretKey).getBytes(StandardCharsets.UTF_8), date);
		byte[] secretService = SigningSupport.hmacSha256(secretDate, "tmt");
		byte[] secretSigning = SigningSupport.hmacSha256(secretService, "tc3_request");
		String signature = SigningSupport.hex(SigningSupport.hmacSha256(secretSigning, stringToSign));
		return "TC3-HMAC-SHA256 Credential=" + secretId + "/" + scope
			+ ", SignedHeaders=" + signedHeaders + ", Signature=" + signature;
	}

	private static String stringOr(JsonElement element, String fallback) {
		return element != null && element.isJsonPrimitive() ? element.getAsString() : fallback;
	}
}
