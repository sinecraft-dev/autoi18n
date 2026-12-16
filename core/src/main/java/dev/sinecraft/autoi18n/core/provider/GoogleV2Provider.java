package dev.sinecraft.autoi18n.core.provider;

import com.google.gson.JsonArray;
import com.google.gson.JsonElement;
import com.google.gson.JsonObject;
import dev.sinecraft.autoi18n.core.CancellationToken;
import dev.sinecraft.autoi18n.core.ProviderProfile;

import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

public final class GoogleV2Provider extends BaseProvider {
	public GoogleV2Provider(ProviderProfile profile, ProviderContext context) {
		super("google_v2", profile, context);
	}

	@Override
	public Map<String, String> translateBatch(List<TranslationItem> items, String sourceLocale,
			String targetLocale, CancellationToken cancel) throws ProviderException {
		if (items.isEmpty()) {
			return Map.of();
		}
		String url = requireSetting("baseUrl");
		String apiKey = requireSetting("apiKey");
		JsonArray q = new JsonArray();
		for (TranslationItem item : items) {
			q.add(item.text());
		}
		JsonObject body = new JsonObject();
		body.add("q", q);
		body.addProperty("target", ProviderLocales.googleTarget(targetLocale));
		if (!ProviderLocales.isAuto(sourceLocale)) {
			body.addProperty("source", Locale.language(sourceLocale));
		}
		body.addProperty("format", "text");
		Map<String, String> headers = jsonHeaders("X-Goog-Api-Key", apiKey);
		JsonElement response = postJson(url, headers, body, cancel);
		JsonElement data = response.getAsJsonObject().get("data");
		if (data == null || !data.isJsonObject()) {
			throw ProviderException.parse("Google Translate response did not contain data");
		}
		JsonElement translations = data.getAsJsonObject().get("translations");
		if (translations == null || !translations.isJsonArray()) {
			throw ProviderException.parse("Google Translate response did not contain translations");
		}
		JsonArray array = translations.getAsJsonArray();
		Map<String, String> result = new LinkedHashMap<>();
		for (int i = 0; i < items.size() && i < array.size(); i++) {
			JsonElement element = array.get(i);
			if (element.isJsonObject()) {
				JsonElement translated = element.getAsJsonObject().get("translatedText");
				if (translated != null && translated.isJsonPrimitive() && !translated.getAsString().isBlank()) {
					result.put(items.get(i).id(), translated.getAsString());
				}
			}
		}
		return result;
	}

	private static final class Locale {
		private static String language(String locale) {
			return ProviderLocales.language(locale);
		}
	}
}
