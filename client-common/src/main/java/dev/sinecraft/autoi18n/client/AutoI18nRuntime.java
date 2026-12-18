package dev.sinecraft.autoi18n.client;

import dev.sinecraft.autoi18n.core.AutoI18nConfig;
import dev.sinecraft.autoi18n.core.AutoI18nConstants;
import dev.sinecraft.autoi18n.core.AutoI18nPaths;
import dev.sinecraft.autoi18n.core.CacheFile;
import dev.sinecraft.autoi18n.core.CacheStore;
import dev.sinecraft.autoi18n.core.ConfigStore;
import dev.sinecraft.autoi18n.core.CoverageStats;
import dev.sinecraft.autoi18n.core.EffectiveTranslations;
import dev.sinecraft.autoi18n.core.ExportReport;
import dev.sinecraft.autoi18n.core.Exporter;
import dev.sinecraft.autoi18n.core.FailureRecord;
import dev.sinecraft.autoi18n.core.FailureStore;
import dev.sinecraft.autoi18n.core.GeneratedPackBuilder;
import dev.sinecraft.autoi18n.core.JsonSupport;
import dev.sinecraft.autoi18n.core.LanguageInventory;
import dev.sinecraft.autoi18n.core.LocaleUtil;
import dev.sinecraft.autoi18n.core.ModRoot;
import dev.sinecraft.autoi18n.core.NamespaceInventory;
import dev.sinecraft.autoi18n.core.NamespaceTranslationEngine;
import dev.sinecraft.autoi18n.core.NamespaceTranslationResult;
import dev.sinecraft.autoi18n.core.OverrideStore;
import dev.sinecraft.autoi18n.core.ProviderProfile;
import dev.sinecraft.autoi18n.core.RuntimeTranslations;
import dev.sinecraft.autoi18n.core.TranslationProgress;
import dev.sinecraft.autoi18n.core.TranslationProgressListener;
import dev.sinecraft.autoi18n.core.TranslationWatch;
import dev.sinecraft.autoi18n.core.CancellationToken;
import dev.sinecraft.autoi18n.core.provider.JdkHttpTransport;
import dev.sinecraft.autoi18n.core.provider.ProviderContext;
import dev.sinecraft.autoi18n.core.provider.ProviderException;
import dev.sinecraft.autoi18n.core.provider.ProviderRateLimits;
import dev.sinecraft.autoi18n.core.provider.ProviderRegistry;
import dev.sinecraft.autoi18n.core.provider.SecretRedactor;
import dev.sinecraft.autoi18n.core.provider.TranslationItem;
import dev.sinecraft.autoi18n.core.provider.TranslationProvider;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;

import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.Collections;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.TreeMap;
import java.util.TreeSet;
import java.util.concurrent.CompletionException;
import java.util.concurrent.ConcurrentHashMap;
import java.util.concurrent.ConcurrentLinkedDeque;
import java.util.concurrent.ConcurrentLinkedQueue;
import java.util.concurrent.ExecutionException;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;
import java.util.concurrent.atomic.AtomicBoolean;
import java.util.concurrent.atomic.AtomicInteger;
import java.util.function.Consumer;

/**
 * Minecraft-agnostic client runtime shared by every loader and Minecraft version adapter.
 * All Minecraft-specific work goes through {@link ClientPlatform}.
 */
public final class AutoI18nRuntime {
	private static final Logger LOGGER = LoggerFactory.getLogger("autoi18n");
	private static final ExecutorService WORKER = Executors.newSingleThreadExecutor(runnable -> {
		Thread thread = new Thread(runnable, "autoi18n-worker");
		thread.setDaemon(true);
		return thread;
	});
	private static final ExecutorService CHAT_WORKER = Executors.newSingleThreadExecutor(runnable -> {
		Thread thread = new Thread(runnable, "autoi18n-chat");
		thread.setDaemon(true);
		return thread;
	});
	private static final ChatTranslationService CHAT_TRANSLATION = new ChatTranslationService(CHAT_WORKER,
		AutoI18nRuntime::enqueueUi);
	private static final ConcurrentLinkedQueue<Runnable> UI_QUEUE = new ConcurrentLinkedQueue<>();
	private static final AtomicBoolean BUSY = new AtomicBoolean(false);
	private static final AtomicInteger SUPPRESSED_RELOADS = new AtomicInteger();
	private static final AtomicBoolean PENDING_EXTERNAL_RELOAD_CHECK = new AtomicBoolean();
	private static final AtomicBoolean PENDING_PACK_REBUILD = new AtomicBoolean();
	private static final AtomicInteger REVISION = new AtomicInteger();
	private static final NamespaceTranslationEngine ENGINE = new NamespaceTranslationEngine();
	private static final long SMOKE_TEST_TICKS = parseLongEnvironment("AUTOI18N_SMOKE_TEST_TICKS", 0L);
	private static final boolean SMOKE_TEST_SCREEN = "1".equals(System.getenv("AUTOI18N_SMOKE_TEST_SCREEN"));
	private static final int TRANSLATION_WATCH_INTERVAL_TICKS = 20;

	private static volatile boolean initialized;
	private static volatile ClientPlatform platform;
	private static volatile AutoI18nPaths paths;
	private static volatile AutoI18nConfig config = AutoI18nConfig.defaults();
	private static volatile CacheStore cacheStore;
	private static volatile OverrideStore overrideStore;
	private static volatile FailureStore failureStore;
	private static volatile GeneratedPackBuilder packBuilder;
	private static volatile Exporter exporter;
	private static volatile LanguageInventory inventory = LanguageInventory.empty();
	private static volatile RuntimeStatus status = RuntimeStatus.idle(LocalizedText.literal(""));
	private static volatile ExportReport lastReport;
	private static volatile String configWarning = "";
	private static volatile CancellationToken currentCancel;
	private static volatile boolean startupScanStarted;
	private static volatile boolean startupScanFinished;
	private static volatile boolean pendingOpenConfig;
	private static volatile String translationWatchFingerprint = "";
	private static int translationWatchTicks;
	private static volatile Set<String> lastInjectedKeys = Collections.emptySet();
	private static final ConcurrentLinkedDeque<LocalizedText> LIVE_ACTIVITY = new ConcurrentLinkedDeque<>();
	private static final ConcurrentHashMap<String, Set<String>> LIVE_TRANSLATED = new ConcurrentHashMap<>();
	private static final int LIVE_ACTIVITY_LIMIT = 60;
	private static final java.util.concurrent.atomic.AtomicLong LAST_LIVE_CHAT = new java.util.concurrent.atomic.AtomicLong();
	private static final long LIVE_CHAT_INTERVAL_MS = 1000L;
	private static int smokeTicks;
	private static int smokeTabsVisited;
	private static int smokeScreenOpenTick = -1;
	private static boolean smokeDone;

	@FunctionalInterface
	private interface Job {
		Runnable run() throws Exception;
	}

	private AutoI18nRuntime() {
	}

