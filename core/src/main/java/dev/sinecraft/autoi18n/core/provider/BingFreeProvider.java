package dev.sinecraft.autoi18n.core.provider;

import com.google.gson.JsonArray;
import com.google.gson.JsonElement;
import com.google.gson.JsonObject;
import com.google.gson.JsonParser;
import dev.sinecraft.autoi18n.core.CancellableSleep;
import dev.sinecraft.autoi18n.core.CancellationToken;
import dev.sinecraft.autoi18n.core.ProviderProfile;

import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

/**
 * Keyless Microsoft Bing/Edge translator endpoint: fetches a short-lived bearer token from the
 * public auth endpoint and calls the batch translate endpoint (up to 50 texts per request).
 */
public final class BingFreeProvider extends BaseProvider {
	public static final String DEFAULT_BASE_URL = "https://api-edge.cognitive.microsofttranslator.com";
	public static final String DEFAULT_TOKEN_URL = "https://edge.microsoft.com/translate/auth";
	private static final int MAX_BATCH_ITEMS = 50;
	private static final int MAX_BATCH_CHARS = 8000;
	private String cachedToken = "";
	private long tokenExpiresAt;

	public BingFreeProvider(ProviderProfile profile, ProviderContext context) {
		super("bing_free", profile, context);
	}

	@Override
	public Map<String, String> translateBatch(List<TranslationItem> items, String sourceLocale, String targetLocale,
			CancellationToken cancel) throws ProviderException {
		Map<String, String> result = new LinkedHashMap<>();
		List<TranslationItem> chunk = new ArrayList<>();
		int chunkChars = 0;
		boolean first = true;
		for (TranslationItem item : items) {
			if (cancel != null) {
				cancel.throwIfCancelled();
			}
			String text = item.text() == null ? "" : item.text();
			if (!chunk.isEmpty() && (chunk.size() >= MAX_BATCH_ITEMS || chunkChars + text.length() > MAX_BATCH_CHARS)) {
				translateChunk(chunk, result, sourceLocale, targetLocale, cancel);
				chunk.clear();
				chunkChars = 0;
				first = false;
				CancellableSleep.sleep(context.requestDelayMs(), cancel);
			}
			chunk.add(item);
			chunkChars += text.length();
		}
		if (!chunk.isEmpty()) {
			if (!first) {
				CancellableSleep.sleep(context.requestDelayMs(), cancel);
			}
			translateChunk(chunk, result, sourceLocale, targetLocale, cancel);
		}
		return result;
	}

	private void translateChunk(List<TranslationItem> chunk, Map<String, String> result, String sourceLocale,
			String targetLocale, CancellationToken cancel) throws ProviderException {
		JsonArray body = new JsonArray();
		for (TranslationItem item : chunk) {
			JsonObject entry = new JsonObject();
			entry.addProperty("Text", item.text() == null ? "" : item.text());
			body.add(entry);
		}
		String base = setting("baseUrl", DEFAULT_BASE_URL);
		String endpoint = base.contains("/translate") ? base : Urls.appendPath(base, "/translate");
		Map<String, String> params = new LinkedHashMap<>();
		params.put("api-version", "3.0");
		if (!ProviderLocales.isAuto(sourceLocale)) {
			params.put("from", ProviderLocales.azureTarget(sourceLocale));
		}
		params.put("to", ProviderLocales.azureTarget(targetLocale));
		String url = Urls.appendQuery(endpoint, params);
		boolean refreshed = false;
		while (true) {
			String token = token(cancel, refreshed);
			Map<String, String> headers = jsonHeaders("Authorization", "Bearer " + token);
			HttpResponseData response = send("POST", url, headers, body.toString(), cancel);
			if (response.status() == 401 && !refreshed) {
				refreshed = true;
				cachedToken = "";
				continue;
			}
			if (!response.successful()) {
				throw ProviderException.http(response.status(), response.body(), profile);
			}
			JsonElement parsed;
			try {
				parsed = JsonParser.parseString(response.body());
			} catch (RuntimeException e) {
				throw ProviderException.parse("Bing free translate returned invalid JSON");
			}
			if (!parsed.isJsonArray()) {
				throw ProviderException.parse("Bing free translate returned an unexpected response");
			}
			JsonArray list = parsed.getAsJsonArray();
			if (list.size() != chunk.size()) {
				throw ProviderException.parse("Bing free translate returned a different number of translations");
			}
			for (int i = 0; i < list.size(); i++) {
				String text = translatedText(list.get(i));
				if (text != null && !text.isBlank()) {
					result.put(chunk.get(i).id(), text);
				}
			}
			return;
		}
	}

	private static String translatedText(JsonElement entry) {
		if (entry == null || !entry.isJsonObject()) {
			return null;
		}
		JsonElement translations = entry.getAsJsonObject().get("translations");
		if (translations == null || !translations.isJsonArray() || translations.getAsJsonArray().isEmpty()) {
			return null;
		}
		JsonElement first = translations.getAsJsonArray().get(0);
		if (first == null || !first.isJsonObject()) {
			return null;
		}
		JsonElement text = first.getAsJsonObject().get("text");
		return text != null && text.isJsonPrimitive() ? text.getAsString() : null;
	}

	private String token(CancellationToken cancel, boolean forceRefresh) throws ProviderException {
		long now = System.currentTimeMillis();
		if (!forceRefresh && !cachedToken.isBlank() && now < tokenExpiresAt) {
			return cachedToken;
		}
		String tokenUrl = setting("tokenUrl", DEFAULT_TOKEN_URL);
		HttpResponseData response = send("GET", tokenUrl, Map.of("Accept", "text/plain"), null, cancel);
		if (!response.successful()) {
			throw ProviderException.http(response.status(), response.body(), profile);
		}
		String token = response.body().trim();
		if (token.isEmpty() || token.contains(" ") || token.contains("\n")) {
			throw ProviderException.parse("Bing free translate returned an invalid auth token");
		}
		cachedToken = token;
		tokenExpiresAt = now + 8 * 60_000L;
		return token;
	}
}
