package dev.sinecraft.autoi18n.core.provider;

import dev.sinecraft.autoi18n.core.CancellationToken;
import dev.sinecraft.autoi18n.core.TranslationCancelledException;

import java.net.InetSocketAddress;
import java.net.ProxySelector;
import java.net.URI;
import java.net.http.HttpClient;
import java.net.http.HttpRequest;
import java.net.http.HttpResponse;
import java.nio.charset.StandardCharsets;
import java.time.Duration;
import java.util.Map;
import java.util.concurrent.CompletableFuture;
import java.util.concurrent.ExecutionException;
import java.util.concurrent.TimeUnit;
import java.util.concurrent.TimeoutException;

public final class JdkHttpTransport implements HttpTransport {
	private final HttpClient client;
	private final java.util.Map<String, HttpClient> proxyClients = new java.util.concurrent.ConcurrentHashMap<>();

	public JdkHttpTransport() {
		this.client = HttpClient.newBuilder()
			.version(HttpClient.Version.HTTP_1_1)
			.followRedirects(HttpClient.Redirect.NORMAL)
			.connectTimeout(Duration.ofSeconds(20))
			.build();
	}

	private HttpClient clientFor(URI proxy) {
		if (proxy == null) {
			return client;
		}
		String key = proxy.getScheme() + "://" + proxy.getHost() + ":" + (proxy.getPort() > 0 ? proxy.getPort() : 80);
		return proxyClients.computeIfAbsent(key, ignored -> HttpClient.newBuilder()
			.version(HttpClient.Version.HTTP_1_1)
			.followRedirects(HttpClient.Redirect.NORMAL)
			.connectTimeout(Duration.ofSeconds(20))
			.proxy(ProxySelector.of(new InetSocketAddress(proxy.getHost(), proxy.getPort() > 0 ? proxy.getPort() : 80)))
			.build());
	}

	@Override
	public HttpResponseData send(HttpRequestSpec request, CancellationToken cancel) throws ProviderException {
		if (cancel != null) {
			cancel.throwIfCancelled();
		}
		CompletableFuture<HttpResponse<String>> future;
		try {
			HttpRequest.Builder builder = HttpRequest.newBuilder(request.uri())
				.timeout(Duration.ofSeconds(Math.max(1, request.timeoutSeconds())));
			for (Map.Entry<String, String> header : request.headers().entrySet()) {
				builder.header(header.getKey(), header.getValue());
			}
			HttpRequest.BodyPublisher publisher = request.body() == null
				? HttpRequest.BodyPublishers.noBody()
				: HttpRequest.BodyPublishers.ofString(request.body(), StandardCharsets.UTF_8);
			builder.method(request.method(), publisher);
			future = clientFor(request.proxy()).sendAsync(builder.build(),
				HttpResponse.BodyHandlers.ofString(StandardCharsets.UTF_8));
		} catch (IllegalArgumentException e) {
			throw ProviderException.config("Invalid HTTP request: " + safeMessage(e));
		}

		long deadline = System.nanoTime() + TimeUnit.SECONDS.toNanos(Math.max(1, request.timeoutSeconds()) + 2L);
		while (true) {
			if (cancel != null && cancel.isCancelled()) {
				future.cancel(true);
				throw new TranslationCancelledException();
			}
			try {
				HttpResponse<String> response = future.get(150, TimeUnit.MILLISECONDS);
				return new HttpResponseData(response.statusCode(), response.body(), response.headers().map());
			} catch (TimeoutException ignored) {
				if (System.nanoTime() >= deadline) {
					future.cancel(true);
					throw ProviderException.network("Request timed out after " + request.timeoutSeconds() + "s");
				}
			} catch (InterruptedException e) {
				future.cancel(true);
				Thread.currentThread().interrupt();
				throw new TranslationCancelledException();
			} catch (ExecutionException e) {
				Throwable cause = e.getCause() == null ? e : e.getCause();
				if (cause instanceof java.net.http.HttpTimeoutException) {
					throw ProviderException.network("Request timed out after " + request.timeoutSeconds() + "s");
				}
				throw ProviderException.network("Network error (" + cause.getClass().getSimpleName() + "): " + safeMessage(cause));
			}
		}
	}

	private static String safeMessage(Throwable error) {
		String message = error.getMessage();
		if (message == null || message.isBlank()) {
			return error.getClass().getSimpleName();
		}
		message = message.replaceAll("[\\r\\n]+", " ").trim();
		return message.length() > 200 ? message.substring(0, 200) + "..." : message;
	}

	public static URI parseUri(String value) throws ProviderException {
		try {
			URI uri = URI.create(value);
			if (uri.getScheme() == null || uri.getHost() == null
				|| (!"https".equalsIgnoreCase(uri.getScheme()) && !"http".equalsIgnoreCase(uri.getScheme()))) {
				throw ProviderException.config("URL must be an absolute http(s) URL");
			}
			return uri;
		} catch (IllegalArgumentException e) {
			throw ProviderException.config("Invalid URL");
		}
	}

	public static String hostHeader(URI uri) {
		int port = uri.getPort();
		return port == -1 ? uri.getHost() : uri.getHost() + ":" + port;
	}
}
