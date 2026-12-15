package dev.sinecraft.autoi18n.core.provider;

import java.util.List;
import java.util.Map;

public record HttpResponseData(int status, String body, Map<String, List<String>> headers) {
	public HttpResponseData {
		body = body == null ? "" : body;
		headers = headers == null ? Map.of() : Map.copyOf(headers);
	}

	public boolean successful() {
		return status >= 200 && status < 300;
	}
}
