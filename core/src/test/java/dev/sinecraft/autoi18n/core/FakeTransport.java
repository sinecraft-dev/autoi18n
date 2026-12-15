package dev.sinecraft.autoi18n.core;

import dev.sinecraft.autoi18n.core.provider.HttpRequestSpec;
import dev.sinecraft.autoi18n.core.provider.HttpResponseData;
import dev.sinecraft.autoi18n.core.provider.HttpTransport;
import dev.sinecraft.autoi18n.core.provider.ProviderException;

import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import java.util.function.Function;

final class FakeTransport implements HttpTransport {
	final List<HttpRequestSpec> requests = new ArrayList<>();
	private final Function<HttpRequestSpec, HttpResponseData> responder;

	FakeTransport(Function<HttpRequestSpec, HttpResponseData> responder) {
		this.responder = responder;
	}

	FakeTransport(String responseBody) {
		this(request -> json(responseBody));
	}

	@Override
	public HttpResponseData send(HttpRequestSpec request, CancellationToken cancel) throws ProviderException {
		requests.add(request);
		if (cancel != null) {
			cancel.throwIfCancelled();
		}
		return responder.apply(request);
	}

	static HttpResponseData json(String body) {
		return new HttpResponseData(200, body, Map.of());
	}

	static HttpResponseData status(int status, String body) {
		return new HttpResponseData(status, body, Map.of());
	}
}
