package dev.sinecraft.autoi18n.core.provider;

import com.google.gson.JsonArray;
import com.google.gson.JsonElement;
import com.google.gson.JsonObject;
import dev.sinecraft.autoi18n.core.CancellationToken;
import dev.sinecraft.autoi18n.core.ProviderProfile;

import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

public final class DeepLProvider extends BaseProvider {
	public DeepLProvider(ProviderProfile profile, ProviderContext context) {
		super("deepl", profile, context);
	}

	@Override
	public Map<String, String> translateBatch(List<TranslationItem> items, String sourceLocale,
			String targetLocale, CancellationToken cancel) throws ProviderException {
		if (items.isEmpty()) {
			return Map.of();
		}
		String url = requireSetting("baseUrl");
		String apiKey = requireSetting("apiKey");
		JsonArray texts = new JsonArray();
		for (TranslationItem item : items) {
			texts.add(item.text());
		}
		JsonObject body = new JsonObject();
		body.add("text", texts);
		body.addProperty("target_lang", ProviderLocales.deeplTarget(targetLocale));
		if (!ProviderLocales.isAuto(sourceLocale)) {
			body.addProperty("source_lang", ProviderLocales.deeplSource(sourceLocale));
		}
		Map<String, String> headers = jsonHeaders("Authorization", "DeepL-Auth-Key " + apiKey);
		JsonElement response = postJson(url, headers, body, cancel);
		JsonElement translations = response.getAsJsonObject().get("translations");
		if (translations == null || !translations.isJsonArray()) {
			throw ProviderException.parse("DeepL response did not contain translations");
		}
		JsonArray array = translations.getAsJsonArray();
		Map<String, String> result = new LinkedHashMap<>();
		for (int i = 0; i < items.size() && i < array.size(); i++) {
			JsonElement element = array.get(i);
			if (element.isJsonObject()) {
				JsonElement text = element.getAsJsonObject().get("text");
				if (text != null && text.isJsonPrimitive() && !text.getAsString().isBlank()) {
					result.put(items.get(i).id(), text.getAsString());
				}
			}
		}
		return result;
	}
}
