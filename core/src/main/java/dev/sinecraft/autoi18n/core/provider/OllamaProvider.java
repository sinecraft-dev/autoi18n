package dev.sinecraft.autoi18n.core.provider;

import com.google.gson.JsonArray;
import com.google.gson.JsonElement;
import com.google.gson.JsonObject;
import dev.sinecraft.autoi18n.core.CancellationToken;
import dev.sinecraft.autoi18n.core.ProviderProfile;

import java.util.Map;
import java.util.TreeMap;

public final class OllamaProvider extends BaseProvider {
	public OllamaProvider(ProviderProfile profile, ProviderContext context) {
		super("ollama", profile, context);
	}

	@Override
	public Map<String, String> translateBatch(java.util.List<TranslationItem> items, String sourceLocale,
			String targetLocale, CancellationToken cancel) throws ProviderException {
		if (items.isEmpty()) {
			return Map.of();
		}
		String baseUrl = requireSetting("baseUrl");
		String model = requireSetting("model");
		String apiPath = setting("apiPath", "/api/chat");
		String url;
		if (baseUrl.endsWith("/api/chat") || baseUrl.endsWith("/api/generate")) {
			url = baseUrl;
		} else {
			url = Urls.appendPath(baseUrl, apiPath.startsWith("/") ? apiPath : "/" + apiPath);
		}
		boolean generate = url.endsWith("/api/generate");
		TreeMap<String, String> texts = new TreeMap<>();
		for (TranslationItem item : items) {
			texts.put(item.id(), item.text());
		}
		String system = PromptSupport.systemPrompt(sourceLocale, targetLocale);
		String user = PromptSupport.userPrompt(texts, sourceLocale, targetLocale);

		JsonObject body = new JsonObject();
		body.addProperty("model", model);
		body.addProperty("stream", false);
		body.addProperty("format", "json");
		if (generate) {
			body.addProperty("prompt", system + "\n\n" + user);
		} else {
			JsonArray messages = new JsonArray();
			JsonObject systemMessage = new JsonObject();
			systemMessage.addProperty("role", "system");
			systemMessage.addProperty("content", system);
			messages.add(systemMessage);
			JsonObject userMessage = new JsonObject();
			userMessage.addProperty("role", "user");
			userMessage.addProperty("content", user);
			messages.add(userMessage);
			body.add("messages", messages);
		}

		String apiKey = setting("apiKey");
		Map<String, String> headers = jsonHeaders();
		if (!apiKey.isEmpty()) {
			headers.put("Authorization", "Bearer " + apiKey);
		}
		JsonElement response = postJson(url, headers, body, cancel);
		JsonElement content;
		if (generate) {
			content = response.getAsJsonObject().get("response");
		} else {
			JsonElement message = response.getAsJsonObject().get("message");
			if (message == null || !message.isJsonObject()) {
				throw ProviderException.parse("Ollama /api/chat response did not contain a message");
			}
			content = message.getAsJsonObject().get("content");
		}
		if (content == null || !content.isJsonPrimitive()) {
			throw ProviderException.parse("Ollama response did not contain text");
		}
		return PromptSupport.parseMapping(content.getAsString(), texts.keySet());
	}
}
