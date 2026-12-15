package dev.sinecraft.autoi18n.core.provider;

import com.google.gson.JsonArray;
import com.google.gson.JsonElement;
import com.google.gson.JsonObject;
import dev.sinecraft.autoi18n.core.CancellationToken;
import dev.sinecraft.autoi18n.core.ProviderProfile;

import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

public final class LibreTranslateProvider extends BaseProvider {
	public LibreTranslateProvider(ProviderProfile profile, ProviderContext context) {
		super("libretranslate", profile, context);
	}

	@Override
	public Map<String, String> translateBatch(List<TranslationItem> items, String sourceLocale,
			String targetLocale, CancellationToken cancel) throws ProviderException {
		if (items.isEmpty()) {
			return Map.of();
		}
		String baseUrl = requireSetting("baseUrl");
		String url = Urls.appendPath(baseUrl, "/translate");
		String apiKey = setting("apiKey");
		JsonArray q = new JsonArray();
		for (TranslationItem item : items) {
			q.add(item.text());
		}
		JsonObject body = new JsonObject();
		body.add("q", q);
		body.addProperty("source", ProviderLocales.language(sourceLocale));
		body.addProperty("target", ProviderLocales.libretranslateTarget(targetLocale));
		body.addProperty("format", "text");
		if (!apiKey.isEmpty()) {
			body.addProperty("api_key", apiKey);
		}
		JsonElement response = postJson(url, jsonHeaders(), body, cancel);
		JsonElement translated = response.getAsJsonObject().get("translatedText");
		Map<String, String> result = new LinkedHashMap<>();
		if (translated == null || translated.isJsonNull()) {
			throw ProviderException.parse("LibreTranslate response did not contain translatedText");
		}
		if (translated.isJsonArray()) {
			JsonArray array = translated.getAsJsonArray();
			for (int i = 0; i < items.size() && i < array.size(); i++) {
				JsonElement element = array.get(i);
				if (element.isJsonPrimitive() && !element.getAsString().isBlank()) {
					result.put(items.get(i).id(), element.getAsString());
				}
			}
			return result;
		}
		if (translated.isJsonPrimitive()) {
			String text = translated.getAsString();
			if (items.size() == 1) {
				result.put(items.getFirst().id(), text);
				return result;
			}
			String[] lines = text.split("\n", -1);
			if (lines.length == items.size()) {
				for (int i = 0; i < items.size(); i++) {
					result.put(items.get(i).id(), lines[i]);
				}
				return result;
			}
		}
		throw ProviderException.parse("LibreTranslate returned an unsupported translatedText shape");
	}
}
