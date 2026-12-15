package dev.sinecraft.autoi18n.client;

import dev.sinecraft.autoi18n.client.ui.ConfigScreen;
import dev.sinecraft.autoi18n.core.AutoI18nConfig;
import dev.sinecraft.autoi18n.core.AutoI18nConstants;
import dev.sinecraft.autoi18n.core.AutoI18nPaths;
import dev.sinecraft.autoi18n.core.CacheFile;
import dev.sinecraft.autoi18n.core.CacheStore;
import dev.sinecraft.autoi18n.core.ConfigStore;
import dev.sinecraft.autoi18n.core.ExportReport;
import dev.sinecraft.autoi18n.core.Exporter;
import dev.sinecraft.autoi18n.core.FailureRecord;
import dev.sinecraft.autoi18n.core.FailureStore;
import dev.sinecraft.autoi18n.core.GeneratedPackBuilder;
import dev.sinecraft.autoi18n.core.JsonSupport;
import dev.sinecraft.autoi18n.core.LanguageInventory;
import dev.sinecraft.autoi18n.core.NamespaceInventory;
import dev.sinecraft.autoi18n.core.NamespaceTranslationEngine;
import dev.sinecraft.autoi18n.core.NamespaceTranslationResult;
import dev.sinecraft.autoi18n.core.OverrideStore;
import dev.sinecraft.autoi18n.core.ProviderProfile;
import dev.sinecraft.autoi18n.core.TranslationProgress;
import dev.sinecraft.autoi18n.core.CancellationToken;
import dev.sinecraft.autoi18n.core.provider.JdkHttpTransport;
import dev.sinecraft.autoi18n.core.provider.ProviderContext;
import dev.sinecraft.autoi18n.core.provider.ProviderException;
import dev.sinecraft.autoi18n.core.provider.ProviderRegistry;
import dev.sinecraft.autoi18n.core.provider.SecretRedactor;
import dev.sinecraft.autoi18n.core.provider.TranslationProvider;
import net.fabricmc.loader.api.FabricLoader;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.components.toasts.SystemToast;
import net.minecraft.client.gui.screens.Screen;
import net.minecraft.network.chat.Component;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;

import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import java.util.concurrent.CompletionException;
import java.util.concurrent.ConcurrentLinkedQueue;
import java.util.concurrent.ExecutionException;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;
import java.util.concurrent.atomic.AtomicBoolean;
import java.util.concurrent.atomic.AtomicInteger;
import java.util.function.Consumer;

public final class ClientRuntime {
	private static final Logger LOGGER = LoggerFactory.getLogger("autoi18n");
	private static final ExecutorService WORKER = Executors.newSingleThreadExecutor(runnable -> {
		Thread thread = new Thread(runnable, "autoi18n-worker");
		thread.setDaemon(true);
		return thread;
	});
	private static final ConcurrentLinkedQueue<Runnable> UI_QUEUE = new ConcurrentLinkedQueue<>();
	private static final AtomicBoolean BUSY = new AtomicBoolean(false);
	private static final AtomicInteger SUPPRESSED_RELOADS = new AtomicInteger();
	private static final AtomicBoolean PENDING_EXTERNAL_RELOAD_CHECK = new AtomicBoolean();
	private static final AtomicBoolean PENDING_PACK_REBUILD = new AtomicBoolean();
	private static final AtomicInteger REVISION = new AtomicInteger();
	private static final NamespaceTranslationEngine ENGINE = new NamespaceTranslationEngine();

	private static volatile boolean initialized;
	private static volatile Minecraft minecraft;
	private static volatile AutoI18nPaths paths;
	private static volatile AutoI18nConfig config = AutoI18nConfig.defaults();
	private static volatile CacheStore cacheStore;
	private static volatile OverrideStore overrideStore;
	private static volatile FailureStore failureStore;
	private static volatile GeneratedPackBuilder packBuilder;
	private static volatile Exporter exporter;
	private static volatile LanguageInventory inventory = LanguageInventory.empty();
	private static volatile RuntimeStatus status = RuntimeStatus.idle(Component.empty());
	private static volatile ExportReport lastReport;
	private static volatile String configWarning = "";
	private static volatile CancellationToken currentCancel;
	private static volatile boolean startupScanStarted;
	private static volatile boolean startupScanFinished;
	private static final long SMOKE_TEST_TICKS = parseLongEnvironment("AUTOI18N_SMOKE_TEST_TICKS", 0L);
	private static final boolean SMOKE_TEST_SCREEN = "1".equals(System.getenv("AUTOI18N_SMOKE_TEST_SCREEN"));
	private static int smokeTicks;
	private static int smokeTabsVisited;
	private static int smokeScreenOpenTick = -1;
	private static boolean smokeDone;

