package dev.sinecraft.autoi18n.core.provider;

import com.google.gson.JsonArray;
import com.google.gson.JsonElement;
import com.google.gson.JsonObject;
import dev.sinecraft.autoi18n.core.CancellationToken;
import dev.sinecraft.autoi18n.core.ProviderProfile;

import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

public final class AzureTranslatorProvider extends BaseProvider {
	public AzureTranslatorProvider(ProviderProfile profile, ProviderContext context) {
		super("azure_translator", profile, context);
	}

	@Override
	public Map<String, String> translateBatch(List<TranslationItem> items, String sourceLocale,
			String targetLocale, CancellationToken cancel) throws ProviderException {
		if (items.isEmpty()) {
			return Map.of();
		}
		String baseUrl = requireSetting("baseUrl");
		String apiKey = requireSetting("apiKey");
		String region = setting("region");
		String url = Urls.appendPath(baseUrl, "/translate");
		Map<String, String> query = new java.util.LinkedHashMap<>();
		query.put("api-version", "3.0");
		if (!ProviderLocales.isAuto(sourceLocale)) {
			query.put("from", ProviderLocales.language(sourceLocale));
		}
		query.put("to", ProviderLocales.azureTarget(targetLocale));
		url = Urls.appendQuery(url, query);

		JsonArray body = new JsonArray();
		for (TranslationItem item : items) {
			JsonObject object = new JsonObject();
			object.addProperty("Text", item.text());
			body.add(object);
		}
		Map<String, String> headers = jsonHeaders("Ocp-Apim-Subscription-Key", apiKey);
		if (!region.isEmpty()) {
			headers.put("Ocp-Apim-Subscription-Region", region);
		}
		JsonElement response = postJson(url, headers, body, cancel);
		if (!response.isJsonArray()) {
			throw ProviderException.parse("Azure Translator response was not an array");
		}
		JsonArray array = response.getAsJsonArray();
		Map<String, String> result = new LinkedHashMap<>();
		for (int i = 0; i < items.size() && i < array.size(); i++) {
			JsonElement element = array.get(i);
			if (!element.isJsonObject()) {
				continue;
			}
			JsonElement translations = element.getAsJsonObject().get("translations");
			if (translations == null || !translations.isJsonArray() || translations.getAsJsonArray().isEmpty()) {
				continue;
			}
			JsonElement first = translations.getAsJsonArray().get(0);
			if (first.isJsonObject()) {
				JsonElement text = first.getAsJsonObject().get("text");
				if (text != null && text.isJsonPrimitive() && !text.getAsString().isBlank()) {
					result.put(items.get(i).id(), text.getAsString());
				}
			}
		}
		return result;
	}
}
