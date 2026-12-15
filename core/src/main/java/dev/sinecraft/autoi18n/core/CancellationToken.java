package dev.sinecraft.autoi18n.core;

import java.util.concurrent.atomic.AtomicBoolean;

public final class CancellationToken {
	private final AtomicBoolean cancelled = new AtomicBoolean(false);

	public void cancel() {
		cancelled.set(true);
	}

	public boolean isCancelled() {
		return cancelled.get();
	}

	public void throwIfCancelled() {
		if (cancelled.get()) {
			throw new TranslationCancelledException();
		}
	}

	public static CancellationToken none() {
		return new CancellationToken();
	}
}
