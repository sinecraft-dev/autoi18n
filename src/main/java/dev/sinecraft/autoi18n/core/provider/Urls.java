package dev.sinecraft.autoi18n.core.provider;

import com.google.gson.Gson;

import java.net.URLEncoder;
import java.nio.charset.StandardCharsets;
import java.util.Map;

public final class Urls {
	private static final Gson GSON = new Gson();

	private Urls() {
	}

	public static String appendPath(String baseUrl, String suffix) {
		if (baseUrl == null) {
			return "";
		}
		String base = baseUrl.trim();
		String query = "";
		int queryIndex = base.indexOf('?');
		if (queryIndex >= 0) {
			query = base.substring(queryIndex);
			base = base.substring(0, queryIndex);
		}
		while (base.endsWith("/")) {
			base = base.substring(0, base.length() - 1);
		}
		String path = suffix.startsWith("/") ? suffix : "/" + suffix;
		if (!base.endsWith(path)) {
			base += path;
		}
		return base + query;
	}

	public static String appendQuery(String url, Map<String, String> params) {
		if (params == null || params.isEmpty()) {
			return url;
		}
		StringBuilder builder = new StringBuilder(url);
		char separator = url.contains("?") ? '&' : '?';
		for (Map.Entry<String, String> entry : params.entrySet()) {
			builder.append(separator);
			separator = '&';
			builder.append(encode(entry.getKey())).append('=').append(encode(entry.getValue() == null ? "" : entry.getValue()));
		}
		return builder.toString();
	}

	public static String encode(String value) {
		return URLEncoder.encode(value == null ? "" : value, StandardCharsets.UTF_8).replace("+", "%20");
	}

	public static String replacePathSegment(String url, String placeholder, String value) {
		return url.replace("{" + placeholder + "}", encode(value));
	}

	public static String jsonEscapeContent(String text) {
		String json = GSON.toJson(text == null ? "" : text);
		return json.length() >= 2 ? json.substring(1, json.length() - 1) : "";
	}

	public static String formEncode(Map<String, String> params) {
		StringBuilder builder = new StringBuilder();
		for (Map.Entry<String, String> entry : params.entrySet()) {
			if (!builder.isEmpty()) {
				builder.append('&');
			}
			builder.append(encode(entry.getKey())).append('=').append(encode(entry.getValue() == null ? "" : entry.getValue()));
		}
		return builder.toString();
	}
}
