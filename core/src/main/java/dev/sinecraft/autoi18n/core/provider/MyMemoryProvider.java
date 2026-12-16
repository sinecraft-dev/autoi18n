package dev.sinecraft.autoi18n.core.provider;

import com.google.gson.JsonElement;
import com.google.gson.JsonObject;
import dev.sinecraft.autoi18n.core.CancellationToken;
import dev.sinecraft.autoi18n.core.ProviderProfile;

import java.util.LinkedHashMap;
import java.util.Map;

/**
 * Keyless MyMemory translation API ({@code /get}). Free quota is limited per day; an optional email
 * ({@code de} parameter) raises the daily allowance.
 */
public final class MyMemoryProvider extends BaseSingleItemProvider {
	public static final String DEFAULT_BASE_URL = "https://api.mymemory.translated.net";

	public MyMemoryProvider(ProviderProfile profile, ProviderContext context) {
		super("mymemory", profile, context);
	}

	@Override
	protected String translateOne(String text, String sourceLocale, String targetLocale, CancellationToken cancel)
			throws ProviderException {
		String base = setting("baseUrl", DEFAULT_BASE_URL);
		String endpoint = base.contains("/get") ? base : Urls.appendPath(base, "/get");
		Map<String, String> params = new LinkedHashMap<>();
		params.put("q", text);
		String source = ProviderLocales.isAuto(sourceLocale) ? "Autodetect" : ProviderLocales.webTarget(sourceLocale);
		params.put("langpair", source + "|" + ProviderLocales.webTarget(targetLocale));
		String email = setting("email");
		if (!email.isEmpty()) {
			params.put("de", email);
		}
		String url = Urls.appendQuery(endpoint, params);
		JsonElement parsed = sendJson("GET", url, Map.of("Accept", "application/json"), null, cancel);
		if (!parsed.isJsonObject()) {
			throw ProviderException.parse("MyMemory returned an unexpected response");
		}
		JsonObject root = parsed.getAsJsonObject();
		JsonElement quota = root.get("quotaFinished");
		if (quota != null && quota.isJsonPrimitive() && quota.getAsJsonPrimitive().isBoolean() && quota.getAsBoolean()) {
			throw new ProviderException("quota_exceeded", "MyMemory free quota is exhausted for today", false);
		}
		int status = 0;
		JsonElement statusElement = root.get("responseStatus");
		if (statusElement != null && statusElement.isJsonPrimitive()) {
			try {
				status = Integer.parseInt(statusElement.getAsString());
			} catch (NumberFormatException ignored) {
				status = 0;
			}
		}
		if (status != 0 && status != 200) {
			String detail = "";
			JsonElement details = root.get("responseDetails");
			if (details != null && details.isJsonPrimitive()) {
				detail = ": " + details.getAsString();
			}
			boolean retryable = status == 429 || status >= 500;
			throw new ProviderException(status == 429 ? "rate_limited" : "http_error",
				"MyMemory error " + status + detail, retryable, status);
		}
		String translated = "";
		JsonElement data = root.get("responseData");
		if (data != null && data.isJsonObject()) {
			JsonElement value = data.getAsJsonObject().get("translatedText");
			if (value != null && value.isJsonPrimitive()) {
				translated = value.getAsString();
			}
		}
		if (translated.isBlank() || translated.startsWith("MYMEMORY WARNING") || translated.startsWith("QUERY LENGTH LIMIT")) {
			throw new ProviderException("quota_exceeded", "MyMemory returned no translation: " + translated, false);
		}
		return translated;
	}
}
