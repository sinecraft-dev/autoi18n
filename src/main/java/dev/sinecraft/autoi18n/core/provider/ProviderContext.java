package dev.sinecraft.autoi18n.core.provider;

public record ProviderContext(HttpTransport transport, int timeoutSeconds, long requestDelayMs) {
	public ProviderContext {
		transport = transport == null ? new JdkHttpTransport() : transport;
		timeoutSeconds = Math.max(1, timeoutSeconds);
		requestDelayMs = Math.max(0L, requestDelayMs);
	}
}
