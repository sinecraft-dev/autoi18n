package dev.sinecraft.autoi18n.core.provider;

import com.google.gson.JsonArray;
import com.google.gson.JsonElement;
import com.google.gson.JsonObject;
import dev.sinecraft.autoi18n.core.CancellationToken;
import dev.sinecraft.autoi18n.core.ProviderProfile;

import java.util.Map;
import java.util.TreeMap;

public final class AnthropicProvider extends BaseProvider {
	public AnthropicProvider(ProviderProfile profile, ProviderContext context) {
		super("anthropic", profile, context);
	}

	@Override
	public Map<String, String> translateBatch(java.util.List<TranslationItem> items, String sourceLocale,
			String targetLocale, CancellationToken cancel) throws ProviderException {
		if (items.isEmpty()) {
			return Map.of();
		}
		String url = requireSetting("baseUrl");
		String model = requireSetting("model");
		String apiKey = requireSetting("apiKey");
		String apiVersion = setting("apiVersion", "2023-06-01");
		TreeMap<String, String> texts = new TreeMap<>();
		for (TranslationItem item : items) {
			texts.put(item.id(), item.text());
		}

		Map<String, String> headers = jsonHeaders("x-api-key", apiKey, "anthropic-version", apiVersion);
		JsonObject body = new JsonObject();
		body.addProperty("model", model);
		body.addProperty("max_tokens", intSetting("maxTokens", 4096));
		double temperature = doubleSetting("temperature", 0.2);
		body.addProperty("temperature", temperature);
		body.addProperty("system", PromptSupport.systemPrompt(sourceLocale, targetLocale));
		JsonArray messages = new JsonArray();
		JsonObject message = new JsonObject();
		message.addProperty("role", "user");
		message.addProperty("content", PromptSupport.userPrompt(texts, sourceLocale, targetLocale));
		messages.add(message);
		body.add("messages", messages);

		JsonElement response = postJson(url, headers, body, cancel);
		JsonElement content = response.getAsJsonObject().get("content");
		if (content == null || !content.isJsonArray()) {
			throw ProviderException.parse("Anthropic response did not contain a content array");
		}
		StringBuilder builder = new StringBuilder();
		for (JsonElement part : content.getAsJsonArray()) {
			if (part.isJsonObject()) {
				JsonObject object = part.getAsJsonObject();
				JsonElement type = object.get("type");
				JsonElement text = object.get("text");
				if (text != null && text.isJsonPrimitive() && (type == null || "text".equals(type.getAsString()))) {
					builder.append(text.getAsString());
				}
			}
		}
		if (builder.isEmpty()) {
			throw ProviderException.parse("Anthropic response contained no text blocks");
		}
		return PromptSupport.parseMapping(builder.toString(), texts.keySet());
	}
}
