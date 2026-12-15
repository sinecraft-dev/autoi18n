package dev.sinecraft.autoi18n.core.provider;

import com.google.gson.JsonArray;
import com.google.gson.JsonElement;
import com.google.gson.JsonObject;
import dev.sinecraft.autoi18n.core.CancellationToken;
import dev.sinecraft.autoi18n.core.ProviderProfile;

import java.util.Map;
import java.util.TreeMap;

public final class GeminiProvider extends BaseProvider {
	public GeminiProvider(ProviderProfile profile, ProviderContext context) {
		super("gemini", profile, context);
	}

	@Override
	public Map<String, String> translateBatch(java.util.List<TranslationItem> items, String sourceLocale,
			String targetLocale, CancellationToken cancel) throws ProviderException {
		if (items.isEmpty()) {
			return Map.of();
		}
		String baseUrl = requireSetting("baseUrl");
		String model = requireSetting("model");
		String apiKey = requireSetting("apiKey");
		String url;
		if (baseUrl.contains("{model}")) {
			url = baseUrl.replace("{model}", model);
		} else if (baseUrl.contains(":generateContent") || baseUrl.contains(":streamGenerateContent")) {
			url = baseUrl;
		} else {
			url = Urls.appendPath(baseUrl, "/models/" + model + ":generateContent");
		}
		TreeMap<String, String> texts = new TreeMap<>();
		for (TranslationItem item : items) {
			texts.put(item.id(), item.text());
		}

		String prompt = PromptSupport.systemPrompt(sourceLocale, targetLocale) + "\n\n"
			+ PromptSupport.userPrompt(texts, sourceLocale, targetLocale);
		JsonObject part = new JsonObject();
		part.addProperty("text", prompt);
		JsonArray parts = new JsonArray();
		parts.add(part);
		JsonObject content = new JsonObject();
		content.addProperty("role", "user");
		content.add("parts", parts);
		JsonArray contents = new JsonArray();
		contents.add(content);
		JsonObject generationConfig = new JsonObject();
		generationConfig.addProperty("temperature", doubleSetting("temperature", 0.2));
		generationConfig.addProperty("responseMimeType", "application/json");
		JsonObject body = new JsonObject();
		body.add("contents", contents);
		body.add("generationConfig", generationConfig);

		Map<String, String> headers = jsonHeaders("x-goog-api-key", apiKey);
		JsonElement response = postJson(url, headers, body, cancel);
		JsonObject root = response.getAsJsonObject();
		JsonElement candidates = root.get("candidates");
		if (candidates == null || !candidates.isJsonArray() || candidates.getAsJsonArray().isEmpty()) {
			JsonElement feedback = root.get("promptFeedback");
			if (feedback != null && feedback.isJsonObject()) {
				JsonElement blocked = feedback.getAsJsonObject().get("blockReason");
				if (blocked != null && blocked.isJsonPrimitive()) {
					throw new ProviderException("blocked", "Gemini blocked the prompt: " + blocked.getAsString(), false);
				}
			}
			throw ProviderException.parse("Gemini response did not contain candidates");
		}
		JsonObject candidate = candidates.getAsJsonArray().get(0).getAsJsonObject();
		JsonElement candidateContent = candidate.get("content");
		if (candidateContent == null || !candidateContent.isJsonObject()) {
			throw ProviderException.parse("Gemini candidate did not contain content");
		}
		JsonElement responseParts = candidateContent.getAsJsonObject().get("parts");
		if (responseParts == null || !responseParts.isJsonArray()) {
			throw ProviderException.parse("Gemini candidate content did not contain parts");
		}
		StringBuilder builder = new StringBuilder();
		for (JsonElement element : responseParts.getAsJsonArray()) {
			if (element.isJsonObject()) {
				JsonElement text = element.getAsJsonObject().get("text");
				if (text != null && text.isJsonPrimitive()) {
					builder.append(text.getAsString());
				}
			}
		}
		return PromptSupport.parseMapping(builder.toString(), texts.keySet());
	}
}
