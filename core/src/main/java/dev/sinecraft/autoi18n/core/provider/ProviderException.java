package dev.sinecraft.autoi18n.core.provider;

import dev.sinecraft.autoi18n.core.ProviderProfile;

public final class ProviderException extends Exception {
	private final String code;
	private final boolean retryable;
	private final int httpStatus;

	public ProviderException(String code, String message, boolean retryable) {
		this(code, message, retryable, 0);
	}

	public ProviderException(String code, String message, boolean retryable, int httpStatus) {
		super(message);
		this.code = code;
		this.retryable = retryable;
		this.httpStatus = httpStatus;
	}

	public String code() {
		return code;
	}

	public boolean retryable() {
		return retryable;
	}

	public int httpStatus() {
		return httpStatus;
	}

	public static ProviderException config(String message) {
		return new ProviderException("config_error", message, false);
	}

	public static ProviderException parse(String message) {
		return new ProviderException("parse_error", message, true);
	}

	public static ProviderException network(String message) {
		return new ProviderException("network_error", message, true);
	}

	public static ProviderException http(int status, String rawBody, ProviderProfile profile) {
		String body = SecretRedactor.sanitizeBody(SecretRedactor.extractErrorDetail(rawBody), profile);
		String detail = body.isBlank() ? "" : ": " + body;
		boolean retryable = status == 408 || status == 425 || status == 429 || status >= 500;
		return new ProviderException("http_error", "HTTP " + status + detail, retryable, status);
	}

	public static ProviderException cancelled() {
		return new ProviderException("cancelled", "Request cancelled", false);
	}
}
