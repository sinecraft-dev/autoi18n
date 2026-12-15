package dev.sinecraft.autoi18n.core.provider;

import com.google.gson.JsonArray;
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

public final class VolcengineMtProvider extends BaseSingleItemProvider {
	private static final DateTimeFormatter AMZ_DATE = DateTimeFormatter.ofPattern("yyyyMMdd'T'HHmmss'Z'").withZone(ZoneOffset.UTC);
	private static final DateTimeFormatter SHORT_DATE = DateTimeFormatter.ofPattern("yyyyMMdd").withZone(ZoneOffset.UTC);

	public VolcengineMtProvider(ProviderProfile profile, ProviderContext context) {
		super("volcengine_mt", profile, context);
	}

	@Override
	protected String translateOne(String text, String sourceLocale, String targetLocale, CancellationToken cancel)
			throws ProviderException {
		String baseUrl = requireSetting("baseUrl");
		String accessKeyId = requireSetting("accessKeyId");
		String accessKeySecret = requireSetting("accessKeySecret");
		String region = requireSetting("region");
		URI base = JdkHttpTransport.parseUri(baseUrl);
		String host = JdkHttpTransport.hostHeader(base);
		String path = base.getRawPath() == null || base.getRawPath().isEmpty() ? "/" : base.getRawPath();
		JsonArray textList = new JsonArray();
		textList.add(text);
		JsonObject payloadObject = new JsonObject();
		payloadObject.addProperty("SourceLanguage", ProviderLocales.language(sourceLocale));
		payloadObject.addProperty("TargetLanguage", ProviderLocales.volcengineTarget(targetLocale));
		payloadObject.add("TextList", textList);
		String payload = payloadObject.toString();
		Instant now = Instant.now();
		String xDate = AMZ_DATE.format(now);
		String date = SHORT_DATE.format(now);
		String action = "TranslateText";
		String version = "2020-06-01";
		String query = "Action=" + action + "&Version=" + version;
		String url = base.getScheme() + "://" + base.getRawAuthority() + path + "?" + query;
		String authorization = signAuthorization(accessKeyId, accessKeySecret, region, host, path, query, payload, xDate, date);

		Map<String, String> headers = new LinkedHashMap<>();
		headers.put("Content-Type", "application/json");
		headers.put("X-Date", xDate);
		headers.put("X-Content-Sha256", SigningSupport.sha256Hex(payload));
		headers.put("Authorization", authorization);
		HttpResponseData response = send("POST", url, headers, payload, cancel);
		if (!response.successful()) {
			throw ProviderException.http(response.status(), response.body(), profile);
		}
		JsonObject root;
		try {
			JsonElement parsed = JsonParser.parseString(response.body());
			if (!parsed.isJsonObject()) {
				throw ProviderException.parse("Volcengine MT returned a non-object JSON response");
			}
			root = parsed.getAsJsonObject();
		} catch (ProviderException e) {
			throw e;
		} catch (RuntimeException e) {
			throw ProviderException.parse("Volcengine MT returned invalid JSON");
		}
		JsonElement metadata = root.get("ResponseMetadata");
		if (metadata != null && metadata.isJsonObject()) {
			JsonElement error = metadata.getAsJsonObject().get("Error");
			if (error != null && error.isJsonObject()) {
				String code = stringOr(error.getAsJsonObject().get("Code"), "UnknownError");
				String message = stringOr(error.getAsJsonObject().get("Message"), "");
				boolean retryable = code.toLowerCase(java.util.Locale.ROOT).contains("internal")
					|| code.toLowerCase(java.util.Locale.ROOT).contains("throttl")
					|| code.toLowerCase(java.util.Locale.ROOT).contains("timeout");
				throw new ProviderException("vendor_error", "Volcengine MT error " + code + ": "
					+ SecretRedactor.sanitize(message, profile), retryable);
			}
		}
		JsonElement list = root.get("TranslationList");
		if (list != null && list.isJsonArray() && !list.getAsJsonArray().isEmpty()) {
			JsonElement first = list.getAsJsonArray().get(0);
			if (first.isJsonObject()) {
				JsonElement translation = first.getAsJsonObject().get("Translation");
				if (translation != null && translation.isJsonPrimitive() && !translation.getAsString().isBlank()) {
					return translation.getAsString();
				}
			}
		}
		JsonElement translation = root.get("Translation");
		if (translation != null && translation.isJsonPrimitive() && !translation.getAsString().isBlank()) {
			return translation.getAsString();
		}
		throw ProviderException.parse("Volcengine MT response did not contain TranslationList[0].Translation");
	}

	public static String signAuthorization(String accessKeyId, String accessKeySecret, String region, String host,
			String path, String query, String payload, String xDate, String date) {
		String contentType = "application/json";
		String payloadHash = SigningSupport.sha256Hex(payload);
		String canonicalHeaders = "content-type:" + contentType + "\nhost:" + host
			+ "\nx-content-sha256:" + payloadHash + "\nx-date:" + xDate + "\n";
		String signedHeaders = "content-type;host;x-content-sha256;x-date";
		String canonicalRequest = "POST\n" + path + "\n" + query + "\n" + canonicalHeaders + "\n"
			+ signedHeaders + "\n" + payloadHash;
		String scope = date + "/" + region + "/translate/request";
		String stringToSign = "HMAC-SHA256\n" + xDate + "\n" + scope + "\n"
			+ SigningSupport.sha256Hex(canonicalRequest);
		byte[] kDate = SigningSupport.hmacSha256(accessKeySecret.getBytes(StandardCharsets.UTF_8), date);
		byte[] kRegion = SigningSupport.hmacSha256(kDate, region);
		byte[] kService = SigningSupport.hmacSha256(kRegion, "translate");
		byte[] kSigning = SigningSupport.hmacSha256(kService, "request");
		String signature = SigningSupport.hex(SigningSupport.hmacSha256(kSigning, stringToSign));
		return "HMAC-SHA256 Credential=" + accessKeyId + "/" + scope
			+ ", SignedHeaders=" + signedHeaders + ", Signature=" + signature;
	}

	private static String stringOr(JsonElement element, String fallback) {
		return element != null && element.isJsonPrimitive() ? element.getAsString() : fallback;
	}
}