	public static synchronized void initialize(ClientPlatform clientPlatform) {
		platform = clientPlatform;
		if (initialized) {
			return;
		}
		AutoI18nPaths newPaths = new AutoI18nPaths(clientPlatform.gameDirectory());
		ConfigStore.LoadResult loaded = ConfigStore.load(newPaths.configFile());
		paths = newPaths;
		config = loaded.config();
		configWarning = loaded.warning() == null ? "" : loaded.warning();
		status = RuntimeStatus.idle(LocalizedText.of("autoi18n.status.idle"));
		cacheStore = new CacheStore(newPaths);
		overrideStore = new OverrideStore(newPaths);
		failureStore = new FailureStore(newPaths);
		packBuilder = new GeneratedPackBuilder(newPaths, cacheStore, overrideStore);
		exporter = new Exporter(newPaths, cacheStore, overrideStore, failureStore);
		try {
			GeneratedPackBuilder.ensurePackMeta(newPaths.generatedDirectory());
		} catch (IOException e) {
			configWarning = appendWarning(configWarning, "Could not prepare generated resource pack directory");
			LOGGER.warn("AutoI18n could not prepare generated pack directory ({})", e.getClass().getSimpleName());
		}
		lastReport = loadLastReport(loaded.config());
		if (!configWarning.isBlank()) {
			LOGGER.warn("AutoI18n configuration warning: {}", configWarning);
		}
		initialized = true;
		REVISION.incrementAndGet();
		LOGGER.info("AutoI18n {} runtime initialized", AutoI18nConstants.VERSION);
	}

	public static ClientPlatform platform() {
		return platform;
	}

	public static void onClientTick() {
		if (!initialized) {
			return;
		}
		if (pendingOpenConfig) {
			ClientPlatform client = platform;
			if (client != null && client.isClientReady()) {
				pendingOpenConfig = false;
				client.openConfigScreen();
			}
		}
		drainUiQueue();
		if (!startupScanStarted) {
			startupScanStarted = true;
			AutoI18nConfig snapshot = config;
			startScan(snapshot.autoTranslateOnStartup, "startup");
		}
		tickSmokeTest();
		tickTranslationWatch();
	}

	private static void tickTranslationWatch() {
		if (BUSY.get() || paths == null) {
			return;
		}
		if (++translationWatchTicks < TRANSLATION_WATCH_INTERVAL_TICKS) {
			return;
		}
		translationWatchTicks = 0;
		String fingerprint = TranslationWatch.fingerprint(paths);
		String previous = translationWatchFingerprint;
		if (previous.isEmpty()) {
			translationWatchFingerprint = fingerprint;
			return;
		}
		if (!fingerprint.equals(previous)) {
			translationWatchFingerprint = fingerprint;
			LOGGER.info("AutoI18n detected external changes in cache/override files; rebuilding the runtime pack");
			startPackRebuild(true);
		}
	}

	private static long parseLongEnvironment(String name, long fallback) {
		String raw = System.getenv(name);
		if (raw == null || raw.isBlank()) {
			return fallback;
		}
		try {
			return Long.parseLong(raw.trim());
		} catch (NumberFormatException e) {
			return fallback;
		}
	}

	/**
	 * Optional developer smoke-test hook: with AUTOI18N_SMOKE_TEST_TICKS set, waits until the scan
	 * and any triggered resource reload settle, optionally opens the config screen and cycles its
	 * tabs, logs the active pack/language state and stops the client. Dormant in normal launches.
	 */
	private static void tickSmokeTest() {
		ClientPlatform client = platform;
		if (SMOKE_TEST_TICKS <= 0 || smokeDone || !initialized || client == null || !client.isClientReady()
			|| !startupScanFinished || BUSY.get() || SUPPRESSED_RELOADS.get() > 0
			|| status.phase == RuntimeStatus.Phase.RELOADING || PENDING_PACK_REBUILD.get()
			|| PENDING_EXTERNAL_RELOAD_CHECK.get()) {
			return;
		}
		if (SMOKE_TEST_SCREEN) {
			if (smokeScreenOpenTick < 0 && smokeTicks >= 10 && client.smokeScreenReady()) {
				client.openConfigScreen();
				smokeScreenOpenTick = smokeTicks;
				LOGGER.info("AutoI18n smoke test: opened config screen");
			} else if (smokeScreenOpenTick >= 0) {
				int sinceOpen = smokeTicks - smokeScreenOpenTick;
				int tabIndex = sinceOpen == 12 ? 1 : sinceOpen == 24 ? 2 : sinceOpen == 36 ? 3 : sinceOpen == 48 ? 0 : -1;
				if (tabIndex >= 0 && client.switchConfigTabForSmoke(tabIndex)) {
					smokeTabsVisited++;
					LOGGER.info("AutoI18n smoke test: switched config tab index {}", tabIndex);
				}
			} else if (smokeTicks > 0 && smokeTicks % 20 == 0) {
				LOGGER.info("AutoI18n smoke test: waiting for title screen (tick={}, screen={})",
					smokeTicks, client.smokeScreenName());
			}
		}
		smokeTicks++;
		boolean uiSmokePending = SMOKE_TEST_SCREEN && smokeTabsVisited < 4 && smokeTicks < SMOKE_TEST_TICKS + 200;
		if (smokeTicks < SMOKE_TEST_TICKS || uiSmokePending) {
			return;
		}
		smokeDone = true;
		String key = System.getenv().getOrDefault("AUTOI18N_SMOKE_TEST_KEY", "");
		String expected = System.getenv().getOrDefault("AUTOI18N_SMOKE_TEST_EXPECT", "");
		String actual = key.isEmpty() ? "" : client.languageValue(key);
		LOGGER.info("AutoI18n smoke test: target={} namespaces={} generatedPackSelected={} key={} actual={} expected={} match={} screenSmoke={} tabsVisited={}",
			effectiveTargetLocale(), inventory.namespaces().size(), client.generatedPackSelected(), key,
			actual.replace("\n", "\\n"), expected.replace("\n", "\\n"), actual.equals(expected),
			SMOKE_TEST_SCREEN, smokeTabsVisited);
		client.stopClientForSmoke();
	}

	private static void drainUiQueue() {
		Runnable task;
		int processed = 0;
		while (processed < 64 && (task = UI_QUEUE.poll()) != null) {
			processed++;
			try {
				task.run();
			} catch (RuntimeException e) {
				LOGGER.warn("AutoI18n UI callback failed ({})", e.getClass().getSimpleName());
			}
		}
	}

	public static void enqueueUi(Runnable task) {
		if (task != null) {
			UI_QUEUE.add(task);
		}
	}

	private static void publishStatus(RuntimeStatus newStatus) {
		status = newStatus;
		REVISION.incrementAndGet();
	}

	private static void publishFailure(String safeError) {
		publishStatus(RuntimeStatus.builder().phase(RuntimeStatus.Phase.FAILED)
			.message(LocalizedText.of("autoi18n.status.failed")).lastError(safeError).build());
	}

	private static String safeError(Throwable error, ProviderProfile profile) {
		Throwable cause = error;
		while ((cause instanceof CompletionException || cause instanceof ExecutionException) && cause.getCause() != null) {
			cause = cause.getCause();
		}
		String message = cause.getMessage();
		if (message == null || message.isBlank()) {
			message = cause.getClass().getSimpleName();
		}
		message = message.replaceAll("[\\r\\n\\t]+", " ").trim();
		message = SecretRedactor.sanitize(message, profile);
		message = message.replaceAll("(?i)Bearer\\s+[A-Za-z0-9._~+/=-]+", "Bearer ***");
		return message.length() > 280 ? message.substring(0, 280) + "..." : message;
	}

