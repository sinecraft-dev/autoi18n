package dev.sinecraft.autoi18n.core.provider;

import com.google.gson.JsonElement;
import com.google.gson.JsonObject;
import com.google.gson.JsonParser;
import dev.sinecraft.autoi18n.core.CancellationToken;
import dev.sinecraft.autoi18n.core.ProviderProfile;

import java.util.LinkedHashMap;
import java.util.Map;

public final class CustomHttpProvider extends BaseSingleItemProvider {
	public CustomHttpProvider(ProviderProfile profile, ProviderContext context) {
		super("custom_http", profile, context);
	}

	@Override
	protected String translateOne(String text, String sourceLocale, String targetLocale, CancellationToken cancel)
			throws ProviderException {
		String baseUrl = requireSetting("baseUrl");
		String method = setting("method", "POST").trim().toUpperCase(java.util.Locale.ROOT);
		if (!method.matches("[A-Z]+")) {
			throw ProviderException.config("Custom HTTP method is invalid");
		}
		String bodyTemplate = setting("bodyTemplate");
		String responsePath = setting("responsePath");
		String headersJson = setting("headersJson");
		String apiKey = setting("apiKey");
		boolean hasTextPlaceholder = baseUrl.contains("{{text}}") || baseUrl.contains("{{textRaw}}")
			|| bodyTemplate.contains("{{text}}") || bodyTemplate.contains("{{textRaw}}");
		if (!hasTextPlaceholder) {
			throw ProviderException.config("Custom HTTP requires {{text}} (or {{textRaw}}) in baseUrl or bodyTemplate");
		}

		String url = replaceUrl(baseUrl, text, sourceLocale, targetLocale, apiKey);
		Map<String, String> headers = new LinkedHashMap<>();
		if (!headersJson.isBlank()) {
			JsonElement parsed;
			try {
				parsed = JsonParser.parseString(headersJson);
			} catch (RuntimeException e) {
				throw ProviderException.config("Custom HTTP headersJson is not valid JSON");
			}
			if (!parsed.isJsonObject()) {
				throw ProviderException.config("Custom HTTP headersJson must be a JSON object");
			}
			for (Map.Entry<String, JsonElement> entry : parsed.getAsJsonObject().entrySet()) {
				if (!entry.getValue().isJsonPrimitive()) {
					throw ProviderException.config("Custom HTTP header value for '" + entry.getKey() + "' must be a string");
				}
				String value = replaceRaw(entry.getValue().getAsString(), text, sourceLocale, targetLocale, apiKey);
				if (value.indexOf('\r') >= 0 || value.indexOf('\n') >= 0) {
					throw ProviderException.config("Custom HTTP header value contains a line break");
				}
				headers.put(entry.getKey(), value);
			}
		}
		if (!apiKey.isEmpty() && headers.keySet().stream().noneMatch(name -> name.equalsIgnoreCase("Authorization"))) {
			headers.put("Authorization", "Bearer " + apiKey);
		}
		if (headers.keySet().stream().noneMatch(name -> name.equalsIgnoreCase("Content-Type"))) {
			headers.put("Content-Type", "application/json; charset=UTF-8");
		}
		if (headers.keySet().stream().noneMatch(name -> name.equalsIgnoreCase("Accept"))) {
			headers.put("Accept", "application/json");
		}

		String body = null;
		if (!"GET".equals(method) && !"HEAD".equals(method)) {
			if (!bodyTemplate.isBlank()) {
				body = bodyTemplate
					.replace("{{text}}", Urls.jsonEscapeContent(text))
					.replace("{{textRaw}}", text)
					.replace("{{from}}", Urls.jsonEscapeContent(sourceLocale))
					.replace("{{to}}", Urls.jsonEscapeContent(targetLocale))
					.replace("{{apiKey}}", Urls.jsonEscapeContent(apiKey));
			}
		}
		HttpResponseData response = send(method, url, headers, body, cancel);
		if (!response.successful()) {
			throw ProviderException.http(response.status(), response.body(), profile);
		}
		try {
			JsonElement root = JsonParser.parseString(response.body());
			return JsonPaths.readString(root, responsePath);
		} catch (ProviderException e) {
			throw e;
		} catch (RuntimeException e) {
			throw ProviderException.parse("Custom HTTP response is not valid JSON");
		}
	}

	private static String replaceRaw(String template, String text, String from, String to, String apiKey) {
		return template
			.replace("{{text}}", text)
			.replace("{{textRaw}}", text)
			.replace("{{from}}", from)
			.replace("{{to}}", to)
			.replace("{{apiKey}}", apiKey);
	}

	private static String replaceUrl(String template, String text, String from, String to, String apiKey) {
		return template
			.replace("{{text}}", Urls.encode(text))
			.replace("{{textRaw}}", Urls.encode(text))
			.replace("{{from}}", Urls.encode(from))
			.replace("{{to}}", Urls.encode(to))
			.replace("{{apiKey}}", Urls.encode(apiKey));
	}
}
