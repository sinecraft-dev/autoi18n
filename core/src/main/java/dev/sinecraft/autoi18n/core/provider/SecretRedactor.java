package dev.sinecraft.autoi18n.core.provider;

import dev.sinecraft.autoi18n.core.ProviderProfile;

import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import java.util.regex.Pattern;

public final class SecretRedactor {
	private static final Pattern SENSITIVE_KEY = Pattern.compile(
		"(?i).*(api[_-]?key|access[_-]?key|secret|token|password|authorization).*");
	private static final Pattern AUTH_ASSIGNMENT = Pattern.compile(
		"(?i)(x-api-key|x-goog-api-key|ocp-apim-subscription-key|authorization|api[_-]?key|access[_-]?key[_-]?secret|secret[_-]?key|app[_-]?secret|token|secret)([\"']?\\s*[:=]\\s*[\"']?)([^\\s\"',}&]+)");
	private static final Pattern BEARER = Pattern.compile("(?i)Bearer\\s+[A-Za-z0-9._~+/=-]+");

	private SecretRedactor() {
	}

	public static List<String> secretValues(ProviderProfile profile) {
		List<String> values = new ArrayList<>();
		if (profile == null) {
			return values;
		}
		for (Map.Entry<String, String> entry : profile.settings.entrySet()) {
			if (!SENSITIVE_KEY.matcher(entry.getKey()).matches()) {
				continue;
			}
			String raw = entry.getValue();
			if (raw == null || raw.isBlank()) {
				continue;
			}
			if (SecretResolver.isEnvReference(raw)) {
				try {
					String resolved = SecretResolver.resolve(raw);
					if (!resolved.isBlank()) {
						values.add(resolved);
					}
				} catch (ProviderException ignored) {
					// The variable is not available; the raw "env:NAME" reference is not itself a secret.
				}
			} else {
				values.add(raw.trim());
			}
		}
		return values;
	}

	public static String sanitize(String text, ProviderProfile profile) {
		if (text == null || text.isEmpty()) {
			return "";
		}
		String result = text;
		for (String secret : secretValues(profile)) {
			if (secret.length() >= 3) {
				result = result.replace(secret, "***");
			}
		}
		result = AUTH_ASSIGNMENT.matcher(result).replaceAll("$1$2***");
		result = BEARER.matcher(result).replaceAll("Bearer ***");
		return result;
	}

	public static String sanitizeBody(String rawBody, ProviderProfile profile) {
		if (rawBody == null) {
			return "";
		}
		String text = rawBody.replaceAll("[\\r\\n\\t]+", " ").replaceAll(" {2,}", " ").trim();
		text = sanitize(text, profile);
		return text.length() > 300 ? text.substring(0, 300) + "..." : text;
	}

	public static String extractErrorDetail(String rawBody) {
		if (rawBody == null || rawBody.isBlank()) {
			return "";
		}
		try {
			com.google.gson.JsonElement root = com.google.gson.JsonParser.parseString(rawBody);
			if (root.isJsonObject()) {
				for (String key : List.of("message", "error", "msg", "Message", "error_description")) {
					com.google.gson.JsonElement value = root.getAsJsonObject().get(key);
					if (value != null && value.isJsonPrimitive()) {
						return value.getAsString();
					}
					if (value != null && value.isJsonObject()) {
						com.google.gson.JsonElement message = value.getAsJsonObject().get("message");
						if (message != null && message.isJsonPrimitive()) {
							return message.getAsString();
						}
					}
				}
			}
		} catch (RuntimeException ignored) {
			// Fall back to the raw body.
		}
		return rawBody;
	}
}
