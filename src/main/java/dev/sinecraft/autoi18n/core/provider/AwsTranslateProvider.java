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
import java.util.ArrayList;
import java.util.Collections;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;

public final class AwsTranslateProvider extends BaseSingleItemProvider {
	private static final DateTimeFormatter AMZ_DATE = DateTimeFormatter.ofPattern("yyyyMMdd'T'HHmmss'Z'").withZone(ZoneOffset.UTC);
	private static final DateTimeFormatter SHORT_DATE = DateTimeFormatter.ofPattern("yyyyMMdd").withZone(ZoneOffset.UTC);

	public AwsTranslateProvider(ProviderProfile profile, ProviderContext context) {
		super("aws_translate", profile, context);
	}

	@Override
	protected String translateOne(String text, String sourceLocale, String targetLocale, CancellationToken cancel)
			throws ProviderException {
		String baseUrl = requireSetting("baseUrl");
		String region = requireSetting("region");
		String accessKeyId = requireSetting("accessKeyId");
		String accessKeySecret = requireSetting("accessKeySecret");
		String sessionToken = setting("sessionToken");
		URI base = JdkHttpTransport.parseUri(baseUrl);
		String host = JdkHttpTransport.hostHeader(base);
		String path = base.getRawPath() == null || base.getRawPath().isEmpty() ? "/" : base.getRawPath();
		String canonicalQuery = canonicalQuery(base.getRawQuery());
		String url = base.getScheme() + "://" + base.getRawAuthority() + path
			+ (canonicalQuery.isEmpty() ? "" : "?" + canonicalQuery);

		JsonObject payloadObject = new JsonObject();
		payloadObject.addProperty("Text", text);
		payloadObject.addProperty("SourceLanguageCode", ProviderLocales.language(sourceLocale));
		payloadObject.addProperty("TargetLanguageCode", ProviderLocales.awsTarget(targetLocale));
		String payload = payloadObject.toString();
		Instant now = Instant.now();
		String amzDate = AMZ_DATE.format(now);
		String date = SHORT_DATE.format(now);
		String target = "AWSShineFrontendService_20170701.TranslateText";
		String contentType = "application/x-amz-json-1.1";

		Map<String, String> signedHeaderValues = new LinkedHashMap<>();
		signedHeaderValues.put("content-type", contentType);
		signedHeaderValues.put("host", host);
		signedHeaderValues.put("x-amz-date", amzDate);
		if (!sessionToken.isEmpty()) {
			signedHeaderValues.put("x-amz-security-token", sessionToken);
		}
		signedHeaderValues.put("x-amz-target", target);
		List<String> headerNames = new ArrayList<>(signedHeaderValues.keySet());
		Collections.sort(headerNames);
		StringBuilder canonicalHeaders = new StringBuilder();
		for (String name : headerNames) {
			canonicalHeaders.append(name).append(':').append(signedHeaderValues.get(name).trim().replaceAll("\\s+", " "))
				.append('\n');
		}
		String signedHeaders = String.join(";", headerNames);
		String payloadHash = SigningSupport.sha256Hex(payload);
		String canonicalRequest = "POST\n" + path + "\n" + canonicalQuery + "\n" + canonicalHeaders + "\n"
			+ signedHeaders + "\n" + payloadHash;
		String scope = date + "/" + region + "/translate/aws4_request";
		String stringToSign = "AWS4-HMAC-SHA256\n" + amzDate + "\n" + scope + "\n"
			+ SigningSupport.sha256Hex(canonicalRequest);
		byte[] kDate = SigningSupport.hmacSha256(("AWS4" + accessKeySecret).getBytes(StandardCharsets.UTF_8), date);
		byte[] kRegion = SigningSupport.hmacSha256(kDate, region);
		byte[] kService = SigningSupport.hmacSha256(kRegion, "translate");
		byte[] kSigning = SigningSupport.hmacSha256(kService, "aws4_request");
		String signature = SigningSupport.hex(SigningSupport.hmacSha256(kSigning, stringToSign));
		String authorization = "AWS4-HMAC-SHA256 Credential=" + accessKeyId + "/" + scope
			+ ", SignedHeaders=" + signedHeaders + ", Signature=" + signature;

		Map<String, String> headers = new LinkedHashMap<>();
		headers.put("Content-Type", contentType);
		headers.put("X-Amz-Date", amzDate);
		headers.put("X-Amz-Target", target);
		headers.put("Authorization", authorization);
		if (!sessionToken.isEmpty()) {
			headers.put("X-Amz-Security-Token", sessionToken);
		}
		HttpResponseData response = send("POST", url, headers, payload, cancel);
		if (!response.successful()) {
			throw ProviderException.http(response.status(), response.body(), profile);
		}
		try {
			JsonElement parsed = JsonParser.parseString(response.body());
			if (!parsed.isJsonObject()) {
				throw ProviderException.parse("Amazon Translate returned a non-object JSON response");
			}
			JsonObject root = parsed.getAsJsonObject();
			JsonElement translated = root.get("TranslatedText");
			if (translated == null || !translated.isJsonPrimitive() || translated.getAsString().isBlank()) {
				throw ProviderException.parse("Amazon Translate response did not contain TranslatedText");
			}
			return translated.getAsString();
		} catch (ProviderException e) {
			throw e;
		} catch (RuntimeException e) {
			throw ProviderException.parse("Amazon Translate returned invalid JSON");
		}
	}

	private static String canonicalQuery(String rawQuery) {
		if (rawQuery == null || rawQuery.isEmpty()) {
			return "";
		}
		List<String> pairs = new ArrayList<>();
		for (String pair : rawQuery.split("&")) {
			if (!pair.isEmpty()) {
				pairs.add(pair);
			}
		}
		Collections.sort(pairs);
		return String.join("&", pairs);
	}

	static String lower(String value) {
		return value.toLowerCase(Locale.ROOT);
	}
}