	private static boolean submitOperation(RuntimeStatus.Phase startPhase, LocalizedText startMessage,
			CancellationToken token, String providerName, Job job) {
		if (!initialized) {
			return false;
		}
		if (!BUSY.compareAndSet(false, true)) {
			return false;
		}
		currentCancel = token;
		publishStatus(RuntimeStatus.builder().phase(startPhase).message(startMessage).busy(true)
			.cancellable(token != null).providerName(providerName == null ? "" : providerName).build());
		WORKER.execute(() -> {
			try {
				Runnable completion = job.run();
				enqueueUi(() -> {
					BUSY.set(false);
					currentCancel = null;
					try {
						if (completion != null) {
							completion.run();
						}
					} catch (RuntimeException e) {
						String safe = safeError(e, config.activeProfile());
						LOGGER.warn("AutoI18n completion callback failed ({})", e.getClass().getSimpleName());
						publishFailure(safe);
					}
					REVISION.incrementAndGet();
					runPendingAfterOperation();
				});
			} catch (Throwable error) {
				String safe = safeError(error, config.activeProfile());
				LOGGER.warn("AutoI18n background operation failed ({})", error.getClass().getSimpleName());
				enqueueUi(() -> {
					BUSY.set(false);
					currentCancel = null;
					publishFailure(safe);
					notifyUser(LocalizedText.of("autoi18n.toast.operation_failed.title"),
						LocalizedText.of("autoi18n.toast.operation_failed.message", safe));
					REVISION.incrementAndGet();
					runPendingAfterOperation();
				});
			}
		});
		return true;
	}

	private static void runPendingAfterOperation() {
		if (!initialized || BUSY.get()) {
			return;
		}
		if (PENDING_PACK_REBUILD.compareAndSet(true, false)) {
			startPackRebuild(false);
			return;
		}
		if (PENDING_EXTERNAL_RELOAD_CHECK.compareAndSet(true, false) && config.autoTranslateAfterReload) {
			if (!startScan(true, "reload")) {
				PENDING_EXTERNAL_RELOAD_CHECK.set(true);
			}
		}
	}

	private static void rejectBusy() {
		notifyUser(LocalizedText.of("autoi18n.toast.busy.title"), LocalizedText.of("autoi18n.toast.busy.message"));
	}

	private static String gameLocale() {
		ClientPlatform client = platform;
		if (client != null) {
			String selected = client.gameLocale();
			if (selected != null && !selected.isBlank()) {
				return selected;
			}
		}
		return AutoI18nConstants.SOURCE_LOCALE;
	}

	public static String effectiveTargetLocale() {
		return config.effectiveTargetLocale(gameLocale());
	}

	private static String activeProviderName(AutoI18nConfig snapshot) {
		ProviderProfile profile = snapshot.activeProfile();
		return profile == null ? snapshot.activeProvider : profile.name;
	}

	public static String activeProviderName() {
		return activeProviderName(config);
	}

	public static boolean startScan(boolean autoTranslate, String reason) {
		if (!initialized) {
			return false;
		}
		AutoI18nConfig snapshot = config.copy();
		String providerName = activeProviderName(snapshot);
		String target = snapshot.effectiveTargetLocale(gameLocale());
		return submitOperation(RuntimeStatus.Phase.SCANNING, LocalizedText.of("autoi18n.status.scanning"),
			null, providerName, () -> {
				ClientPlatform client = platform;
				List<ModRoot> roots = client == null ? List.of() : client.scanMods();
				LanguageInventory fresh = dev.sinecraft.autoi18n.core.LanguageScanner.scan(roots);
				GeneratedPackBuilder.Result pack = packBuilder.rebuild(fresh, snapshot, target, providerName);
				return () -> {
					inventory = fresh;
					startupScanFinished = true;
					lastInjectedKeys = Collections.emptySet();
					int missing = fresh.missingKeyCount(target);
					LOGGER.info("AutoI18n scanned {} mods and {} namespaces; {} missing key(s) for {}",
						fresh.mods().size(), fresh.namespaces().size(), missing, target);
					REVISION.incrementAndGet();
					if (autoTranslate && missing > 0) {
						startTranslate("all");
						return;
					}
					publishStatus(RuntimeStatus.idle(LocalizedText.of("autoi18n.status.scan_done",
						fresh.namespaces().size(), fresh.mods().size(), missing, target)));
					if ("startup".equals(reason) && missing > 0) {
						notifyUser(LocalizedText.of("autoi18n.toast.scan_done.title"),
							LocalizedText.of("autoi18n.toast.missing_found", missing, target));
					}
					boolean needsReload = pack.changed();
					if (!needsReload) {
						try {
							needsReload = !RuntimeTranslations.merged(fresh, snapshot, target, providerName,
								cacheStore, overrideStore).isEmpty();
						} catch (IOException e) {
							LOGGER.debug("AutoI18n could not resolve runtime translations after scan ({})",
								e.getClass().getSimpleName());
						}
					}
					if (needsReload) {
						reloadResourcesInternal(false);
					}
				};
			});
	}

