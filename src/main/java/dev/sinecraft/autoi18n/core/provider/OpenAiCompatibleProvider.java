package dev.sinecraft.autoi18n.core.provider;

import com.google.gson.JsonArray;
import com.google.gson.JsonElement;
import com.google.gson.JsonObject;
import com.google.gson.JsonParser;
import dev.sinecraft.autoi18n.core.CancellationToken;
import dev.sinecraft.autoi18n.core.ProviderProfile;

import java.util.Map;
import java.util.TreeMap;

public final class OpenAiCompatibleProvider extends BaseProvider {
	public OpenAiCompatibleProvider(ProviderProfile profile, ProviderContext context) {
		super("openai_compatible", profile, context);
	}

	@Override
	public Map<String, String> translateBatch(java.util.List<TranslationItem> items, String sourceLocale,
			String targetLocale, CancellationToken cancel) throws ProviderException {
		if (items.isEmpty()) {
			return Map.of();
		}
		String baseUrl = requireSetting("baseUrl");
		String model = requireSetting("model");
		String apiKey = setting("apiKey");
		String url = Urls.appendPath(baseUrl, "/chat/completions");
		Map<String, String> headers = jsonHeaders();
		if (!apiKey.isEmpty()) {
			headers.put("Authorization", "Bearer " + apiKey);
		}

		TreeMap<String, String> texts = new TreeMap<>();
		for (TranslationItem item : items) {
			texts.put(item.id(), item.text());
		}
		String system = PromptSupport.systemPrompt(sourceLocale, targetLocale);
		String user = PromptSupport.userPrompt(texts, sourceLocale, targetLocale);

		JsonArray messages = new JsonArray();
		JsonObject systemMessage = new JsonObject();
		systemMessage.addProperty("role", "system");
		systemMessage.addProperty("content", system);
		messages.add(systemMessage);
		JsonObject userMessage = new JsonObject();
		userMessage.addProperty("role", "user");
		userMessage.addProperty("content", user);
		messages.add(userMessage);

		JsonObject body = new JsonObject();
		double temperature = doubleSetting("temperature", 0.2);
		body.addProperty("temperature", temperature);
		String extraBody = setting("extraBodyJson");
		if (!extraBody.isEmpty()) {
			try {
				JsonElement extra = JsonParser.parseString(extraBody);
				if (!extra.isJsonObject()) {
					throw ProviderException.config("extraBodyJson must be a JSON object");
				}
				for (Map.Entry<String, JsonElement> entry : extra.getAsJsonObject().entrySet()) {
					if (!entry.getKey().equals("model") && !entry.getKey().equals("messages")) {
						body.add(entry.getKey(), entry.getValue());
					}
				}
			} catch (ProviderException e) {
				throw e;
			} catch (RuntimeException e) {
				throw ProviderException.config("extraBodyJson is not valid JSON");
			}
		}
		body.addProperty("model", model);
		body.add("messages", messages);

		JsonElement response = postJson(url, headers, body, cancel);
		JsonElement choices = response.getAsJsonObject().get("choices");
		if (choices == null || !choices.isJsonArray() || choices.getAsJsonArray().isEmpty()) {
			throw ProviderException.parse("OpenAI-compatible response did not contain choices");
		}
		JsonObject first = choices.getAsJsonArray().get(0).getAsJsonObject();
		JsonElement message = first.get("message");
		if (message == null || !message.isJsonObject()) {
			throw ProviderException.parse("OpenAI-compatible response did not contain a message");
		}
		String content = extractContent(message.getAsJsonObject().get("content"));
		return PromptSupport.parseMapping(content, texts.keySet());
	}

	private static String extractContent(JsonElement content) throws ProviderException {
		if (content == null || content.isJsonNull()) {
			throw ProviderException.parse("OpenAI-compatible response message content is empty");
		}
		if (content.isJsonPrimitive()) {
			return content.getAsString();
		}
		if (content.isJsonArray()) {
			StringBuilder builder = new StringBuilder();
			for (JsonElement part : content.getAsJsonArray()) {
				if (part.isJsonObject()) {
					JsonElement text = part.getAsJsonObject().get("text");
					if (text != null && text.isJsonPrimitive()) {
						builder.append(text.getAsString());
					}
				} else if (part.isJsonPrimitive()) {
					builder.append(part.getAsString());
				}
			}
			return builder.toString();
		}
		throw ProviderException.parse("OpenAI-compatible response message content has an unsupported shape");
	}
}
