package dev.sinecraft.autoi18n.core;

import java.util.Map;
import java.util.Set;
import java.util.TreeMap;
import java.util.TreeSet;

public final class NamespaceTranslationResult {
	private final String namespace;
	private final String locale;
	private final CacheFile cache;
	private final Map<String, FailureRecord> failures;
	private final Set<String> clearedFailureKeys;
	private final int candidates;
	private final int cacheHits;
	private final int overridesResolved;
	private final int translated;
	private final int failed;
	private final int batches;
	private final int requests;
	private final int initialResolved;
	private final int unprocessed;
	private final boolean cancelled;

	public NamespaceTranslationResult(String namespace, String locale, CacheFile cache,
			Map<String, FailureRecord> failures, Set<String> clearedFailureKeys, int candidates, int cacheHits,
			int overridesResolved, int translated, int failed, int batches, int requests, int initialResolved,
			int unprocessed, boolean cancelled) {
		this.namespace = namespace;
		this.locale = locale;
		this.cache = cache;
		this.failures = java.util.Collections.unmodifiableMap(new TreeMap<>(failures));
		this.clearedFailureKeys = java.util.Collections.unmodifiableSet(new TreeSet<>(clearedFailureKeys));
		this.candidates = candidates;
		this.cacheHits = cacheHits;
		this.overridesResolved = overridesResolved;
		this.translated = translated;
		this.failed = failed;
		this.batches = batches;
		this.requests = requests;
		this.initialResolved = initialResolved;
		this.unprocessed = unprocessed;
		this.cancelled = cancelled;
	}

	public String namespace() {
		return namespace;
	}

	public String locale() {
		return locale;
	}

	public CacheFile cache() {
		return cache;
	}

	public Map<String, FailureRecord> failures() {
		return failures;
	}

	public Set<String> clearedFailureKeys() {
		return clearedFailureKeys;
	}

	public int candidates() {
		return candidates;
	}

	public int cacheHits() {
		return cacheHits;
	}

	public int overridesResolved() {
		return overridesResolved;
	}

	public int translated() {
		return translated;
	}

	public int failed() {
		return failed;
	}

	public int batches() {
		return batches;
	}

	public int requests() {
		return requests;
	}

	public int initialResolved() {
		return initialResolved;
	}

	public int unprocessed() {
		return unprocessed;
	}

	public boolean cancelled() {
		return cancelled;
	}
}