	public static boolean startTranslate(String namespaceOrAll) {
		if (!initialized) {
			return false;
		}
		if (BUSY.get()) {
			rejectBusy();
			return false;
		}
		LIVE_ACTIVITY.clear();
		LIVE_TRANSLATED.clear();
		AutoI18nConfig snapshot = config.copy();
		String requested = namespaceOrAll == null || namespaceOrAll.isBlank() ? "all" : namespaceOrAll.trim();
		List<NamespaceInventory> targets = new ArrayList<>();
		if ("all".equalsIgnoreCase(requested)) {
			for (NamespaceInventory namespace : inventory.namespaces().values()) {
				if (namespace.hasEnUs()) {
					targets.add(namespace);
				}
			}
		} else {
			NamespaceInventory namespace = inventory.namespace(requested);
			if (namespace == null || !namespace.hasEnUs()) {
				String detail = "Namespace '" + requested + "' was not found or has no en_us lang file";
				publishFailure(detail);
				notifyUser(LocalizedText.of("autoi18n.toast.translate_failed.title"), LocalizedText.literal(detail));
				return false;
			}
			targets.add(namespace);
		}
		if (targets.isEmpty()) {
			publishStatus(RuntimeStatus.idle(LocalizedText.of("autoi18n.status.nothing_to_translate")));
			notifyUser(LocalizedText.of("autoi18n.toast.nothing_to_translate.title"),
				LocalizedText.of("autoi18n.toast.nothing_to_translate.message"));
			return false;
		}
		ProviderProfile profile = snapshot.activeProfile();
		if (profile == null) {
			String detail = "No translation provider profile is configured";
			publishFailure(detail);
			notifyUser(LocalizedText.of("autoi18n.toast.translate_failed.title"), LocalizedText.literal(detail));
			return false;
		}
		String locale = snapshot.effectiveTargetLocale(gameLocale());
		CancellationToken token = new CancellationToken();
		String providerName = profile.name;
		return submitOperation(RuntimeStatus.Phase.TRANSLATING,
			LocalizedText.of("autoi18n.status.translating", "…", 0, targets.size(), providerName),
			token, providerName, () -> {
				int namespaceTotal = targets.size();
				int totalTranslated = 0;
				int totalFailed = 0;
				int totalCacheHits = 0;
				int totalRequests = 0;
				int totalCandidates = 0;
				boolean cancelled = false;
				long providerDelay = ProviderRateLimits.requestDelayMs(profile, snapshot.requestDelayMs);
				AutoI18nConfig engineConfig = snapshot.copy();
				engineConfig.requestDelayMs = providerDelay;
				// Effective concurrency: global device cap and the active provider's own limit.
				int concurrency = Math.max(1, Math.min(
					Math.min(snapshot.maxConcurrency, ProviderRateLimits.concurrency(profile)), namespaceTotal));
				if (concurrency > 1) {
					int progressTotal = 0;
					for (NamespaceInventory namespace : targets) {
						progressTotal += Math.max(0, namespace.stats(locale).missingKeys());
					}
					final int progressTotalKeys = Math.max(1, progressTotal);
					AtomicInteger nextNamespace = new AtomicInteger();
					AtomicInteger processedTotal = new AtomicInteger();
					AtomicInteger translatedTotal = new AtomicInteger();
					AtomicInteger failedTotal = new AtomicInteger();
					AtomicInteger cacheHitTotal = new AtomicInteger();
					AtomicInteger overridesTotal = new AtomicInteger();
					AtomicInteger batchesTotal = new AtomicInteger();
					AtomicInteger requestsTotal = new AtomicInteger();
					AtomicInteger candidatesTotal = new AtomicInteger();
					AtomicBoolean cancelledFlag = new AtomicBoolean();
					java.util.concurrent.atomic.AtomicReference<Throwable> firstError = new java.util.concurrent.atomic.AtomicReference<>();
					Object ioLock = new Object();
					AtomicInteger threadSeq = new AtomicInteger();
					ExecutorService pool = Executors.newFixedThreadPool(concurrency, runnable -> {
						Thread thread = new Thread(runnable, "autoi18n-worker-" + threadSeq.incrementAndGet());
						thread.setDaemon(true);
						return thread;
					});
					Runnable worker = () -> {
						try {
						ProviderContext context = new ProviderContext(new JdkHttpTransport(), snapshot.timeoutSeconds,
							providerDelay);
						TranslationProvider provider = ProviderRegistry.builtin().create(profile, context);
						while (!token.isCancelled() && firstError.get() == null) {
							int i = nextNamespace.getAndIncrement();
							if (i >= targets.size()) {
								break;
							}
							NamespaceInventory namespace = targets.get(i);
							final int index = i + 1;
							final String nsName = namespace.namespace();
							publishStatus(parallelTranslationStatus(new TranslationProgress(0, 0, 0, 0, 0, 0, 0, 0, false, null),
								nsName, index, namespaceTotal, processedTotal.get(), progressTotalKeys, translatedTotal.get(),
								failedTotal.get(), cacheHitTotal.get(), overridesTotal.get(), batchesTotal.get(),
								requestsTotal.get(), providerName));
							CacheFile cache = cacheStore.load(providerName, locale, nsName);
							Map<String, String> overrides = overrideStore.load(locale, nsName);
							int[] previous = new int[7];
							try {
								NamespaceTranslationResult result = ENGINE.translate(nsName, locale, namespace.enUs(),
									namespace.language(locale), cache, overrides, profile, provider, engineConfig, token,
									new TranslationProgressListener() {
										@Override
										public void onProgress(TranslationProgress progress) {
											if (token.isCancelled()) {
												return;
											}
											int deltaProcessed = Math.max(0, progress.processed() - previous[0]);
											int deltaTranslated = Math.max(0, progress.translated() - previous[1]);
											int deltaFailed = progress.failed() - previous[2];
											int deltaCacheHits = Math.max(0, progress.cacheHits() - previous[3]);
											int deltaOverrides = Math.max(0, progress.overridesResolved() - previous[4]);
											int deltaBatches = Math.max(0, progress.batches() - previous[5]);
											int deltaRequests = Math.max(0, progress.requests() - previous[6]);
											previous[0] = progress.processed();
											previous[1] = progress.translated();
											previous[2] = progress.failed();
											previous[3] = progress.cacheHits();
											previous[4] = progress.overridesResolved();
											previous[5] = progress.batches();
											previous[6] = progress.requests();
											processedTotal.addAndGet(deltaProcessed);
											translatedTotal.addAndGet(deltaTranslated);
											failedTotal.updateAndGet(value -> Math.max(0, value + deltaFailed));
											cacheHitTotal.addAndGet(deltaCacheHits);
											overridesTotal.addAndGet(deltaOverrides);
											batchesTotal.addAndGet(deltaBatches);
											requestsTotal.addAndGet(deltaRequests);
											TranslationProgress aggregate = new TranslationProgress(processedTotal.get(),
												progressTotalKeys, translatedTotal.get(), failedTotal.get(), cacheHitTotal.get(),
												overridesTotal.get(), batchesTotal.get(), requestsTotal.get(), false,
												progress.currentKey());
											publishStatus(parallelTranslationStatus(aggregate, nsName, index, namespaceTotal,
												processedTotal.get(), progressTotalKeys, translatedTotal.get(), failedTotal.get(),
												cacheHitTotal.get(), overridesTotal.get(), batchesTotal.get(), requestsTotal.get(),
												providerName));
										}

										@Override
										public void onRequest(List<String> keys) {
											recordLiveRequest(providerName, nsName, keys);
										}

										@Override
										public void onKey(String key, String translation, String failureReason) {
											recordLiveKey(providerName, nsName, key, namespace.enUs().getOrDefault(key, ""), translation, failureReason);
										}

										@Override
										public void onCheckpoint(CacheFile working, Map<String, FailureRecord> failures) {
											synchronized (ioLock) {
												saveLiveCheckpoint(providerName, locale, nsName, working, failures,
													overrides.keySet(), cacheStore, failureStore);
											}
										}
									});
								if (result.candidates() > 0) {
									synchronized (ioLock) {
										cacheStore.save(result.cache());
										Map<String, FailureRecord> previousFailures = failureStore.load(providerName, locale, nsName);
										Map<String, FailureRecord> merged = FailureStore.merge(previousFailures,
											result.clearedFailureKeys(), result.failures());
										failureStore.save(providerName, locale, nsName, merged);
									}
								}
								candidatesTotal.addAndGet(result.candidates());
								if (result.cancelled()) {
									cancelledFlag.set(true);
								}
							} catch (Throwable error) {
								if (firstError.compareAndSet(null, error)) {
									token.cancel();
								}
							}
						}
						} catch (Throwable error) {
							if (firstError.compareAndSet(null, error)) {
								token.cancel();
							}
						}
					};
					List<java.util.concurrent.Future<?>> futures = new ArrayList<>();
					for (int w = 0; w < concurrency; w++) {
						futures.add(pool.submit(worker));
					}
					pool.shutdown();
					for (java.util.concurrent.Future<?> future : futures) {
						try {
							future.get();
						} catch (InterruptedException e) {
							Thread.currentThread().interrupt();
							token.cancel();
							cancelledFlag.set(true);
						} catch (ExecutionException e) {
							firstError.compareAndSet(null, e.getCause() == null ? e : e.getCause());
						}
					}
					Throwable error = firstError.get();
					if (error != null) {
						if (error instanceof RuntimeException runtime) {
							throw runtime;
						}
						throw new RuntimeException(error);
					}
					totalTranslated = translatedTotal.get();
					totalFailed = failedTotal.get();
					totalCacheHits = cacheHitTotal.get();
					totalRequests = requestsTotal.get();
					totalCandidates = candidatesTotal.get();
					cancelled = cancelledFlag.get() || token.isCancelled();
				} else {
					ProviderContext context = new ProviderContext(new JdkHttpTransport(), snapshot.timeoutSeconds, providerDelay);
					TranslationProvider provider = ProviderRegistry.builtin().create(profile, context);
					for (int i = 0; i < targets.size(); i++) {
						NamespaceInventory namespace = targets.get(i);
						int namespaceIndex = i + 1;
						if (token.isCancelled()) {
							cancelled = true;
							break;
						}
						final int baseTranslated = totalTranslated;
						final int baseFailed = totalFailed;
						final int baseCacheHits = totalCacheHits;
						final int baseRequests = totalRequests;
						final int index = namespaceIndex;
						final String nsName = namespace.namespace();
						publishStatus(translationStatus(new TranslationProgress(0, 0, 0, 0, 0, 0, 0, 0, false, null),
							nsName, index, namespaceTotal, baseTranslated, baseFailed, baseCacheHits, baseRequests, providerName));

						CacheFile cache = cacheStore.load(providerName, locale, nsName);
						Map<String, String> overrides = overrideStore.load(locale, nsName);
						NamespaceTranslationResult result = ENGINE.translate(nsName, locale, namespace.enUs(),
							namespace.language(locale), cache, overrides, profile, provider, engineConfig, token,
							new TranslationProgressListener() {
								@Override
								public void onProgress(TranslationProgress progress) {
									if (!token.isCancelled()) {
										publishStatus(translationStatus(progress, nsName, index, namespaceTotal,
											baseTranslated, baseFailed, baseCacheHits, baseRequests, providerName));
									}
								}

								@Override
								public void onRequest(List<String> keys) {
									recordLiveRequest(providerName, nsName, keys);
								}

								@Override
								public void onKey(String key, String translation, String failureReason) {
									recordLiveKey(providerName, nsName, key, namespace.enUs().getOrDefault(key, ""), translation, failureReason);
								}

								@Override
								public void onCheckpoint(CacheFile working, Map<String, FailureRecord> failures) {
									saveLiveCheckpoint(providerName, locale, nsName, working, failures,
										overrides.keySet(), cacheStore, failureStore);
								}
							});
						if (result.candidates() > 0) {
							cacheStore.save(result.cache());
							Map<String, FailureRecord> previous = failureStore.load(providerName, locale, nsName);
							Map<String, FailureRecord> merged = FailureStore.merge(previous, result.clearedFailureKeys(), result.failures());
							failureStore.save(providerName, locale, nsName, merged);
						}
						totalTranslated += result.translated();
						totalFailed += result.failed();
						totalCacheHits += result.cacheHits();
						totalRequests += result.requests();
						totalCandidates += result.candidates();
						if (result.cancelled()) {
							cancelled = true;
							break;
						}
					}
				}

				GeneratedPackBuilder.Result pack = packBuilder.rebuild(inventory, snapshot, locale, providerName);
				translationWatchFingerprint = TranslationWatch.fingerprint(paths);
				final int doneTranslated = totalTranslated;
				final int doneFailed = totalFailed;
				final int doneCacheHits = totalCacheHits;
				final int doneRequests = totalRequests;
				final int doneCandidates = totalCandidates;
				final boolean wasCancelled = cancelled;
				LOGGER.info("AutoI18n translation finished: translated={}, cached={}, failed={}, requests={}, cancelled={}, packChanged={}",
					doneTranslated, doneCacheHits, doneFailed, doneRequests, wasCancelled, pack.changed());
				return () -> {
					RuntimeStatus.Phase finalPhase;
					LocalizedText finalMessage;
					if (wasCancelled) {
						finalPhase = RuntimeStatus.Phase.CANCELLED;
						finalMessage = LocalizedText.of("autoi18n.status.cancelled_with_stats",
							doneTranslated, doneFailed, doneCacheHits);
					} else if (doneCandidates == 0) {
						finalPhase = RuntimeStatus.Phase.DONE;
						finalMessage = LocalizedText.of("autoi18n.status.nothing_to_translate");
					} else if (doneFailed > 0) {
						finalPhase = RuntimeStatus.Phase.DONE;
						finalMessage = LocalizedText.of("autoi18n.status.translate_done_with_failures",
							doneTranslated, doneFailed, doneCacheHits, doneRequests);
					} else {
						finalPhase = RuntimeStatus.Phase.DONE;
						finalMessage = LocalizedText.of("autoi18n.status.translate_done",
							doneTranslated, doneCacheHits, doneRequests);
					}
					publishStatus(RuntimeStatus.builder().phase(finalPhase).message(finalMessage).busy(false)
						.cancellable(false).providerName(providerName).totalTranslated(doneTranslated)
						.totalFailed(doneFailed).totalCacheHits(doneCacheHits).totalRequests(doneRequests).build());
					if (wasCancelled) {
						notifyUser(LocalizedText.of("autoi18n.toast.translate_cancelled.title"),
							LocalizedText.of("autoi18n.toast.translate_cancelled.message", doneTranslated, doneFailed));
					} else if (doneFailed > 0) {
						notifyUser(LocalizedText.of("autoi18n.toast.translate_partial.title"),
							LocalizedText.of("autoi18n.toast.translate_partial.message", doneTranslated, doneFailed));
					} else {
						notifyUser(LocalizedText.of("autoi18n.toast.translate_done.title"),
							LocalizedText.of("autoi18n.toast.translate_done.message", doneTranslated, doneCacheHits));
					}
					if (pack.changed()) {
						reloadResourcesInternal(false);
					}
				};
			});
	}