	@FunctionalInterface
	private interface Job {
		Runnable run() throws Exception;
	}

	private ClientRuntime() {
	}

	public static synchronized void initialize() {
		if (initialized) {
			return;
		}
		AutoI18nPaths newPaths = new AutoI18nPaths(FabricLoader.getInstance().getGameDir());
		ConfigStore.LoadResult loaded = ConfigStore.load(newPaths.configFile());
		paths = newPaths;
		config = loaded.config();
		configWarning = loaded.warning() == null ? "" : loaded.warning();
		status = RuntimeStatus.idle(Component.translatable("autoi18n.status.idle"));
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
		LOGGER.info("AutoI18n {} initialized ({} namespaces indexed after scan)", AutoI18nConstants.VERSION, 0);
	}

	public static void onClientTick(Minecraft client) {
		if (!initialized) {
			initialize();
		}
		if (minecraft == null) {
			minecraft = client;
		}
		drainUiQueue();
		if (!startupScanStarted) {
			startupScanStarted = true;
			AutoI18nConfig snapshot = config;
			startScan(snapshot.autoTranslateOnStartup, "startup");
		}
		tickSmokeTest(client);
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
	 * Optional developer smoke-test hook: when AUTOI18N_SMOKE_TEST_TICKS is set, wait until the
	 * startup scan and any triggered resource reload settle, log the active pack/language state
	 * and stop the client. It has no effect in normal launches.
	 */
	private static void tickSmokeTest(Minecraft client) {
		if (SMOKE_TEST_TICKS <= 0 || smokeDone || !startupScanFinished || BUSY.get()
			|| SUPPRESSED_RELOADS.get() > 0 || status.phase == RuntimeStatus.Phase.RELOADING
			|| PENDING_PACK_REBUILD.get() || PENDING_EXTERNAL_RELOAD_CHECK.get()) {
			return;
		}
		if (SMOKE_TEST_SCREEN) {
			if (smokeScreenOpenTick < 0 && smokeTicks >= 10
				&& (client.gui.screen() instanceof net.minecraft.client.gui.screens.TitleScreen || smokeTicks >= 60)) {
				dev.sinecraft.autoi18n.client.ui.ConfigScreen screen = new dev.sinecraft.autoi18n.client.ui.ConfigScreen(null);
				client.gui.setScreen(screen);
				if (screen.children().isEmpty()) {
					screen.init(client.getWindow().getGuiScaledWidth(), client.getWindow().getGuiScaledHeight());
				}
				smokeScreenOpenTick = smokeTicks;
				LOGGER.info("AutoI18n smoke test: opened config screen children={} width={} height={}",
					screen.children().size(), screen.width, screen.height);
			} else if (smokeScreenOpenTick >= 0) {
				int sinceOpen = smokeTicks - smokeScreenOpenTick;
				int tabIndex = sinceOpen == 12 ? 1 : sinceOpen == 24 ? 2 : sinceOpen == 36 ? 3 : sinceOpen == 48 ? 0 : -1;
				if (tabIndex >= 0) {
					if (client.gui.screen() instanceof dev.sinecraft.autoi18n.client.ui.ConfigScreen screen) {
						pressSmokeTab(screen, tabIndex);
					} else {
						LOGGER.warn("AutoI18n smoke test: config screen is not active when switching to tab {} (current={})",
							tabIndex, client.gui.screen() == null ? "null" : client.gui.screen().getClass().getSimpleName());
					}
				}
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
		String actual = key.isEmpty() ? "" : net.minecraft.locale.Language.getInstance().getOrDefault(key);
		boolean generatedAvailable = client.getResourcePackRepository().isAvailable(GeneratedPackInjector.PACK_ID);
		boolean generatedSelected = client.getResourcePackRepository().getSelectedIds().contains(GeneratedPackInjector.PACK_ID);
		boolean generatedTop = client.getResourcePackRepository().getSelectedPacks().stream()
			.anyMatch(pack -> pack.getId().equals(GeneratedPackInjector.PACK_ID)
				&& pack.selectionConfig().required() && pack.getDefaultPosition() == net.minecraft.server.packs.repository.Pack.Position.TOP);
		LOGGER.info("AutoI18n smoke test: target={} namespaces={} generatedAvailable={} generatedSelected={} generatedRequiredTop={} key={} actual={} expected={} match={} screenSmoke={} tabsVisited={}",
			effectiveTargetLocale(), inventory.namespaces().size(), generatedAvailable, generatedSelected, generatedTop,
			key, actual.replace("\n", "\\n"), expected.replace("\n", "\\n"), actual.equals(expected),
			SMOKE_TEST_SCREEN, smokeTabsVisited);
		client.stop();
	}

	private static void pressSmokeTab(dev.sinecraft.autoi18n.client.ui.ConfigScreen screen, int tabIndex) {
		try {
			var children = screen.children();
			if (tabIndex < children.size() && children.get(tabIndex) instanceof net.minecraft.client.gui.components.Button button) {
				button.onPress(null);
				smokeTabsVisited++;
				LOGGER.info("AutoI18n smoke test: switched config tab index {} (children={})", tabIndex, screen.children().size());
			} else {
				LOGGER.warn("AutoI18n smoke test: tab button {} not available (children={})", tabIndex, children.size());
			}
		} catch (RuntimeException e) {
			LOGGER.warn("AutoI18n smoke test: switching tab {} failed ({})", tabIndex, e.getClass().getSimpleName());
		}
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

	private static void ui(Runnable task) {
		UI_QUEUE.add(task);
	}

	private static void publishStatus(RuntimeStatus newStatus) {
		status = newStatus;
		REVISION.incrementAndGet();
	}

	private static void publishFailure(String safeError) {
		publishStatus(RuntimeStatus.builder().phase(RuntimeStatus.Phase.FAILED)
			.message(Component.translatable("autoi18n.status.failed")).lastError(safeError).build());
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

	private static boolean submitOperation(RuntimeStatus.Phase startPhase, Component startMessage, CancellationToken token,
			String providerName, Job job) {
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
				ui(() -> {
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
				ui(() -> {
					BUSY.set(false);
					currentCancel = null;
					publishFailure(safe);
					notifyUser(Component.translatable("autoi18n.toast.operation_failed.title"),
						Component.translatable("autoi18n.toast.operation_failed.message", safe));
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
		notifyUser(Component.translatable("autoi18n.toast.busy.title"), Component.translatable("autoi18n.toast.busy.message"));
	}

	private static String gameLocale() {
		Minecraft client = minecraft;
		if (client != null && client.getLanguageManager() != null) {
			String selected = client.getLanguageManager().getSelected();
			if (selected != null && !selected.isBlank()) {
				return selected;
			}
		}
		return AutoI18nConstants.SOURCE_LOCALE;
	}

	public static String effectiveTargetLocale() {
		return config.effectiveTargetLocale(gameLocale());
	}

	public static RuntimeStatus.Phase currentPhase() {
		return status.phase;
	}

	public static boolean startScan(boolean autoTranslate, String reason) {
		if (!initialized) {
			return false;
		}
		AutoI18nConfig snapshot = config.copy();
		String providerName = snapshot.activeProfile() == null ? "" : snapshot.activeProfile().name;
		String target = snapshot.effectiveTargetLocale(gameLocale());
		return submitOperation(RuntimeStatus.Phase.SCANNING, Component.translatable("autoi18n.status.scanning"),
			null, providerName, () -> {
				LanguageInventory fresh = FabricInventoryScanner.scanLoadedMods();
				GeneratedPackBuilder.Result pack = packBuilder.rebuild(fresh, snapshot, target, providerName);
				return () -> {
					inventory = fresh;
					startupScanFinished = true;
					int missing = fresh.missingKeyCount(target);
					LOGGER.info("AutoI18n scanned {} mods and {} namespaces; {} missing key(s) for {}",
						fresh.mods().size(), fresh.namespaces().size(), missing, target);
					REVISION.incrementAndGet();
					if (autoTranslate && missing > 0) {
						if (startTranslate("all")) {
							return;
						}
						// startTranslate already reports its own failure; keep the scan result status visible.
						return;
					}
					publishStatus(RuntimeStatus.idle(Component.translatable("autoi18n.status.scan_done",
						fresh.namespaces().size(), fresh.mods().size(), missing, target)));
					if ("startup".equals(reason) && missing > 0) {
						notifyUser(Component.translatable("autoi18n.toast.scan_done.title"),
							Component.translatable("autoi18n.toast.missing_found", missing, target));
					}
					if (pack.changed()) {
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
				notifyUser(Component.translatable("autoi18n.toast.translate_failed.title"), Component.literal(detail));
				return false;
			}
			targets.add(namespace);
		}
		if (targets.isEmpty()) {
			publishStatus(RuntimeStatus.idle(Component.translatable("autoi18n.status.nothing_to_translate")));
			notifyUser(Component.translatable("autoi18n.toast.nothing_to_translate.title"),
				Component.translatable("autoi18n.toast.nothing_to_translate.message"));
			return false;
		}
		ProviderProfile profile = snapshot.activeProfile();
		if (profile == null) {
			String detail = "No translation provider profile is configured";
			publishFailure(detail);
			notifyUser(Component.translatable("autoi18n.toast.translate_failed.title"), Component.literal(detail));
			return false;
		}
		String locale = snapshot.effectiveTargetLocale(gameLocale());
		CancellationToken token = new CancellationToken();
		String providerName = profile.name;
		return submitOperation(RuntimeStatus.Phase.TRANSLATING,
			Component.translatable("autoi18n.status.translating", "…", 0, targets.size(), providerName),
			token, providerName, () -> {
				ProviderContext context = new ProviderContext(new JdkHttpTransport(), snapshot.timeoutSeconds, snapshot.requestDelayMs);
				TranslationProvider provider = ProviderRegistry.builtin().create(profile, context);
				int namespaceTotal = targets.size();
				int totalTranslated = 0;
				int totalFailed = 0;
				int totalCacheHits = 0;
				int totalRequests = 0;
				int totalCandidates = 0;
				boolean cancelled = false;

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
						namespace.language(locale), cache, overrides, profile, provider, snapshot, token,
						progress -> {
							if (!token.isCancelled()) {
								publishStatus(translationStatus(progress, nsName, index, namespaceTotal,
									baseTranslated, baseFailed, baseCacheHits, baseRequests, providerName));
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

				GeneratedPackBuilder.Result pack = packBuilder.rebuild(inventory, snapshot, locale, providerName);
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
					Component finalMessage;
					if (wasCancelled) {
						finalPhase = RuntimeStatus.Phase.CANCELLED;
						finalMessage = Component.translatable("autoi18n.status.cancelled_with_stats",
							doneTranslated, doneFailed, doneCacheHits);
					} else if (doneCandidates == 0) {
						finalPhase = RuntimeStatus.Phase.DONE;
						finalMessage = Component.translatable("autoi18n.status.nothing_to_translate");
					} else if (doneFailed > 0) {
						finalPhase = RuntimeStatus.Phase.DONE;
						finalMessage = Component.translatable("autoi18n.status.translate_done_with_failures",
							doneTranslated, doneFailed, doneCacheHits, doneRequests);
					} else {
						finalPhase = RuntimeStatus.Phase.DONE;
						finalMessage = Component.translatable("autoi18n.status.translate_done",
							doneTranslated, doneCacheHits, doneRequests);
					}
					publishStatus(RuntimeStatus.builder().phase(finalPhase).message(finalMessage).busy(false)
						.cancellable(false).providerName(providerName).totalTranslated(doneTranslated)
						.totalFailed(doneFailed).totalCacheHits(doneCacheHits).totalRequests(doneRequests).build());
					if (wasCancelled) {
						notifyUser(Component.translatable("autoi18n.toast.translate_cancelled.title"),
							Component.translatable("autoi18n.toast.translate_cancelled.message", doneTranslated, doneFailed));
					} else if (doneFailed > 0) {
						notifyUser(Component.translatable("autoi18n.toast.translate_partial.title"),
							Component.translatable("autoi18n.toast.translate_partial.message", doneTranslated, doneFailed));
					} else {
						notifyUser(Component.translatable("autoi18n.toast.translate_done.title"),
							Component.translatable("autoi18n.toast.translate_done.message", doneTranslated, doneCacheHits));
					}
					if (pack.changed()) {
						reloadResourcesInternal(false);
					}
				};
			});
	}

	private static RuntimeStatus translationStatus(TranslationProgress progress, String namespace, int namespaceIndex,
			int namespaceTotal, int baseTranslated, int baseFailed, int baseCacheHits, int baseRequests, String providerName) {
		return RuntimeStatus.builder().phase(RuntimeStatus.Phase.TRANSLATING)
			.message(Component.translatable("autoi18n.status.translating", namespace, namespaceIndex, namespaceTotal, providerName))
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
			publishStatus(current.toBuilder().message(Component.translatable("autoi18n.status.cancelling"))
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
		String providerName = snapshot.activeProfile() == null ? snapshot.activeProvider : snapshot.activeProfile().name;
		return submitOperation(RuntimeStatus.Phase.EXPORTING, Component.translatable("autoi18n.status.exporting"),
			null, providerName, () -> {
				ExportReport report = exporter.exportAll(inventory, snapshot, locale, providerName);
				LOGGER.info("AutoI18n exported {} namespace(s): added={}, failed={}", report.totalNamespaces,
					report.totalAddedTranslations, report.totalFailedKeys);
				return () -> {
					lastReport = report;
					publishStatus(RuntimeStatus.builder().phase(RuntimeStatus.Phase.DONE)
						.message(Component.translatable("autoi18n.status.export_done", report.totalNamespaces,
							report.totalAddedTranslations, report.totalFailedKeys, report.exportDirectory))
						.busy(false).providerName(providerName).build());
					notifyUser(Component.translatable("autoi18n.toast.export_done.title"),
						Component.translatable("autoi18n.toast.export_done.message", report.totalAddedTranslations,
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
		String providerName = snapshot.activeProfile() == null ? snapshot.activeProvider : snapshot.activeProfile().name;
		return submitOperation(RuntimeStatus.Phase.RELOADING,
			Component.translatable("autoi18n.status.rebuilding_pack"), null, providerName, () -> {
				GeneratedPackBuilder.Result result = packBuilder.rebuild(inventory, snapshot, locale, providerName);
				LOGGER.info("AutoI18n pack rebuild: changed={}, files={}, keys={}", result.changed(),
					result.namespaceFiles(), result.keyCount());
				return () -> {
					if (result.changed() || userRequested) {
						publishStatus(RuntimeStatus.builder().phase(RuntimeStatus.Phase.RELOADING)
							.message(Component.translatable("autoi18n.status.reloading_resources")).providerName(providerName).build());
						reloadResourcesInternal(true);
					} else {
						publishStatus(RuntimeStatus.idle(Component.translatable("autoi18n.status.pack_up_to_date")));
					}
				};
			});
	}

	public static void reloadAfterTranslationIfNeeded() {
		// Exposed for symmetry; translation and pack rebuild operations handle reloads automatically.
	}

	public static void onResourcesReloaded() {
		if (SUPPRESSED_RELOADS.get() > 0) {
			return;
		}
		ui(ClientRuntime::handleExternalReloadOnUi);
	}

	private static void handleExternalReloadOnUi() {
		if (SUPPRESSED_RELOADS.get() > 0 || !startupScanFinished || !config.autoTranslateAfterReload) {
			return;
		}
		if (BUSY.get()) {
			PENDING_EXTERNAL_RELOAD_CHECK.set(true);
			return;
		}
		startScan(true, "reload");
	}

	private static void reloadResourcesInternal(boolean updateStatusOnSuccess) {
		Minecraft client = minecraft;
		if (client == null) {
			publishFailure("Minecraft client is not available for a resource reload");
			return;
		}
		SUPPRESSED_RELOADS.incrementAndGet();
		java.util.concurrent.CompletableFuture<Void> future;
		try {
			future = client.reloadResourcePacks();
		} catch (RuntimeException e) {
			SUPPRESSED_RELOADS.decrementAndGet();
			String safe = safeError(e, config.activeProfile());
			LOGGER.warn("AutoI18n could not start a resource reload ({})", e.getClass().getSimpleName());
			publishStatus(RuntimeStatus.builder().phase(RuntimeStatus.Phase.FAILED)
				.message(Component.translatable("autoi18n.status.reload_failed")).lastError(safe).build());
			notifyUser(Component.translatable("autoi18n.toast.reload_failed.title"), Component.literal(safe));
			return;
		}
		future.whenComplete((ignored, error) -> {
			SUPPRESSED_RELOADS.decrementAndGet();
			ui(() -> {
				if (error != null) {
					String safe = safeError(error, config.activeProfile());
					LOGGER.warn("AutoI18n resource reload failed ({})", error.getClass().getSimpleName());
					publishStatus(RuntimeStatus.builder().phase(RuntimeStatus.Phase.FAILED)
						.message(Component.translatable("autoi18n.status.reload_failed")).lastError(safe).build());
					notifyUser(Component.translatable("autoi18n.toast.reload_failed.title"), Component.literal(safe));
				} else if (updateStatusOnSuccess) {
					publishStatus(RuntimeStatus.idle(Component.translatable("autoi18n.status.reload_done")));
				}
				runPendingAfterOperation();
			});
		});
	}

	public static boolean startProviderTest(ProviderProfile profile, Consumer<ProviderTestResult> callback) {
		if (!initialized || profile == null) {
			return false;
		}
		if (!BUSY.compareAndSet(false, true)) {
			callback.accept(new ProviderTestResult(false, "Another AutoI18n operation is already running"));
			return false;
		}
		AutoI18nConfig snapshot = config.copy();
		String locale = snapshot.effectiveTargetLocale(gameLocale());
		ProviderProfile copy = profile.copy();
		publishStatus(RuntimeStatus.builder().phase(RuntimeStatus.Phase.TESTING)
			.message(Component.translatable("autoi18n.status.testing_provider", copy.name)).busy(true)
			.providerName(copy.name).build());
		WORKER.execute(() -> {
			ProviderTestResult result;
			try {
				TranslationProvider provider = ProviderRegistry.builtin().create(copy,
					new ProviderContext(new JdkHttpTransport(), snapshot.timeoutSeconds, 0));
				String translated = provider.testConnection(locale, new CancellationToken());
				String safe = SecretRedactor.sanitize(translated, copy);
				safe = safe.replaceAll("[\\r\\n]+", " ").trim();
				if (safe.length() > 80) {
					safe = safe.substring(0, 80) + "...";
				}
				result = new ProviderTestResult(true, safe);
				LOGGER.info("AutoI18n provider test succeeded for profile '{}'", copy.name);
			} catch (Throwable error) {
				String safe = safeError(error, copy);
				result = new ProviderTestResult(false, safe);
				LOGGER.info("AutoI18n provider test failed for profile '{}' ({})", copy.name, error.getClass().getSimpleName());
			}
			final ProviderTestResult finalResult = result;
			ui(() -> {
				BUSY.set(false);
				currentCancel = null;
				publishStatus(RuntimeStatus.idle(Component.translatable("autoi18n.status.idle")));
				try {
					callback.accept(finalResult);
				} catch (RuntimeException e) {
					LOGGER.warn("AutoI18n provider test callback failed ({})", e.getClass().getSimpleName());
				}
				REVISION.incrementAndGet();
				runPendingAfterOperation();
			});
		});
		return true;
	}

	public static void openConfig(Minecraft client, Screen parent) {
		if (client == null) {
			return;
		}
		Screen current = client.gui.screen();
		if (current instanceof ConfigScreen) {
			return;
		}
		client.gui.setScreen(new ConfigScreen(parent));
	}

	public static void applyConfig(AutoI18nConfig updated, boolean packRelevantChanged) {
		if (updated == null) {
			return;
		}
		updated.normalize();
		config = updated;
		try {
			ConfigStore.save(paths.configFile(), updated);
			if (configWarning.startsWith("Could not parse config")) {
				configWarning = "";
			}
		} catch (IOException e) {
			String safe = safeError(e, updated.activeProfile());
			configWarning = appendWarning(configWarning, "Could not save config: " + safe);
			LOGGER.warn("AutoI18n could not save config ({})", e.getClass().getSimpleName());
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

	private static void notifyUser(Component title, Component message) {
		Minecraft client = minecraft;
		if (client == null) {
			return;
		}
		try {
			SystemToast.add(client.gui.toastManager(), SystemToast.SystemToastId.PERIODIC_NOTIFICATION, title, message);
		} catch (RuntimeException e) {
			LOGGER.debug("AutoI18n toast failed ({})", e.getClass().getSimpleName());
		}
		if (client.level != null && client.player != null) {
			try {
				client.gui.hud.getChat().addClientSystemMessage(Component.empty().append(title).append(" ").append(message));
			} catch (RuntimeException e) {
				LOGGER.debug("AutoI18n chat notification failed ({})", e.getClass().getSimpleName());
			}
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
