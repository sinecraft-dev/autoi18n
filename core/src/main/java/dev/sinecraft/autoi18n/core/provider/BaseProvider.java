package dev.sinecraft.autoi18n.core.provider;

import com.google.gson.JsonElement;
import com.google.gson.JsonObject;
import com.google.gson.JsonParser;
import dev.sinecraft.autoi18n.core.CancellationToken;
import dev.sinecraft.autoi18n.core.ProviderProfile;

import java.net.URI;
import java.util.LinkedHashMap;
import java.util.Map;

public abstract class BaseProvider implements TranslationProvider {
	protected final ProviderProfile profile;
	protected final ProviderContext context;
	protected final String typeId;

	protected BaseProvider(String typeId, ProviderProfile profile, ProviderContext context) {
		this.typeId = typeId;
		this.profile = profile;
		this.context = context;
	}

	@Override
	public String typeId() {
		return typeId;
	}

	protected String setting(String key) throws ProviderException {
		return SecretResolver.resolve(profile.setting(key));
	}

	protected String setting(String key, String fallback) throws ProviderException {
		String value = setting(key);
		return value.isEmpty() ? fallback : value;
	}

	/**
	 * Optional per-provider HTTP proxy from the {@code proxy} setting (for example {@code http://127.0.0.1:7890}).
	 */
	protected URI proxyUri() throws ProviderException {
		String value = setting("proxy");
		if (value.isEmpty()) {
			return null;
		}
		String normalized = value.contains("://") ? value : "http://" + value;
		URI uri = JdkHttpTransport.parseUri(normalized);
		if (uri.getHost() == null || uri.getHost().isBlank() || uri.getPort() < 0) {
			throw ProviderException.config("Proxy must look like http://host:port");
		}
		return uri;
	}

	protected String requireSetting(String key) throws ProviderException {
		String value = setting(key);
		if (value.isEmpty()) {
			throw ProviderException.config("Provider '" + profile.name + "' (" + typeId + ") is missing required setting '" + key + "'");
		}
		return value;
	}

	protected int intSetting(String key, int fallback) throws ProviderException {
		String value = setting(key);
		if (value.isEmpty()) {
			return fallback;
		}
		try {
			return Integer.parseInt(value);
		} catch (NumberFormatException e) {
			throw ProviderException.config("Setting '" + key + "' must be an integer");
		}
	}

	protected double doubleSetting(String key, double fallback) throws ProviderException {
		String value = setting(key);
		if (value.isEmpty()) {
			return fallback;
		}
		try {
			double parsed = Double.parseDouble(value);
			if (!Double.isFinite(parsed)) {
				throw new NumberFormatException("not finite");
			}
			return parsed;
		} catch (NumberFormatException e) {
			throw ProviderException.config("Setting '" + key + "' must be a number");
		}
	}

	protected HttpResponseData send(String method, String url, Map<String, String> headers, String body,
			CancellationToken cancel) throws ProviderException {
		URI uri = JdkHttpTransport.parseUri(url);
		URI proxy = proxyUri();
		Map<String, String> safeHeaders = new LinkedHashMap<>(headers == null ? Map.of() : headers);
		try {
			return context.transport().send(new HttpRequestSpec(method, uri, safeHeaders, body, context.timeoutSeconds(), proxy), cancel);
		} catch (ProviderException e) {
			String safe = SecretRedactor.sanitize(e.getMessage(), profile);
			if (safe.equals(e.getMessage())) {
				throw e;
			}
			throw new ProviderException(e.code(), safe, e.retryable(), e.httpStatus());
		}
	}

	protected HttpResponseData postForm(String url, Map<String, String> headers, Map<String, String> form,
			CancellationToken cancel) throws ProviderException {
		Map<String, String> safeHeaders = new LinkedHashMap<>(headers == null ? Map.of() : headers);
		safeHeaders.putIfAbsent("Content-Type", "application/x-www-form-urlencoded; charset=UTF-8");
		return send("POST", url, safeHeaders, Urls.formEncode(form), cancel);
	}

	protected JsonElement sendJson(String method, String url, Map<String, String> headers, JsonElement body,
			CancellationToken cancel) throws ProviderException {
		Map<String, String> safeHeaders = new LinkedHashMap<>(headers == null ? Map.of() : headers);
		String payload = body == null ? null : body.toString();
		HttpResponseData response = send(method, url, safeHeaders, payload, cancel);
		if (!response.successful()) {
			throw ProviderException.http(response.status(), response.body(), profile);
		}
		if (response.body().isBlank()) {
			throw ProviderException.parse("Provider returned an empty response body");
		}
		try {
			JsonElement parsed = JsonParser.parseString(response.body());
			if (parsed == null || parsed.isJsonNull()) {
				throw ProviderException.parse("Provider returned a JSON null response");
			}
			return parsed;
		} catch (ProviderException e) {
			throw e;
		} catch (RuntimeException e) {
			throw ProviderException.parse("Provider returned invalid JSON (HTTP " + response.status() + ")");
		}
	}

	protected JsonElement postJson(String url, Map<String, String> headers, JsonElement body,
			CancellationToken cancel) throws ProviderException {
		return sendJson("POST", url, headers, body, cancel);
	}

	protected Map<String, String> jsonHeaders(String... keyValues) {
		Map<String, String> headers = new LinkedHashMap<>();
		headers.put("Content-Type", "application/json; charset=UTF-8");
		headers.put("Accept", "application/json");
		for (int i = 0; i + 1 < keyValues.length; i += 2) {
			headers.put(keyValues[i], keyValues[i + 1]);
		}
		return headers;
	}

	protected String requireString(JsonElement element, String message) throws ProviderException {
		if (element == null || !element.isJsonPrimitive()) {
			throw ProviderException.parse(message);
		}
		String value = element.getAsString();
		if (value.isBlank()) {
			throw ProviderException.parse(message);
		}
		return value;
	}

	protected static JsonObject object() {
		return new JsonObject();
	}
}