	private static RuntimeStatus parallelTranslationStatus(TranslationProgress progress, String namespace, int namespaceIndex,
			int namespaceTotal, int processed, int total, int translated, int failed, int cacheHits, int overrides,
			int batches, int requests, String providerName) {
		TranslationProgress display = new TranslationProgress(processed, total, translated, failed, cacheHits, overrides,
			batches, requests, progress.cancelled(), progress.currentKey());
		return RuntimeStatus.builder().phase(RuntimeStatus.Phase.TRANSLATING)
			.message(LocalizedText.of("autoi18n.status.translating", namespace, namespaceIndex, namespaceTotal, providerName))
			.busy(true).cancellable(true).progress(display).currentNamespace(namespace)
			.namespaceIndex(namespaceIndex).namespaceTotal(namespaceTotal)
			.totalTranslated(translated).totalFailed(failed).totalCacheHits(cacheHits).totalRequests(requests)
			.providerName(providerName).build();
	}

	private static RuntimeStatus translationStatus(TranslationProgress progress, String namespace, int namespaceIndex,
			int namespaceTotal, int baseTranslated, int baseFailed, int baseCacheHits, int baseRequests, String providerName) {
		return RuntimeStatus.builder().phase(RuntimeStatus.Phase.TRANSLATING)
			.message(LocalizedText.of("autoi18n.status.translating", namespace, namespaceIndex, namespaceTotal, providerName))
			.busy(true).cancellable(true).progress(progress).currentNamespace(namespace)
			.namespaceIndex(namespaceIndex).namespaceTotal(namespaceTotal)
			.totalTranslated(baseTranslated + progress.translated()).totalFailed(baseFailed + progress.failed())
			.totalCacheHits(baseCacheHits + progress.cacheHits()).totalRequests(baseRequests + progress.requests())
			.providerName(providerName).build();
	}

