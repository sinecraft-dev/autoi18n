package dev.sinecraft.autoi18n.core;

import dev.sinecraft.autoi18n.core.provider.ProviderException;
import dev.sinecraft.autoi18n.core.provider.TranslationItem;
import dev.sinecraft.autoi18n.core.provider.TranslationProvider;

import java.time.Clock;
import java.time.Instant;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.TreeMap;
import java.util.TreeSet;

public final class NamespaceTranslationEngine {
	private final Clock clock;

	public NamespaceTranslationEngine() {
		this(Clock.systemUTC());
	}

	public NamespaceTranslationEngine(Clock clock) {
		this.clock = clock == null ? Clock.systemUTC() : clock;
	}

	public NamespaceTranslationResult translate(String namespace, String locale, Map<String, String> source,
			Map<String, String> existingTarget, CacheFile inputCache, Map<String, String> overrides,
			ProviderProfile profile, TranslationProvider provider, AutoI18nConfig config,
			CancellationToken cancel, TranslationProgressListener listener) {
		String normalizedLocale = LocaleUtil.normalize(locale);
		CancellationToken token = cancel == null ? new CancellationToken() : cancel;
		TranslationProgressListener progressListener = listener == null ? TranslationProgressListener.NONE : listener;
		AutoI18nConfig settings = config == null ? AutoI18nConfig.defaults() : config.copy();
		CacheFile working = inputCache == null
			? new CacheFile(namespace, profile == null ? "" : profile.name, normalizedLocale)
			: inputCache.copy();
		working.namespace = namespace;
		working.provider = profile == null ? working.provider : profile.name;
		working.locale = normalizedLocale;

		EffectiveTranslations effective = EffectiveTranslations.resolve(namespace, normalizedLocale, source,
			existingTarget, working, overrides, settings.protection, settings.overwriteExistingMachineTranslations);
		String timestamp = clock.instant().toString();
		Map<String, FailureRecord> failures = new TreeMap<>();
		for (Map.Entry<String, String> invalid : effective.invalidOverrides().entrySet()) {
			failures.put(invalid.getKey(), new FailureRecord(invalid.getKey(), invalid.getValue(),
				Hashing.sha256(source.getOrDefault(invalid.getKey(), "")), timestamp));
		}
		for (String key : effective.candidateKeys()) {
			if (!failures.containsKey(key) && effective.invalidCache().containsKey(key)) {
				failures.put(key, new FailureRecord(key, effective.invalidCache().get(key),
					Hashing.sha256(source.getOrDefault(key, "")), timestamp));
			}
		}

		List<String> pending = new ArrayList<>(effective.keysNeedingApi());
		int total = effective.candidateKeys().size();
		int initialFailedCandidates = 0;
		for (String key : effective.candidateKeys()) {
			if (effective.invalidManualKeys().contains(key)) {
				initialFailedCandidates++;
			}
		}
		int resolvedCount = effective.resolved().size();
		int processed = Math.min(total, resolvedCount + initialFailedCandidates);
		int cacheHits = effective.cacheHitCount();
		int overridesResolved = effective.overrideResolvedCount();
		int translated = 0;
		int batches = 0;
		int requests = 0;
		boolean cancelled = false;
		int unprocessed = 0;

		TranslationProgress initialProgress = new TranslationProgress(processed, total, translated, failures.size(),
			cacheHits, overridesResolved, batches, requests, false, null);
		progressListener.onProgress(initialProgress);

		if (!pending.isEmpty() && token.isCancelled()) {
			cancelled = true;
			unprocessed = pending.size();
		} else if (!pending.isEmpty() && provider == null) {
			for (String key : pending) {
				failures.put(key, failure(key, "No translation provider is configured", source, timestamp));
			}
			processed = total;
		} else if (!pending.isEmpty()) {
			int batchSize = Math.max(1, settings.batchSize);
			outer:
			for (int start = 0; start < pending.size(); start += batchSize) {
				if (token.isCancelled()) {
					cancelled = true;
					unprocessed = pending.size() - start;
					break;
				}
				List<String> chunk = new ArrayList<>(pending.subList(start, Math.min(pending.size(), start + batchSize)));
				batches++;
				if (provider instanceof dev.sinecraft.autoi18n.core.provider.SingleItemTranslationProvider singleProvider) {
					for (String key : chunk) {
						if (token.isCancelled()) {
							cancelled = true;
							break outer;
						}
						String sourceText = source.getOrDefault(key, "");
						String translatedText = null;
						String failureReason = null;
						int attempts = 0;
						while (true) {
							if (token.isCancelled()) {
								cancelled = true;
								break;
							}
							try {
								if (requests > 0) {
									CancellableSleep.sleep(settings.requestDelayMs, token);
								}
							} catch (TranslationCancelledException e) {
								cancelled = true;
								break;
							}
							requests++;
							progressListener.onRequest(List.of(key));
							progressListener.onProgress(new TranslationProgress(processed, total, translated, failures.size(),
								cacheHits, overridesResolved, batches, requests, false, key));
							try {
								String rawText = singleProvider.translateItem(sourceText, AutoI18nConstants.SOURCE_LOCALE,
									normalizedLocale, token);
								if (rawText == null || rawText.isBlank()) {
									if (attempts >= settings.maxRetries) {
										failureReason = "Provider response was missing this key after "
											+ (settings.maxRetries + 1) + " attempt(s)";
										break;
									}
									attempts++;
									try {
										CancellableSleep.sleep(backoffDelay(settings.retryBackoffMs, attempts), token);
									} catch (TranslationCancelledException cancelError) {
										cancelled = true;
										break;
									}
									continue;
								}
								translatedText = rawText;
								break;
							} catch (TranslationCancelledException e) {
								cancelled = true;
								break;
							} catch (ProviderException e) {
								if (e.retryable() && attempts < settings.maxRetries) {
									attempts++;
									try {
										CancellableSleep.sleep(backoffDelay(settings.retryBackoffMs, attempts), token);
									} catch (TranslationCancelledException cancelError) {
										cancelled = true;
										break;
									}
									continue;
								}
								failureReason = "Provider error: " + e.getMessage();
								break;
							} catch (RuntimeException e) {
								String detail = e.getClass().getSimpleName()
									+ (e.getMessage() == null ? "" : ": " + e.getMessage());
								failureReason = "Unexpected provider error: " + detail;
								break;
							}
						}
						if (cancelled) {
							break outer;
						}
						if (failureReason == null) {
							ValidationResult validation = PlaceholderValidator.validate(sourceText, translatedText,
								settings.protection);
							if (!validation.valid()) {
								failureReason = "Validation failed: " + validation.summary();
							}
						}
						if (failureReason != null) {
							failures.put(key, failure(key, failureReason, source, timestamp));
							progressListener.onKey(key, null, failureReason);
							processed++;
						} else {
							CacheEntry entry = new CacheEntry();
							entry.key = key;
							entry.source = sourceText;
							entry.sourceHash = Hashing.sha256(sourceText);
							entry.translation = translatedText;
							entry.providerType = profile == null ? "" : profile.type;
							entry.model = profile == null ? "" : profile.setting("model");
							entry.origin = "machine";
							entry.updatedAt = timestamp;
							String existingText = existingTarget == null ? null : existingTarget.get(key);
							entry.replacedTargetHash = NamespaceInventory.isPresent(existingText)
								? Hashing.sha256(existingText) : null;
							working.put(entry);
							failures.remove(key);
							progressListener.onKey(key, translatedText, null);
							processed++;
							translated++;
						}
						progressListener.onCheckpoint(working, failures);
						progressListener.onProgress(new TranslationProgress(processed, total, translated, failures.size(),
							cacheHits, overridesResolved, batches, requests, false, null));
					}
					continue;
				}
				List<String> remaining = new ArrayList<>(chunk);
				int consecutiveFailures = 0;

				while (!remaining.isEmpty()) {
					if (token.isCancelled()) {
						cancelled = true;
						break outer;
					}
					try {
						if (requests > 0) {
							CancellableSleep.sleep(settings.requestDelayMs, token);
						}
					} catch (TranslationCancelledException e) {
						cancelled = true;
						break outer;
					}
					requests++;
					Map<String, String> returned;
					try {
						List<TranslationItem> items = new ArrayList<>();
						for (String key : remaining) {
							items.add(new TranslationItem(key, source.getOrDefault(key, "")));
						}
						progressListener.onRequest(List.copyOf(remaining));
						progressListener.onProgress(new TranslationProgress(processed, total, translated, failures.size(),
							cacheHits, overridesResolved, batches, requests, false, keyLabel(items)));
						Map<String, String> raw = provider.translateBatch(items, AutoI18nConstants.SOURCE_LOCALE,
							normalizedLocale, token);
						returned = raw == null ? Map.of() : raw;
					} catch (TranslationCancelledException e) {
						cancelled = true;
						break outer;
					} catch (ProviderException e) {
						if (e.retryable() && consecutiveFailures < settings.maxRetries) {
							consecutiveFailures++;
							try {
								CancellableSleep.sleep(backoffDelay(settings.retryBackoffMs, consecutiveFailures), token);
							} catch (TranslationCancelledException cancelError) {
								cancelled = true;
								break outer;
							}
							continue;
						}
						for (String key : remaining) {
							String reason = "Provider error: " + e.getMessage();
							failures.put(key, failure(key, reason, source, timestamp));
							progressListener.onKey(key, null, reason);
							processed++;
						}
						progressListener.onCheckpoint(working, failures);
						remaining.clear();
						break;
					} catch (RuntimeException e) {
						String detail = e.getClass().getSimpleName() + (e.getMessage() == null ? "" : ": " + e.getMessage());
						for (String key : remaining) {
							String reason = "Unexpected provider error: " + detail;
							failures.put(key, failure(key, reason, source, timestamp));
							progressListener.onKey(key, null, reason);
							processed++;
						}
						progressListener.onCheckpoint(working, failures);
						remaining.clear();
						break;
					}

					List<String> missing = new ArrayList<>();
					boolean madeProgress = false;
					for (String key : remaining) {
						String translatedText = returned.get(key);
						if (translatedText == null || translatedText.isBlank()) {
							missing.add(key);
							continue;
						}
						String sourceText = source.getOrDefault(key, "");
						ValidationResult validation = PlaceholderValidator.validate(sourceText, translatedText, settings.protection);
						if (!validation.valid()) {
							String reason = "Validation failed: " + validation.summary();
							failures.put(key, failure(key, reason, source, timestamp));
							progressListener.onKey(key, null, reason);
							processed++;
							madeProgress = true;
							continue;
						}
						CacheEntry entry = new CacheEntry();
						entry.key = key;
						entry.source = sourceText;
						entry.sourceHash = Hashing.sha256(sourceText);
						entry.translation = translatedText;
						entry.providerType = profile == null ? "" : profile.type;
						entry.model = profile == null ? "" : profile.setting("model");
						entry.origin = "machine";
						entry.updatedAt = timestamp;
						String existingText = existingTarget == null ? null : existingTarget.get(key);
						entry.replacedTargetHash = NamespaceInventory.isPresent(existingText) ? Hashing.sha256(existingText) : null;
						working.put(entry);
						failures.remove(key);
						progressListener.onKey(key, translatedText, null);
						processed++;
						translated++;
						madeProgress = true;
					}
					progressListener.onCheckpoint(working, failures);
					progressListener.onProgress(new TranslationProgress(processed, total, translated, failures.size(),
						cacheHits, overridesResolved, batches, requests, false, null));
					remaining = missing;
					if (remaining.isEmpty()) {
						break;
					}
					if (madeProgress) {
						consecutiveFailures = 0;
					} else {
						if (consecutiveFailures >= settings.maxRetries) {
							for (String key : remaining) {
								String reason = "Provider response was missing this key after "
									+ (settings.maxRetries + 1) + " attempt(s)";
								failures.put(key, failure(key, reason, source, timestamp));
								progressListener.onKey(key, null, reason);
								processed++;
							}
							progressListener.onCheckpoint(working, failures);
							remaining.clear();
							break;
						}
						consecutiveFailures++;
						try {
							CancellableSleep.sleep(backoffDelay(settings.retryBackoffMs, consecutiveFailures), token);
						} catch (TranslationCancelledException e) {
							cancelled = true;
							break outer;
						}
					}
				}
			}
		}

		if (cancelled) {
			unprocessed = Math.max(0, total - processed);
		}
		progressListener.onProgress(new TranslationProgress(processed, total, translated, failures.size(), cacheHits,
			overridesResolved, batches, requests, cancelled, null));
		return new NamespaceTranslationResult(namespace, normalizedLocale, working, failures, effective.candidateKeys(),
			total, cacheHits, overridesResolved, translated, failures.size(), batches, requests, resolvedCount,
			unprocessed, cancelled);
	}

	private static String keyLabel(List<TranslationItem> items) {
		if (items.isEmpty()) {
			return "";
		}
		return items.size() == 1 ? items.get(0).id() : items.get(0).id() + " (+" + (items.size() - 1) + ")";
	}

	private static FailureRecord failure(String key, String reason, Map<String, String> source, String timestamp) {
		return new FailureRecord(key, reason, Hashing.sha256(source.getOrDefault(key, "")), timestamp);
	}

	private static long backoffDelay(long base, int attempt) {
		if (base <= 0) {
			return 0;
		}
		int shift = Math.min(10, Math.max(0, attempt - 1));
		long delay = base * (1L << shift);
		return Math.min(delay, 300_000L);
	}
}
