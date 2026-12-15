package dev.sinecraft.autoi18n.client;

import dev.sinecraft.autoi18n.core.TranslationProgress;
import net.minecraft.network.chat.Component;

public final class RuntimeStatus {
	public enum Phase {
		IDLE,
		SCANNING,
		TRANSLATING,
		EXPORTING,
		RELOADING,
		TESTING,
		DONE,
		FAILED,
		CANCELLED
	}

	public final Phase phase;
	public final Component message;
	public final String lastError;
	public final boolean busy;
	public final boolean cancellable;
	public final TranslationProgress progress;
	public final String currentNamespace;
	public final int namespaceIndex;
	public final int namespaceTotal;
	public final int totalTranslated;
	public final int totalFailed;
	public final int totalCacheHits;
	public final int totalRequests;
	public final String providerName;

	private RuntimeStatus(Builder builder) {
		this.phase = builder.phase;
		this.message = builder.message;
		this.lastError = builder.lastError;
		this.busy = builder.busy;
		this.cancellable = builder.cancellable;
		this.progress = builder.progress;
		this.currentNamespace = builder.currentNamespace;
		this.namespaceIndex = builder.namespaceIndex;
		this.namespaceTotal = builder.namespaceTotal;
		this.totalTranslated = builder.totalTranslated;
		this.totalFailed = builder.totalFailed;
		this.totalCacheHits = builder.totalCacheHits;
		this.totalRequests = builder.totalRequests;
		this.providerName = builder.providerName;
	}

	public static RuntimeStatus idle(Component message) {
		return builder().phase(Phase.IDLE).message(message).lastError("").build();
	}

	public Builder toBuilder() {
		return new Builder()
			.phase(phase).message(message).lastError(lastError).busy(busy).cancellable(cancellable)
			.progress(progress).currentNamespace(currentNamespace).namespaceIndex(namespaceIndex)
			.namespaceTotal(namespaceTotal).totalTranslated(totalTranslated).totalFailed(totalFailed)
			.totalCacheHits(totalCacheHits).totalRequests(totalRequests).providerName(providerName);
	}

	public static Builder builder() {
		return new Builder();
	}

	public static final class Builder {
		private Phase phase = Phase.IDLE;
		private Component message = Component.empty();
		private String lastError = "";
		private boolean busy;
		private boolean cancellable;
		private TranslationProgress progress;
		private String currentNamespace = "";
		private int namespaceIndex;
		private int namespaceTotal;
		private int totalTranslated;
		private int totalFailed;
		private int totalCacheHits;
		private int totalRequests;
		private String providerName = "";

		public Builder phase(Phase value) {
			this.phase = value;
			return this;
		}

		public Builder message(Component value) {
			this.message = value == null ? Component.empty() : value;
			return this;
		}

		public Builder lastError(String value) {
			this.lastError = value == null ? "" : value;
			return this;
		}

		public Builder busy(boolean value) {
			this.busy = value;
			return this;
		}

		public Builder cancellable(boolean value) {
			this.cancellable = value;
			return this;
		}

		public Builder progress(TranslationProgress value) {
			this.progress = value;
			return this;
		}

		public Builder currentNamespace(String value) {
			this.currentNamespace = value == null ? "" : value;
			return this;
		}

		public Builder namespaceIndex(int value) {
			this.namespaceIndex = value;
			return this;
		}

		public Builder namespaceTotal(int value) {
			this.namespaceTotal = value;
			return this;
		}

		public Builder totalTranslated(int value) {
			this.totalTranslated = value;
			return this;
		}

		public Builder totalFailed(int value) {
			this.totalFailed = value;
			return this;
		}

		public Builder totalCacheHits(int value) {
			this.totalCacheHits = value;
			return this;
		}

		public Builder totalRequests(int value) {
			this.totalRequests = value;
			return this;
		}

		public Builder providerName(String value) {
			this.providerName = value == null ? "" : value;
			return this;
		}

		public RuntimeStatus build() {
			return new RuntimeStatus(this);
		}
	}
}