	public static void cancelCurrent() {
		CancellationToken token = currentCancel;
		if (token != null && BUSY.get()) {
			token.cancel();
			RuntimeStatus current = status;
			publishStatus(current.toBuilder().message(LocalizedText.of("autoi18n.status.cancelling"))
				.cancellable(false).build());
		}
	}

	public static boolean startExport() {
		if (!initialized) {
			return false;
		}
		if (BUSY.get()) {
			rejectBusy();
			return false;
		}
		AutoI18nConfig snapshot = config.copy();
		String locale = snapshot.effectiveTargetLocale(gameLocale());
		String providerName = activeProviderName(snapshot);
		return submitOperation(RuntimeStatus.Phase.EXPORTING, LocalizedText.of("autoi18n.status.exporting"),
			null, providerName, () -> {
				ExportReport report = exporter.exportAll(inventory, snapshot, locale, providerName);
				LOGGER.info("AutoI18n exported {} namespace(s): added={}, failed={}", report.totalNamespaces,
					report.totalAddedTranslations, report.totalFailedKeys);
				return () -> {
					lastReport = report;
					publishStatus(RuntimeStatus.builder().phase(RuntimeStatus.Phase.DONE)
						.message(LocalizedText.of("autoi18n.status.export_done", report.totalNamespaces,
							report.totalAddedTranslations, report.totalFailedKeys, report.exportDirectory))
						.busy(false).providerName(providerName).build());
					notifyUser(LocalizedText.of("autoi18n.toast.export_done.title"),
						LocalizedText.of("autoi18n.toast.export_done.message", report.totalAddedTranslations,
							report.totalFailedKeys, report.exportDirectory));
				};
			});
	}

	public static boolean startPackRebuild(boolean userRequested) {
		if (!initialized) {
			return false;
		}
		if (BUSY.get()) {
			if (!userRequested) {
				PENDING_PACK_REBUILD.set(true);
				return false;
			}
			rejectBusy();
			return false;
		}
		AutoI18nConfig snapshot = config.copy();
		String locale = snapshot.effectiveTargetLocale(gameLocale());
		String providerName = activeProviderName(snapshot);
		return submitOperation(RuntimeStatus.Phase.RELOADING,
			LocalizedText.of("autoi18n.status.rebuilding_pack"), null, providerName, () -> {
				GeneratedPackBuilder.Result result = packBuilder.rebuild(inventory, snapshot, locale, providerName);
				translationWatchFingerprint = TranslationWatch.fingerprint(paths);
				LOGGER.info("AutoI18n pack rebuild: changed={}, files={}, keys={}", result.changed(),
					result.namespaceFiles(), result.keyCount());
				return () -> {
					if (result.changed() || userRequested) {
						publishStatus(RuntimeStatus.builder().phase(RuntimeStatus.Phase.RELOADING)
							.message(LocalizedText.of("autoi18n.status.reloading_resources")).providerName(providerName).build());
						reloadResourcesInternal(true);
					} else {
						publishStatus(RuntimeStatus.idle(LocalizedText.of("autoi18n.status.pack_up_to_date")));
					}
				};
			});
	}

	/**
	 * Called from the LanguageManager tail mixin after a client resource reload applied its data.
	 */
	public static void onExternalResourcesReloaded() {
		if (!initialized || SUPPRESSED_RELOADS.get() > 0 || !startupScanFinished || !config.autoTranslateAfterReload) {
			return;
		}
		if (BUSY.get()) {
			PENDING_EXTERNAL_RELOAD_CHECK.set(true);
			return;
		}
		enqueueUi(() -> {
			if (initialized && !BUSY.get() && config.autoTranslateAfterReload) {
				if (!startScan(true, "reload")) {
					PENDING_EXTERNAL_RELOAD_CHECK.set(true);
				}
			}
		});
	}

	/**
	 * Called from the ClientLanguage constructor mixin after vanilla built the language map.
	 * Vanilla passes an immutable map (ImmutableMap.copyOf / Map.copyOf) to the constructor, so the
	 * injected result is a new mutable map that the mixin assigns back to the storage field.
	 */
	public static Map<String, String> injectLanguageStorage(Map<String, String> storage) {
		if (!initialized || storage == null || platform == null) {
			return storage;
		}
		String locale = platform.gameLocale();
		try {
			Map<String, String> entries = RuntimeTranslations.merged(inventory, config, locale,
				activeProviderName(), cacheStore, overrideStore);
			if (entries.isEmpty()) {
				lastInjectedKeys = Collections.emptySet();
				return storage;
			}
			Map<String, String> merged = LanguageInjectionBridge.mergeInto(storage, entries);
			lastInjectedKeys = Collections.unmodifiableSet(new TreeSet<>(entries.keySet()));
			LOGGER.debug("AutoI18n injected {} translation(s) into ClientLanguage for {}", entries.size(), locale);
			return merged;
		} catch (IOException | RuntimeException e) {
			LOGGER.warn("AutoI18n could not inject translations into the client language ({})", e.getClass().getSimpleName());
			return storage;
		}
	}

	public static boolean isInjectedKey(String key) {
		return key != null && lastInjectedKeys.contains(key);
	}

	private static void reloadResourcesInternal(boolean updateStatusOnSuccess) {
		ClientPlatform client = platform;
		if (client == null || !client.isClientReady()) {
			publishFailure("Minecraft client is not available for a resource reload");
			return;
		}
		SUPPRESSED_RELOADS.incrementAndGet();
		try {
			client.requestResourceReload(error -> {
				SUPPRESSED_RELOADS.decrementAndGet();
				if (error != null) {
					String safe = safeError(error, config.activeProfile());
					LOGGER.warn("AutoI18n resource reload failed ({})", error.getClass().getSimpleName());
					publishStatus(RuntimeStatus.builder().phase(RuntimeStatus.Phase.FAILED)
						.message(LocalizedText.of("autoi18n.status.reload_failed")).lastError(safe).build());
					notifyUser(LocalizedText.of("autoi18n.toast.reload_failed.title"), LocalizedText.literal(safe));
				} else if (updateStatusOnSuccess) {
					publishStatus(RuntimeStatus.idle(LocalizedText.of("autoi18n.status.reload_done")));
				}
				runPendingAfterOperation();
			});
		} catch (RuntimeException e) {
			SUPPRESSED_RELOADS.decrementAndGet();
			String safe = safeError(e, config.activeProfile());
			LOGGER.warn("AutoI18n could not start a resource reload ({})", e.getClass().getSimpleName());
			publishStatus(RuntimeStatus.builder().phase(RuntimeStatus.Phase.FAILED)
				.message(LocalizedText.of("autoi18n.status.reload_failed")).lastError(safe).build());
			notifyUser(LocalizedText.of("autoi18n.toast.reload_failed.title"), LocalizedText.literal(safe));
		}
	}

