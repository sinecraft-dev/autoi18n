package dev.sinecraft.autoi18n.core.provider;

import dev.sinecraft.autoi18n.core.CancellationToken;

public interface HttpTransport {
	HttpResponseData send(HttpRequestSpec request, CancellationToken cancel) throws ProviderException;
}
