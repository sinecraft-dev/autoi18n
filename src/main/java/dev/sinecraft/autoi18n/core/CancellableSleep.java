package dev.sinecraft.autoi18n.core;

public final class CancellableSleep {
	private CancellableSleep() {
	}

	public static void sleep(long millis, CancellationToken token) {
		if (millis <= 0) {
			if (token != null) {
				token.throwIfCancelled();
			}
			return;
		}
		long deadline = System.nanoTime() + millis * 1_000_000L;
		while (true) {
			if (token != null) {
				token.throwIfCancelled();
			}
			long remainingNanos = deadline - System.nanoTime();
			if (remainingNanos <= 0) {
				return;
			}
			long sliceMillis = Math.max(1L, Math.min(50L, remainingNanos / 1_000_000L));
			try {
				Thread.sleep(sliceMillis);
			} catch (InterruptedException e) {
				Thread.currentThread().interrupt();
				throw new TranslationCancelledException();
			}
		}
	}
}