	/**
	 * Translates one in-game chat line into the effective target locale on a dedicated background
	 * worker and delivers the result on the client thread. No-op when chat translation is disabled
	 * or no provider is configured.
	 */
	public static void translateChatMessage(String text, Consumer<String> onTranslated) {
		if (!initialized || text == null || text.isBlank() || onTranslated == null) {
			return;
		}
		AutoI18nConfig snapshot = config;
		if (snapshot == null || !snapshot.translateChatMessages) {
			return;
		}
		ProviderProfile profile = snapshot.activeProfile();
		if (profile == null) {
			return;
		}
		String targetLocale = snapshot.effectiveTargetLocale(gameLocale());
		if (targetLocale == null || targetLocale.isBlank()) {
			return;
		}
		ProviderProfile profileCopy = profile.copy();
		CHAT_TRANSLATION.submit(text, targetLocale, (source, locale) -> {
			TranslationProvider provider = ProviderRegistry.builtin().create(profileCopy.copy(),
				new ProviderContext(new JdkHttpTransport(), snapshot.timeoutSeconds,
					ProviderRateLimits.requestDelayMs(profile, snapshot.requestDelayMs)));
			Map<String, String> result = provider.translateBatch(List.of(new TranslationItem("chat", source)),
				AutoI18nConstants.AUTO_SOURCE_LOCALE, locale, new CancellationToken());
			return result == null ? null : result.get("chat");
		}, onTranslated);
	}

	public static boolean startProviderTest(ProviderProfile profile, Consumer<ProviderTestResult> callback) {
		if (!initialized || profile == null) {
			return false;
		}
		// A connection test is read-only and does not share the translation progress, so it may run
		// while a translation job is still active.
		boolean ownsBusy = BUSY.compareAndSet(false, true);
		AutoI18nConfig snapshot = config.copy();
		String locale = snapshot.effectiveTargetLocale(gameLocale());
		ProviderProfile copy = profile.copy();
		if (ownsBusy) {
			publishStatus(RuntimeStatus.builder().phase(RuntimeStatus.Phase.TESTING)
				.message(LocalizedText.of("autoi18n.status.testing_provider", copy.name)).busy(true)
				.providerName(copy.name).build());
		}
		WORKER.execute(() -> {
			ProviderTestResult result;
			try {
				TranslationProvider provider = ProviderRegistry.builtin().create(copy,
					new ProviderContext(new JdkHttpTransport(), snapshot.timeoutSeconds, 0));
				String translated = provider.testConnection(locale, new CancellationToken());
				String safe = SecretRedactor.sanitize(translated, copy).replaceAll("[\\r\\n]+", " ").trim();
				if (safe.length() > 80) {
					safe = safe.substring(0, 80) + "...";
				}
				result = new ProviderTestResult(true, safe);
				LOGGER.info("AutoI18n provider test succeeded for profile '{}'", copy.name);
			} catch (Throwable error) {
				result = new ProviderTestResult(false, safeError(error, copy));
				LOGGER.info("AutoI18n provider test failed for profile '{}' ({})", copy.name, error.getClass().getSimpleName());
			}
			final ProviderTestResult finalResult = result;
			enqueueUi(() -> {
				if (ownsBusy) {
					BUSY.set(false);
					currentCancel = null;
					publishStatus(RuntimeStatus.idle(LocalizedText.of("autoi18n.status.idle")));
				}
				try {
					callback.accept(finalResult);
				} catch (RuntimeException e) {
					LOGGER.warn("AutoI18n provider test callback failed ({})", e.getClass().getSimpleName());
				}
				REVISION.incrementAndGet();
				if (ownsBusy) {
					runPendingAfterOperation();
				}
			});
		});
		return true;
	}

	public static void openConfig() {
		// ChatScreen closes itself right after a client command returns, so opening the screen
		// synchronously from /autoi18n config would immediately replace it again. Defer to the next tick.
		pendingOpenConfig = true;
	}

	/**
	 * Current effective translations (official target values plus machine cache and overrides) for
	 * every en_us key of one namespace, used to prefill the manual translation editor.
	 */
	public static Map<String, String> editorDisplayValues(String namespace) {
		Map<String, String> result = new TreeMap<>();
		if (!initialized || namespace == null) {
			return result;
		}
		NamespaceInventory ns = inventory.namespace(namespace);
		if (ns == null) {
			return result;
		}
		AutoI18nConfig snapshot = config.copy();
		String locale = snapshot.effectiveTargetLocale(gameLocale());
		String providerName = activeProviderName(snapshot);
		Map<String, String> existing = ns.language(locale);
		Map<String, String> runtimeEntries = Map.of();
		CacheStore currentCache = cacheStore;
		OverrideStore currentOverrides = overrideStore;
		if (currentCache != null && currentOverrides != null) {
			try {
				CacheFile cache = currentCache.load(providerName, locale, namespace);
				Map<String, String> overrides = currentOverrides.load(locale, namespace);
				EffectiveTranslations effective = EffectiveTranslations.resolve(namespace, locale, ns.enUs(), existing, cache,
					overrides, snapshot.protection, snapshot.overwriteExistingMachineTranslations);
				runtimeEntries = effective.runtimeEntries();
			} catch (IOException e) {
				LOGGER.warn("AutoI18n could not resolve translations for editing {} ({})", namespace,
					e.getClass().getSimpleName());
			}
		}
		for (String key : ns.enUs().keySet()) {
			String value = runtimeEntries.get(key);
			if (value == null || value.isBlank()) {
				value = existing.get(key);
			}
			result.put(key, value == null ? "" : value);
		}
		return result;
	}

	public static Map<String, String> editorOverrides(String locale, String namespace) {
		Map<String, String> result = new TreeMap<>();
		OverrideStore store = overrideStore;
		if (!initialized || store == null || locale == null || namespace == null) {
			return result;
		}
		try {
			result.putAll(store.load(locale, namespace));
		} catch (IOException e) {
			LOGGER.warn("AutoI18n could not read overrides for {}/{} ({})", locale, namespace,
				e.getClass().getSimpleName());
		}
		return result;
	}

	/**
	 * Stores manual translations in overrides/&lt;locale&gt;/&lt;namespace&gt;.json and immediately rebuilds the
	 * runtime pack and reloads client resources so the edits apply in game without a restart.
	 */
	public static boolean saveOverrides(String locale, String namespace, Map<String, String> overrides) {
		OverrideStore store = overrideStore;
		if (!initialized || store == null || locale == null || namespace == null) {
			return false;
		}
		try {
			store.save(locale, namespace, overrides);
		} catch (IOException e) {
			LOGGER.warn("AutoI18n could not save overrides for {}/{} ({})", locale, namespace,
				e.getClass().getSimpleName());
			return false;
		}
		if (paths != null) {
			translationWatchFingerprint = TranslationWatch.fingerprint(paths);
		}
		REVISION.incrementAndGet();
		if (BUSY.get()) {
			PENDING_PACK_REBUILD.set(true);
		} else {
			startPackRebuild(true);
		}
		return true;
	}

	public static void applyConfig(AutoI18nConfig updated, boolean packRelevantChanged) {
		if (updated == null) {
			return;
		}
		updated.normalize();
		config = updated;
		AutoI18nPaths currentPaths = paths;
		if (currentPaths != null) {
			try {
				ConfigStore.save(currentPaths.configFile(), updated);
				if (configWarning.startsWith("Could not parse config")) {
					configWarning = "";
				}
			} catch (IOException e) {
				String safe = safeError(e, updated.activeProfile());
				configWarning = appendWarning(configWarning, "Could not save config: " + safe);
				LOGGER.warn("AutoI18n could not save config ({})", e.getClass().getSimpleName());
			}
		}
		REVISION.incrementAndGet();
		if (packRelevantChanged) {
			if (BUSY.get()) {
				PENDING_PACK_REBUILD.set(true);
			} else {
				startPackRebuild(false);
			}
		}
	}

