package dev.sinecraft.autoi18n.core.provider;

import java.net.URI;
import java.util.Map;

public record HttpRequestSpec(String method, URI uri, Map<String, String> headers, String body, int timeoutSeconds) {
	public HttpRequestSpec {
		headers = Map.copyOf(headers == null ? Map.of() : headers);
	}
}