	private static String appendWarning(String existing, String extra) {
		if (extra == null || extra.isBlank()) {
			return existing == null ? "" : existing;
		}
		return existing == null || existing.isBlank() ? extra : existing + " " + extra;
	}

	public static ExportReport loadLastReport(AutoI18nConfig currentConfig) {
		try {
			AutoI18nPaths currentPaths = paths;
			if (currentPaths == null || currentConfig == null) {
				return null;
			}
			Path file = currentPaths.exportReportFile(currentConfig.exportDirectory);
			if (!Files.isRegularFile(file)) {
				return null;
			}
			return JsonSupport.COMPACT_GSON.fromJson(JsonSupport.parseObject(file), ExportReport.class);
		} catch (IOException | RuntimeException e) {
			LOGGER.debug("AutoI18n could not read the previous export report ({})", e.getClass().getSimpleName());
			return null;
		}
	}

	private static void notifyUser(LocalizedText title, LocalizedText message) {
		ClientPlatform client = platform;
		if (client != null && client.isClientReady()) {
			client.notifyUser(title, message);
		}
	}

	public static AutoI18nConfig config() {
		return config;
	}

	public static AutoI18nConfig configCopy() {
		return config.copy();
	}

	public static LanguageInventory inventory() {
		return inventory;
	}

	public static List<LocalizedText> liveActivity() {
		return new ArrayList<>(LIVE_ACTIVITY);
	}

	/**
	 * Translated key count including translations produced during the current (or just finished)
	 * session, so the Namespaces tab reflects progress even before a rescan.
	 */
	public static int liveTranslatedCount(NamespaceInventory namespace, String locale) {
		if (namespace == null) {
			return 0;
		}
		CoverageStats base = namespace.stats(locale);
		Set<String> live = LIVE_TRANSLATED.get(LocaleUtil.normalize(locale) + "|" + namespace.namespace());
		if (live == null || live.isEmpty()) {
			return base.translatedKeys();
		}
		Map<String, String> target = namespace.language(locale);
		int translated = 0;
		for (String key : namespace.enUs().keySet()) {
			if (NamespaceInventory.isPresent(target.get(key)) || live.contains(key)) {
				translated++;
			}
		}
		return translated;
	}

	private static void pushActivity(LocalizedText text) {
		if (text == null) {
			return;
		}
		LIVE_ACTIVITY.addLast(text);
		while (LIVE_ACTIVITY.size() > LIVE_ACTIVITY_LIMIT) {
			LIVE_ACTIVITY.pollFirst();
		}
		REVISION.incrementAndGet();
	}

	private static String keySummary(List<String> keys) {
		if (keys == null || keys.isEmpty()) {
			return "…";
		}
		StringBuilder builder = new StringBuilder();
		int shown = Math.min(3, keys.size());
		for (int i = 0; i < shown; i++) {
			if (i > 0) {
				builder.append(", ");
			}
			builder.append(keys.get(i));
		}
		if (keys.size() > shown) {
			builder.append(" (+").append(keys.size() - shown).append(")");
		}
		return builder.toString();
	}

	private static void recordLiveRequest(String providerName, String namespace, List<String> keys) {
		String summary = keySummary(keys);
		LOGGER.info("AutoI18n [{}] requesting translation for {} key(s): {}", namespace,
			keys == null ? 0 : keys.size(), summary);
		LocalizedText activity = LocalizedText.of("autoi18n.live.request", namespace, summary);
		pushActivity(activity);
		long now = System.currentTimeMillis();
		long last = LAST_LIVE_CHAT.get();
		if (now - last >= LIVE_CHAT_INTERVAL_MS && LAST_LIVE_CHAT.compareAndSet(last, now)) {
			enqueueUi(() -> {
				ClientPlatform current = platform;
				if (current != null) {
					current.sendChatMessage(LocalizedText.of("autoi18n.live.chat_request", namespace, summary));
				}
			});
		}
	}

	private static void recordLiveKey(String providerName, String namespace, String key, String sourceText,
			String translation, String failureReason) {
		if (failureReason != null && !failureReason.isBlank()) {
			String reason = failureReason.replaceAll("[\\r\\n]+", " ").trim();
			if (reason.length() > 160) {
				reason = reason.substring(0, 160) + "...";
			}
			LOGGER.info("AutoI18n [{}] failed key '{}': {}", namespace, key, reason);
			pushActivity(LocalizedText.of("autoi18n.live.key_failed", namespace, key, reason));
		} else {
			String preview = translation == null ? "" : translation.replaceAll("[\\r\\n]+", " ").trim();
			if (preview.length() > 60) {
				preview = preview.substring(0, 60) + "...";
			}
			String sourcePreview = sourceText == null ? "" : sourceText.replaceAll("[\\r\\n]+", " ").trim();
			if (sourcePreview.length() > 40) {
				sourcePreview = sourcePreview.substring(0, 40) + "...";
			}
			LOGGER.info("AutoI18n [{}] translated key '{}' ('{}') -> {}", namespace, key, sourcePreview, preview);
			pushActivity(LocalizedText.of("autoi18n.live.key_translated", namespace, key, preview));
			long now = System.currentTimeMillis();
			long last = LAST_LIVE_CHAT.get();
			final String chatPreview = preview;
			if (now - last >= LIVE_CHAT_INTERVAL_MS && LAST_LIVE_CHAT.compareAndSet(last, now)) {
				enqueueUi(() -> {
					ClientPlatform current = platform;
					if (current != null) {
						current.sendChatMessage(LocalizedText.of("autoi18n.live.chat_translated", namespace, key, chatPreview));
					}
				});
			}
		}
	}

	private static void saveLiveCheckpoint(String providerName, String locale, String namespace, CacheFile cache,
			Map<String, FailureRecord> failures, Set<String> overrideKeys, CacheStore cacheRef, FailureStore failureRef) {
		if (cacheRef == null || failureRef == null || cache == null) {
			return;
		}
		try {
			synchronized (cacheRef) {
				if (!cache.entries.isEmpty()) {
					cacheRef.save(cache);
				}
				Map<String, FailureRecord> previous = failureRef.load(providerName, locale, namespace);
				Map<String, FailureRecord> merged = FailureStore.merge(previous, cache.entries.keySet(),
					failures == null ? Map.of() : failures);
				failureRef.save(providerName, locale, namespace, merged);
			}
		} catch (IOException e) {
			LOGGER.debug("AutoI18n live checkpoint save failed ({})", e.getClass().getSimpleName());
		}
		Set<String> keys = ConcurrentHashMap.newKeySet();
		keys.addAll(cache.entries.keySet());
		if (overrideKeys != null) {
			keys.addAll(overrideKeys);
		}
		LIVE_TRANSLATED.put(LocaleUtil.normalize(locale) + "|" + namespace, keys);
		REVISION.incrementAndGet();
	}

	public static RuntimeStatus status() {
		return status;
	}

	public static ExportReport lastReport() {
		return lastReport;
	}

	public static String configWarning() {
		return configWarning;
	}

	public static boolean isBusy() {
		return BUSY.get();
	}

	public static boolean isInitialized() {
		return initialized;
	}

	public static int revision() {
		return REVISION.get();
	}

	public static String gameLocaleForDisplay() {
		return gameLocale();
	}

	public static AutoI18nPaths paths() {
		return paths;
	}

	public static void reloadLastReportFromDisk() {
		lastReport = loadLastReport(config);
		REVISION.incrementAndGet();
	}
}
