package dev.sinecraft.autoi18n.client.ui;

import dev.sinecraft.autoi18n.client.AutoI18nRuntime;
import dev.sinecraft.autoi18n.client.LocalizedText;
import dev.sinecraft.autoi18n.client.ProviderTestResult;
import dev.sinecraft.autoi18n.client.RuntimeStatus;
import dev.sinecraft.autoi18n.core.AutoI18nConfig;
import dev.sinecraft.autoi18n.core.CoverageStats;
import dev.sinecraft.autoi18n.core.ExportReport;
import dev.sinecraft.autoi18n.core.JsonSupport;
import dev.sinecraft.autoi18n.core.LanguageInventory;
import dev.sinecraft.autoi18n.core.LocaleUtil;
import dev.sinecraft.autoi18n.core.ModSummary;
import dev.sinecraft.autoi18n.core.NamespaceInventory;
import dev.sinecraft.autoi18n.core.PlaceholderValidator;
import dev.sinecraft.autoi18n.core.ProviderProfile;
import dev.sinecraft.autoi18n.core.ValidationResult;
import dev.sinecraft.autoi18n.core.provider.ProviderDescriptor;
import dev.sinecraft.autoi18n.core.provider.ProviderRegistry;

import java.util.ArrayList;
import java.util.HashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.TreeMap;
import java.util.function.Supplier;

/**
 * Complete vanilla-style settings UI implemented without Minecraft widget classes so the same
 * layout, state handling and actions run on every loader and Minecraft version adapter.
 */
public final class ConfigUi {
	public enum Tab {
		GENERAL("autoi18n.tab.general"),
		PROVIDERS("autoi18n.tab.providers"),
		NAMESPACES("autoi18n.tab.namespaces"),
		REPORT("autoi18n.tab.report");

		private final String labelKey;

		Tab(String labelKey) {
			this.labelKey = labelKey;
		}
	}

	private enum GeneralField {
		BATCH("autoi18n.field.batch_size"),
		TIMEOUT("autoi18n.field.timeout_seconds"),
		RETRIES("autoi18n.field.max_retries"),
		DELAY("autoi18n.field.request_delay_ms"),
		BACKOFF("autoi18n.field.retry_backoff_ms"),
		LOW_COVERAGE("autoi18n.field.low_coverage_percent");

		private final String labelKey;

		GeneralField(String labelKey) {
			this.labelKey = labelKey;
		}
	}

	/** Modifier bit understood by {@link UiTextField} for clipboard shortcuts. */
	public static final int MODIFIER_CONTROL = 2;

	static final int COLOR_WHITE = 0xFFFFFFFF;
	static final int COLOR_GRAY = 0xFFA8B0BC;
	static final int COLOR_DIM = 0xFF7C8490;
	static final int COLOR_CYAN = 0xFF66E0FF;
	static final int COLOR_GREEN = 0xFF7EE787;
	static final int COLOR_YELLOW = 0xFFFFD866;
	static final int COLOR_RED = 0xFFFF7B72;
	static final int COLOR_GOLD = 0xFFFFC857;
	static final int COLOR_PANEL = 0xE010141B;
	static final int COLOR_SELECTED = 0x552A8BFF;

	private final UiHost host;
	private int width;
	private int height;
	private int mouseX;
	private int mouseY;
	private int left;
	private int contentWidth;
	private int contentTop = 50;
	private int footerY;
	private int contentBottom;
	private Tab tab = Tab.GENERAL;
	private AutoI18nConfig draft;
	private AutoI18nConfig savedConfig;
	private String localError = "";
	private String notice = "";
	private int noticeTicks;

	private final List<UiButton> tabButtons = new ArrayList<>();
	private final List<UiButton> footerButtons = new ArrayList<>();
	private UiButton applyButton;
	private UiButton reloadButton;
	private UiButton stopButton;
	private UiButton doneButton;

	private final List<UiButton> generalButtons = new ArrayList<>();
	private final List<UiTextField> generalFields = new ArrayList<>();
	private final List<LabelEntry> generalLabels = new ArrayList<>();
	private UiButton targetModeButton;
	private UiTextField fixedLocaleField;
	private UiTextField batchSizeField;
	private UiTextField timeoutField;
	private UiTextField retriesField;
	private UiTextField delayField;
	private UiTextField backoffField;
	private UiTextField lowCoverageField;
	private UiTextField exportDirectoryField;
	private int generalPage;
	private int generalPageCount = 1;
	private int generalRowsPerPage = 11;
	private String generalPageText = "";
	private int generalPageTextX;
	private int generalPageTextY;

	private final List<UiButton> profileButtons = new ArrayList<>();
	private final List<UiButton> providerActionButtons = new ArrayList<>();
	private final List<UiTextField> providerFieldsUi = new ArrayList<>();
	private final List<LabelEntry> providerLabels = new ArrayList<>();
	private int providerIndex;
	private int providerPage;
	private int providerRowsPerPage = 1;
	private int providerPageCount = 1;
	private UiTextField providerNameField;
	private UiButton providerTypeButton;
	private UiButton providerTestButton;
	private final List<ProviderFieldBinding> providerFieldBindings = new ArrayList<>();
	private ProviderTestResult providerTestResult;
	private String providerTestProfileName = "";
	private int providerTestY;
	private int providerFieldPage;
	private int providerFieldPageCount = 1;
	private int providerFieldRowsPerPage = 1;
	private String providerFieldPageText = "";
	private int providerFieldPageTextY;
	private boolean providerUnknownType;

	private final List<UiButton> namespaceButtons = new ArrayList<>();
	private final List<NamespaceRow> namespaceRows = new ArrayList<>();
	private final List<LabelEntry> namespaceLabels = new ArrayList<>();
	private LanguageInventory shownInventory = LanguageInventory.empty();
	private String selectedNamespace;
	private int namespacePage;
	private int namespacePageCount = 1;
	private UiButton namespaceTranslateAllButton;
	private UiButton namespaceExportButton;
	private UiButton namespaceRescanButton;
	private UiButton namespacePrevButton;
	private UiButton namespaceNextButton;
	private UiButton namespaceEditButton;
	private int namespaceRowsTop;
	private int namespaceListBottom;
	private boolean namespaceWarning;

	private boolean namespaceEditorOpen;
	private String editorNamespace = "";
	private String editorLocale = "";
	private int editorPage;
	private int editorPageCount = 1;
	private int editorRowsPerPage = 1;
	private int editorKeyLabelWidth;
	private final List<String> editorKeys = new ArrayList<>();
	private final List<EditorBinding> editorBindings = new ArrayList<>();
	private final List<UiButton> editorButtons = new ArrayList<>();
	private final List<LabelEntry> editorLabels = new ArrayList<>();
	private Map<String, String> editorValues = new TreeMap<>();
	private Map<String, String> editorBaseValues = new TreeMap<>();
	private Map<String, String> editorOriginalOverrides = new TreeMap<>();
	private String editorHeaderText = "";
	private String editorPageText = "";
	private int editorPageTextX;
	private int editorPageTextY;

	private final List<UiButton> reportButtons = new ArrayList<>();
	private final List<StyledLine> reportRaw = new ArrayList<>();
	private final List<StyledLine> reportVisual = new ArrayList<>();
	private int reportRevision = -1;
	private int reportVisualWidth = -1;
	private int reportPage;
	private int reportPageCount = 1;
	private UiButton reportPrevButton;
	private UiButton reportNextButton;

	private UiTextField focusedField;
	private boolean built;
	private int laidOutWidth = -1;
	private int laidOutHeight = -1;

	private static final class LabelEntry {
		final String text;
		final int x;
		final int y;
		final int color;

		LabelEntry(String text, int x, int y, int color) {
			this.text = text;
			this.x = x;
			this.y = y;
			this.color = color;
		}
	}

	private record ProviderFieldBinding(ProviderDescriptor.FieldSpec field, UiTextField box) {
	}

	private record EditorBinding(String key, UiTextField field) {
	}

	private record NamespaceRow(NamespaceInventory namespace, String name, int y, int selectWidth, int translateWidth,
			UiButton selectButton, UiButton translateButton) {
	}

	private record StyledLine(String text, int color) {
	}

	public ConfigUi(UiHost host) {
		this.host = host;
		this.draft = AutoI18nRuntime.configCopy();
		this.savedConfig = draft.copy();
	}

	public Tab tab() {
		return tab;
	}

	int generalPageNumber() {
		return generalPage;
	}

	int generalPageCountTotal() {
		return generalPageCount;
	}

	public int[] tabCenterForSmoke(int index) {
		if (index < 0 || index >= tabButtons.size()) {
			return null;
		}
		UiButton button = tabButtons.get(index);
		return new int[] { button.x + button.width / 2, button.y + button.height / 2 };
	}

	private String tr(String key, Object... args) {
		return host.translate(LocalizedText.of(key, args));
	}

	private String tr(LocalizedText text) {
		return host.translate(text);
	}

	private int gap() {
		return 6;
	}

	private void computeLayout() {
		left = Math.max(8, (width - Math.min(760, width - 16)) / 2);
		contentWidth = Math.min(760, width - 16);
		footerY = height - 26;
		contentBottom = footerY - 20;
	}

	public void resize(int newWidth, int newHeight) {
		this.width = Math.max(320, newWidth);
		this.height = Math.max(180, newHeight);
		computeLayout();
		if (laidOutWidth != width || laidOutHeight != height || !built) {
			laidOutWidth = width;
			laidOutHeight = height;
			rebuild();
		}
	}

	public void onClose() {
		if (applyCurrentTab(false) && configDirty()) {
			boolean packRelevant = packRelevantChanged(savedConfig, draft);
			AutoI18nRuntime.applyConfig(draft.copy(), packRelevant);
			savedConfig = draft.copy();
			draft = AutoI18nRuntime.configCopy();
		}
	}

	public boolean selectTabForSmoke(int index) {
		Tab[] tabs = Tab.values();
		if (index < 0 || index >= tabs.length) {
			return false;
		}
		switchTab(tabs[index]);
		return tab == tabs[index];
	}

	// ------------------------------------------------------------------ build

	private void clearLists() {
		tabButtons.clear();
		footerButtons.clear();
		generalButtons.clear();
		generalFields.clear();
		generalLabels.clear();
		profileButtons.clear();
		providerActionButtons.clear();
		providerFieldsUi.clear();
		providerLabels.clear();
		providerFieldBindings.clear();
		namespaceButtons.clear();
		namespaceRows.clear();
		namespaceLabels.clear();
		reportButtons.clear();
		applyButton = null;
		reloadButton = null;
		stopButton = null;
		doneButton = null;
		targetModeButton = null;
		fixedLocaleField = null;
		batchSizeField = null;
		timeoutField = null;
		retriesField = null;
		delayField = null;
		backoffField = null;
		lowCoverageField = null;
		exportDirectoryField = null;
		providerNameField = null;
		providerTypeButton = null;
		providerTestButton = null;
		providerUnknownType = false;
		namespaceTranslateAllButton = null;
		namespaceExportButton = null;
		namespaceRescanButton = null;
		namespacePrevButton = null;
		namespaceNextButton = null;
		namespaceEditButton = null;
		editorBindings.clear();
		editorButtons.clear();
		editorLabels.clear();
		reportPrevButton = null;
		reportNextButton = null;
		focusedField = null;
	}

	private void rebuild() {
		clearLists();
		computeLayout();
		buildTabBar();
		switch (tab) {
			case GENERAL -> buildGeneral();
			case PROVIDERS -> buildProviders();
			case NAMESPACES -> buildNamespaces();
			case REPORT -> buildReport();
		}
		buildFooter();
		built = true;
		updateStates();
	}

	private UiButton addButton(List<UiButton> list, int x, int y, int w, int h, Supplier<String> label, Runnable action) {
		UiButton button = new UiButton(x, y, w, h, label, action, null);
		list.add(button);
		return button;
	}

	private UiButton addButton(List<UiButton> list, int x, int y, int w, int h, Supplier<String> label, Runnable action,
			Supplier<String> tooltip) {
		UiButton button = new UiButton(x, y, w, h, label, action, tooltip);
		list.add(button);
		return button;
	}

	private void addLabel(List<LabelEntry> list, String text, int x, int y, int color) {
		list.add(new LabelEntry(text, x, y, color));
	}

	private void buildTabBar() {
		int tabGap = 4;
		int tabWidth = (contentWidth - tabGap * (Tab.values().length - 1)) / Tab.values().length;
		Tab[] tabs = Tab.values();
		for (int i = 0; i < tabs.length; i++) {
			Tab target = tabs[i];
			UiButton button = addButton(tabButtons, left + i * (tabWidth + tabGap), 24, tabWidth, 20,
				() -> (target == tab ? "> " : "") + tr(target.labelKey), () -> switchTab(target));
			button.highlighted = target == tab;
		}
	}

	private void buildFooter() {
		int footerGap = 4;
		int footerWidth = (contentWidth - footerGap * 3) / 4;
		int y = footerY;
		applyButton = addButton(footerButtons, left, y, footerWidth, 20, () -> tr("autoi18n.button.apply"), this::applyAndSave);
		reloadButton = addButton(footerButtons, left + footerWidth + footerGap, y, footerWidth, 20,
			() -> tr("autoi18n.button.reload_pack"), this::reloadPack);
		stopButton = addButton(footerButtons, left + (footerWidth + footerGap) * 2, y, footerWidth, 20,
			() -> tr("autoi18n.button.stop"), AutoI18nRuntime::cancelCurrent);
		doneButton = addButton(footerButtons, left + (footerWidth + footerGap) * 3, y, footerWidth, 20,
			() -> tr("autoi18n.button.done"), this::done);
	}

	private Runnable closeAction;

	public void setCloseAction(Runnable closeAction) {
		this.closeAction = closeAction;
	}

	private void done() {
		onClose();
		if (closeAction != null) {
			closeAction.run();
		}
	}

	private void switchTab(Tab target) {
		if (target == tab) {
			return;
		}
		if (!applyCurrentTab(true)) {
			return;
		}
		if (tab == Tab.NAMESPACES && target != Tab.NAMESPACES) {
			namespaceEditorOpen = false;
		}
		tab = target;
		localError = "";
		rebuild();
	}

	private void setNotice(String message) {
		notice = message;
		noticeTicks = 80;
	}

	private void applyAndSave() {
		if (!applyCurrentTab(true)) {
			return;
		}
		if (configDirty()) {
			boolean packRelevant = packRelevantChanged(savedConfig, draft);
			AutoI18nRuntime.applyConfig(draft.copy(), packRelevant);
			savedConfig = draft.copy();
			draft = AutoI18nRuntime.configCopy();
		} else {
			localError = "";
		}
		setNotice(tr("autoi18n.notice.config_saved"));
		rebuild();
	}

	private void reloadPack() {
		if (!applyCurrentTab(true)) {
			return;
		}
		if (configDirty()) {
			AutoI18nRuntime.applyConfig(draft.copy(), false);
			savedConfig = draft.copy();
			draft = AutoI18nRuntime.configCopy();
		}
		localError = "";
		setNotice(tr("autoi18n.notice.reload_started"));
		AutoI18nRuntime.startPackRebuild(true);
		rebuild();
	}

	private boolean configDirty() {
		return !JsonSupport.COMPACT_GSON.toJson(canonical(savedConfig))
			.equals(JsonSupport.COMPACT_GSON.toJson(canonical(draft)));
	}

	private static boolean packRelevantChanged(AutoI18nConfig before, AutoI18nConfig after) {
		AutoI18nConfig a = canonical(before);
		AutoI18nConfig b = canonical(after);
		a.batchSize = b.batchSize;
		a.timeoutSeconds = b.timeoutSeconds;
		a.maxRetries = b.maxRetries;
		a.retryBackoffMs = b.retryBackoffMs;
		a.requestDelayMs = b.requestDelayMs;
		a.autoTranslateOnStartup = b.autoTranslateOnStartup;
		a.autoTranslateAfterReload = b.autoTranslateAfterReload;
		a.translateChatMessages = b.translateChatMessages;
		a.exportDirectory = b.exportDirectory;
		a.exportMissingOnly = b.exportMissingOnly;
		a.useOverridesOnExport = b.useOverridesOnExport;
		a.lowCoverageThreshold = b.lowCoverageThreshold;
		return !JsonSupport.COMPACT_GSON.toJson(a).equals(JsonSupport.COMPACT_GSON.toJson(b));
	}

	/**
	 * Produces a deterministic representation for change detection: blank provider settings are
	 * treated the same as absent ones and settings are ordered by key.
	 */
	private static AutoI18nConfig canonical(AutoI18nConfig source) {
		AutoI18nConfig copy = source.copy();
		copy.normalize();
		for (ProviderProfile profile : copy.providers) {
			java.util.TreeMap<String, String> sorted = new java.util.TreeMap<>();
			for (Map.Entry<String, String> entry : profile.settings.entrySet()) {
				String value = entry.getValue();
				if (value != null && !value.trim().isEmpty()) {
					sorted.put(entry.getKey(), value.trim());
				}
			}
			profile.settings = new java.util.LinkedHashMap<>(sorted);
		}
		return copy;
	}

	private boolean applyCurrentTab(boolean reportErrors) {
		if (reportErrors) {
			localError = "";
		}
		if (tab == Tab.GENERAL) {
			return applyGeneral(reportErrors);
		}
		if (tab == Tab.PROVIDERS) {
			applyProviderEditor();
			return validateProviderProfiles(reportErrors);
		}
		if (tab == Tab.NAMESPACES && namespaceEditorOpen) {
			return commitEditor(reportErrors) >= 0;
		}
		return true;
	}

	private boolean checkRange(boolean reportErrors, GeneralField field, String raw, long min, long max) {
		try {
			long value = Long.parseLong(raw.trim());
			if (value >= min && value <= max) {
				return true;
			}
		} catch (NumberFormatException ignored) {
			// reported below
		}
		if (reportErrors) {
			localError = tr("autoi18n.error.invalid_number", tr(field.labelKey), min, max);
		}
		return false;
	}

	private boolean applyGeneral(boolean reportErrors) {
		if (reportErrors) {
			localError = "";
		}
		// Only the fields on the current page exist while the General tab is paginated;
		// fields from earlier pages have already been written into the draft.
		if (fixedLocaleField != null && draft.targetLocaleMode == AutoI18nConfig.TargetLocaleMode.FIXED) {
			String locale = LocaleUtil.normalize(fixedLocaleField.getValue());
			if (!LocaleUtil.isValidLocale(locale)) {
				if (reportErrors) {
					localError = tr("autoi18n.error.invalid_locale");
				}
				return false;
			}
			draft.fixedTargetLocale = locale;
		}
		if (batchSizeField != null) {
			if (!checkRange(reportErrors, GeneralField.BATCH, batchSizeField.getValue(), 1, 100)) {
				return false;
			}
			draft.batchSize = Integer.parseInt(batchSizeField.getValue().trim());
		}
		if (timeoutField != null) {
			if (!checkRange(reportErrors, GeneralField.TIMEOUT, timeoutField.getValue(), 5, 300)) {
				return false;
			}
			draft.timeoutSeconds = Integer.parseInt(timeoutField.getValue().trim());
		}
		if (retriesField != null) {
			if (!checkRange(reportErrors, GeneralField.RETRIES, retriesField.getValue(), 0, 10)) {
				return false;
			}
			draft.maxRetries = Integer.parseInt(retriesField.getValue().trim());
		}
		if (delayField != null) {
			if (!checkRange(reportErrors, GeneralField.DELAY, delayField.getValue(), 0, 60_000)) {
				return false;
			}
			draft.requestDelayMs = Long.parseLong(delayField.getValue().trim());
		}
		if (backoffField != null) {
			if (!checkRange(reportErrors, GeneralField.BACKOFF, backoffField.getValue(), 0, 60_000)) {
				return false;
			}
			draft.retryBackoffMs = Long.parseLong(backoffField.getValue().trim());
		}
		if (lowCoverageField != null) {
			if (!checkRange(reportErrors, GeneralField.LOW_COVERAGE, lowCoverageField.getValue(), 0, 100)) {
				return false;
			}
			draft.lowCoverageThreshold = Integer.parseInt(lowCoverageField.getValue().trim()) / 100.0;
		}
		if (exportDirectoryField != null) {
			String exportDirectory = exportDirectoryField.getValue().trim();
			if (exportDirectory.isEmpty()) {
				if (reportErrors) {
					localError = tr("autoi18n.error.export_directory_empty");
				}
				return false;
			}
			draft.exportDirectory = exportDirectory;
		}
		return true;
	}

	private boolean validateProviderProfiles(boolean reportErrors) {
		Set<String> names = new HashSet<>();
		for (ProviderProfile profile : draft.providers) {
			String name = profile.name == null ? "" : profile.name.trim();
			if (name.isEmpty()) {
				if (reportErrors) {
					localError = tr("autoi18n.error.provider_name_empty");
				}
				return false;
			}
			if (!names.add(name)) {
				if (reportErrors) {
					localError = tr("autoi18n.error.duplicate_provider", name);
				}
				return false;
			}
		}
		if (!draft.providers.isEmpty() && draft.findProfile(draft.activeProvider) == null) {
			draft.activeProvider = draft.providers.get(0).name;
		}
		return true;
	}

	// --------------------------------------------------------------- general

	private void buildGeneral() {
		int columnGap = gap();
		int columnWidth = (contentWidth - columnGap) / 2;
		int rightX = left + columnWidth + columnGap;
		int labelWidth = Math.max(78, Math.min(150, columnWidth / 3));
		int valueWidth = columnWidth - labelWidth;
		int step = 22;
		int totalRows = 12;
		int available = Math.max(step, contentBottom - contentTop);
		int rowsPerPage;
		if (available >= totalRows * step + 2) {
			rowsPerPage = totalRows;
		} else {
			int usable = available - 2 - 24;
			rowsPerPage = Math.max(1, usable / step);
		}
		generalRowsPerPage = rowsPerPage;
		generalPageCount = Math.max(1, (totalRows + rowsPerPage - 1) / rowsPerPage);
		generalPage = Math.max(0, Math.min(generalPage, generalPageCount - 1));
		int pageStart = generalPage * rowsPerPage;
		int pageEnd = Math.min(totalRows, pageStart + rowsPerPage);
		int baseY = contentTop + 2;
		for (int row = pageStart; row < pageEnd; row++) {
			int y = baseY + (row - pageStart) * step;
			switch (row) {
				case 0 -> {
					targetModeButton = addButton(generalButtons, left, y, columnWidth, 20,
						() -> tr("autoi18n.option.target_mode") + ": " + tr(draft.targetLocaleMode == AutoI18nConfig.TargetLocaleMode.FIXED
							? "autoi18n.option.target_mode.fixed" : "autoi18n.option.target_mode.follow_game"),
						() -> {
							draft.targetLocaleMode = draft.targetLocaleMode == AutoI18nConfig.TargetLocaleMode.FIXED
								? AutoI18nConfig.TargetLocaleMode.FOLLOW_GAME : AutoI18nConfig.TargetLocaleMode.FIXED;
							if (fixedLocaleField != null) {
								fixedLocaleField.setEditable(draft.targetLocaleMode == AutoI18nConfig.TargetLocaleMode.FIXED);
							}
						},
						() -> tr("autoi18n.general.effective_target", draft.effectiveTargetLocale(AutoI18nRuntime.gameLocaleForDisplay()),
							AutoI18nRuntime.gameLocaleForDisplay()));
					addLabel(generalLabels, tr("autoi18n.field.fixed_locale"), rightX, y + 6, COLOR_GRAY);
					fixedLocaleField = new UiTextField(rightX + labelWidth, y, valueWidth, 20, 64, false, "zh_cn / ja_jp / en_us");
					fixedLocaleField.setValue(draft.fixedTargetLocale);
					fixedLocaleField.setEditable(draft.targetLocaleMode == AutoI18nConfig.TargetLocaleMode.FIXED);
					generalFields.add(fixedLocaleField);
				}
				case 1 -> {
					addToggle(left, y, columnWidth, "autoi18n.option.auto_startup", () -> draft.autoTranslateOnStartup,
						v -> draft.autoTranslateOnStartup = v);
					addToggle(rightX, y, columnWidth, "autoi18n.option.auto_reload", () -> draft.autoTranslateAfterReload,
						v -> draft.autoTranslateAfterReload = v);
				}
				case 2 -> {
					addToggle(left, y, columnWidth, "autoi18n.option.overwrite_existing",
						() -> draft.overwriteExistingMachineTranslations, v -> draft.overwriteExistingMachineTranslations = v);
					addToggle(rightX, y, columnWidth, "autoi18n.option.export_missing_only", () -> draft.exportMissingOnly,
						v -> draft.exportMissingOnly = v);
				}
				case 3 -> {
					addLabel(generalLabels, tr("autoi18n.field.batch_size"), left, y + 6, COLOR_GRAY);
					batchSizeField = addNumericField(generalFields, left + labelWidth, y, valueWidth, draft.batchSize);
					addLabel(generalLabels, tr("autoi18n.field.timeout_seconds"), rightX, y + 6, COLOR_GRAY);
					timeoutField = addNumericField(generalFields, rightX + labelWidth, y, valueWidth, draft.timeoutSeconds);
				}
				case 4 -> {
					addLabel(generalLabels, tr("autoi18n.field.max_retries"), left, y + 6, COLOR_GRAY);
					retriesField = addNumericField(generalFields, left + labelWidth, y, valueWidth, draft.maxRetries);
					addLabel(generalLabels, tr("autoi18n.field.request_delay_ms"), rightX, y + 6, COLOR_GRAY);
					delayField = addNumericField(generalFields, rightX + labelWidth, y, valueWidth, draft.requestDelayMs);
				}
				case 5 -> {
					addLabel(generalLabels, tr("autoi18n.field.retry_backoff_ms"), left, y + 6, COLOR_GRAY);
					backoffField = addNumericField(generalFields, left + labelWidth, y, valueWidth, draft.retryBackoffMs);
					addLabel(generalLabels, tr("autoi18n.field.low_coverage_percent"), rightX, y + 6, COLOR_GRAY);
					lowCoverageField = addNumericField(generalFields, rightX + labelWidth, y, valueWidth,
						Math.round(draft.lowCoverageThreshold * 100.0));
				}
				case 6 -> {
					addLabel(generalLabels, tr("autoi18n.field.export_directory"), left, y + 6, COLOR_GRAY);
					exportDirectoryField = new UiTextField(left + labelWidth, y, valueWidth, 20, 512, false, "config/autoi18n/exports");
					exportDirectoryField.setValue(draft.exportDirectory);
					generalFields.add(exportDirectoryField);
					addToggle(rightX, y, columnWidth, "autoi18n.option.overrides_export", () -> draft.useOverridesOnExport,
						v -> draft.useOverridesOnExport = v);
				}
				case 7 -> addLabel(generalLabels, tr("autoi18n.section.protection"), left, y + 6, COLOR_GOLD);
				case 8 -> {
					addToggle(left, y, columnWidth, "autoi18n.protection.printf", () -> draft.protection.checkPrintf,
						v -> draft.protection.checkPrintf = v);
					addToggle(rightX, y, columnWidth, "autoi18n.protection.newlines", () -> draft.protection.checkNewlines,
						v -> draft.protection.checkNewlines = v);
				}
				case 9 -> {
					addToggle(left, y, columnWidth, "autoi18n.protection.formatting_codes", () -> draft.protection.checkFormattingCodes,
						v -> draft.protection.checkFormattingCodes = v);
					addToggle(rightX, y, columnWidth, "autoi18n.protection.brace_placeholders", () -> draft.protection.checkBracePlaceholders,
						v -> draft.protection.checkBracePlaceholders = v);
				}
				case 10 -> {
					addToggle(left, y, columnWidth, "autoi18n.protection.dollar_placeholders", () -> draft.protection.checkDollarPlaceholders,
						v -> draft.protection.checkDollarPlaceholders = v);
					addToggle(rightX, y, columnWidth, "autoi18n.protection.percent_placeholders", () -> draft.protection.checkPercentPlaceholders,
						v -> draft.protection.checkPercentPlaceholders = v);
				}
				case 11 -> addToggle(left, y, columnWidth, "autoi18n.option.translate_chat", () -> draft.translateChatMessages,
					v -> draft.translateChatMessages = v);
				default -> {
				}
			}
		}
		if (generalPageCount > 1) {
			int pagerY = contentBottom - 20;
			int pagerWidth = 86;
			UiButton prev = addButton(generalButtons, left, pagerY, pagerWidth, 20, () -> tr("autoi18n.button.prev"), () -> {
				if (applyGeneral(true) && generalPage > 0) {
					generalPage--;
					rebuild();
				}
			});
			prev.active = generalPage > 0;
			UiButton next = addButton(generalButtons, left + contentWidth - pagerWidth, pagerY, pagerWidth, 20,
				() -> tr("autoi18n.button.next"), () -> {
					if (applyGeneral(true) && generalPage + 1 < generalPageCount) {
						generalPage++;
						rebuild();
					}
				});
			next.active = generalPage + 1 < generalPageCount;
			generalPageText = tr("autoi18n.page.indicator", generalPage + 1, generalPageCount);
			generalPageTextY = pagerY + 6;
		} else {
			generalPageText = "";
		}
	}

	private UiTextField addNumericField(List<UiTextField> list, int x, int y, int w, long value) {
		UiTextField field = new UiTextField(x, y, w, 20, 12, false, "0");
		field.setValue(Long.toString(value));
		list.add(field);
		return field;
	}

	private UiButton addToggle(int x, int y, int width, String labelKey, Supplier<Boolean> getter,
			java.util.function.Consumer<Boolean> setter) {
		return addButton(generalButtons, x, y, width, 20,
			() -> tr(labelKey) + ": " + tr(getter.get() ? "autoi18n.option.on" : "autoi18n.option.off"),
			() -> setter.accept(!getter.get()));
	}

	private void renderGeneral(UiCanvas canvas) {
		for (LabelEntry label : generalLabels) {
			canvas.text(label.text, label.x, label.y, label.color, false);
		}
		for (UiButton button : generalButtons) {
			button.render(canvas, mouseX, mouseY);
		}
		for (UiTextField field : generalFields) {
			field.render(canvas);
		}
		if (!generalPageText.isEmpty()) {
			int textWidth = canvas.textWidth(generalPageText);
			canvas.text(generalPageText, left + (contentWidth - textWidth) / 2, generalPageTextY, COLOR_DIM, false);
		}
	}

	// ------------------------------------------------------------- providers

	private int providerListWidth() {
		return Math.min(190, Math.max(142, contentWidth / 4));
	}

	private void applyProviderEditor() {
		if (providerIndex < 0 || providerIndex >= draft.providers.size() || providerNameField == null) {
			return;
		}
		ProviderProfile profile = draft.providers.get(providerIndex);
		String oldName = profile.name;
		String newName = providerNameField.getValue().trim();
		if (newName.isEmpty()) {
			newName = "provider";
		}
		profile.name = newName;
		if (oldName != null && oldName.equals(draft.activeProvider)) {
			draft.activeProvider = newName;
		}
		for (ProviderFieldBinding binding : providerFieldBindings) {
			profile.settings.put(binding.field.key(), binding.box.getValue().trim());
		}
	}

	private void buildProviders() {
		int listWidth = providerListWidth();
		int rightX = left + listWidth + 10;
		int rightWidth = contentWidth - listWidth - 10;
		int top = contentTop;
		int bottom = contentBottom;

		addLabel(providerLabels, tr("autoi18n.providers.profiles"), left, top + 1, COLOR_GOLD);
		int listTop = top + 13;
		int reserved = 52 + 18;
		int maxRows = Math.max(1, (bottom - reserved - listTop) / 22);
		providerRowsPerPage = maxRows;
		providerPageCount = Math.max(1, (draft.providers.size() + maxRows - 1) / maxRows);
		if (draft.providers.isEmpty()) {
			providerIndex = -1;
			providerPage = 0;
		} else {
			providerIndex = Math.max(0, Math.min(providerIndex, draft.providers.size() - 1));
		}
		int maxPage = Math.max(0, providerPageCount - 1);
		providerPage = Math.max(0, Math.min(providerPage, maxPage));
		if (providerIndex >= 0) {
			int start = providerPage * maxRows;
			if (providerIndex < start || providerIndex >= start + maxRows) {
				providerPage = providerIndex / maxRows;
			}
		}
		int listBottom = bottom - 52;
		if (providerPageCount > 1) {
			int pageY = listBottom - 18;
			int half = (listWidth - 4) / 2;
			UiButton prev = addButton(profileButtons, left, pageY, half, 18, () -> tr("autoi18n.button.prev"), () -> {
				if (applyCurrentTab(true) && providerPage > 0) {
					providerPage--;
					rebuild();
				}
			});
			UiButton next = addButton(profileButtons, left + half + 4, pageY, half, 18, () -> tr("autoi18n.button.next"), () -> {
				if (applyCurrentTab(true) && providerPage + 1 < providerPageCount) {
					providerPage++;
					rebuild();
				}
			});
			next.active = providerPage + 1 < providerPageCount;
			prev.active = providerPage > 0;
		}
		int start = Math.max(0, providerPage) * maxRows;
		int end = Math.min(draft.providers.size(), start + maxRows);
		for (int index = start; index < end; index++) {
			ProviderProfile profile = draft.providers.get(index);
			final int targetIndex = index;
			UiButton button = addButton(profileButtons, left, listTop + (index - start) * 22, listWidth, 20,
				() -> {
					ProviderProfile current = draft.providers.get(Math.min(targetIndex, draft.providers.size() - 1));
					return current.name + (current.name.equals(draft.activeProvider) ? " ★" : "");
				}, () -> {
					if (providerIndex != targetIndex) {
						applyProviderEditor();
						providerTestResult = null;
						localError = "";
						providerIndex = targetIndex;
						providerFieldPage = 0;
						rebuild();
					}
				});
			button.highlighted = index == providerIndex;
		}
		int half = (listWidth - 4) / 2;
		addButton(providerActionButtons, left, bottom - 44, half, 20, () -> tr("autoi18n.button.new_profile"), this::createProviderProfile);
		addButton(providerActionButtons, left + half + 4, bottom - 44, half, 20, () -> tr("autoi18n.button.delete_profile"),
			this::deleteProviderProfile);
		UiButton activate = addButton(providerActionButtons, left, bottom - 20, listWidth, 20,
			() -> tr("autoi18n.button.set_active"), this::activateProviderProfile);
		activate.active = providerIndex >= 0 && providerIndex < draft.providers.size();

		if (providerIndex < 0 || providerIndex >= draft.providers.size()) {
			addLabel(providerLabels, tr("autoi18n.providers.none_selected"), rightX, top + 30, COLOR_GRAY);
			return;
		}

		ProviderProfile profile = draft.providers.get(providerIndex);
		ProviderDescriptor descriptor = ProviderRegistry.builtin().descriptor(profile.type);
		int labelWidth = Math.max(92, Math.min(170, rightWidth / 3));
		int fieldX = rightX + labelWidth;
		int fieldWidth = rightWidth - labelWidth;
		int y = top;

		addLabel(providerLabels, tr("autoi18n.field.profile_name"), rightX, y + 6, COLOR_GRAY);
		providerNameField = new UiTextField(fieldX, y, fieldWidth, 20, 48, false, "openai");
		providerNameField.setValue(profile.name);
		providerFieldsUi.add(providerNameField);
		y += 22;

		addLabel(providerLabels, tr("autoi18n.field.provider_type"), rightX, y + 6, COLOR_GRAY);
		providerTypeButton = addButton(providerActionButtons, fieldX, y, fieldWidth, 20,
			() -> {
				ProviderDescriptor current = ProviderRegistry.builtin().descriptor(draft.providers.get(providerIndex).type);
				return (current == null ? draft.providers.get(providerIndex).type : tr(current.labelKey())) + " ▾";
			}, this::cycleProviderType,
			() -> {
				ProviderDescriptor current = ProviderRegistry.builtin().descriptor(draft.providers.get(providerIndex).type);
				return current == null ? "" : tr(current.descriptionKey());
			});
		y += 24;
		providerTestY = bottom - 20;
		providerFieldPageText = "";

		if (descriptor == null) {
			providerUnknownType = true;
			addLabel(providerLabels, tr("autoi18n.providers.unknown_type"), rightX, y + 6, COLOR_RED);
			return;
		}
		List<ProviderDescriptor.FieldSpec> fields = descriptor.fields();
		int fieldsTop = y;
		int usableHeight = Math.max(22, providerTestY - 4 - fieldsTop);
		int rows = Math.max(1, usableHeight / 22);
		int pageCount = Math.max(1, (fields.size() + rows - 1) / rows);
		if (pageCount > 1) {
			int reduced = Math.max(1, (usableHeight - 12) / 22);
			if (reduced != rows) {
				rows = reduced;
				pageCount = Math.max(1, (fields.size() + rows - 1) / rows);
			}
		}
		providerFieldRowsPerPage = rows;
		providerFieldPageCount = pageCount;
		providerFieldPage = Math.max(0, Math.min(providerFieldPage, pageCount - 1));
		int startField = providerFieldPage * rows;
		int endField = Math.min(fields.size(), startField + rows);
		for (int index = startField; index < endField; index++) {
			ProviderDescriptor.FieldSpec field = fields.get(index);
			int rowY = fieldsTop + (index - startField) * 22;
			addLabel(providerLabels, tr(field.labelKey()) + (field.required() ? " *" : ""), rightX, rowY + 6,
				field.required() ? COLOR_WHITE : COLOR_GRAY);
			int maxLength = switch (field.key()) {
				case "baseUrl" -> 512;
				case "headersJson", "bodyTemplate", "extraBodyJson" -> 2048;
				default -> 512;
			};
			UiTextField box = new UiTextField(fieldX, rowY, fieldWidth, 20, maxLength, field.secret(), tr(field.hintKey()));
			box.setValue(profile.setting(field.key()));
			providerFieldsUi.add(box);
			providerFieldBindings.add(new ProviderFieldBinding(field, box));
		}
		if (pageCount > 1) {
			int navWidth = 58;
			int testWidth = Math.max(90, rightWidth - (navWidth + 4) * 2);
			providerTestButton = addButton(providerActionButtons, rightX, providerTestY, testWidth, 20,
				() -> tr("autoi18n.button.test_connection"), this::testProviderConnection,
				() -> tr("autoi18n.provider.editor_hint"));
			UiButton prev = addButton(providerActionButtons, rightX + testWidth + 4, providerTestY, navWidth, 20,
				() -> tr("autoi18n.button.prev"), () -> {
					applyProviderEditor();
					if (providerFieldPage > 0) {
						providerFieldPage--;
						rebuild();
					}
				});
			prev.active = providerFieldPage > 0;
			UiButton next = addButton(providerActionButtons, rightX + testWidth + 4 + navWidth + 4, providerTestY,
				rightWidth - testWidth - 8 - navWidth, 20, () -> tr("autoi18n.button.next"), () -> {
					applyProviderEditor();
					if (providerFieldPage + 1 < providerFieldPageCount) {
						providerFieldPage++;
						rebuild();
					}
				});
			next.active = providerFieldPage + 1 < pageCount;
			providerFieldPageText = tr("autoi18n.page.indicator", providerFieldPage + 1, pageCount);
			providerFieldPageTextY = providerTestY - 13;
		} else {
			providerTestButton = addButton(providerActionButtons, rightX, providerTestY, Math.min(170, rightWidth), 20,
				() -> tr("autoi18n.button.test_connection"), this::testProviderConnection,
				() -> tr("autoi18n.provider.editor_hint"));
		}
	}

	private void renderProviders(UiCanvas canvas) {
		for (LabelEntry label : providerLabels) {
			canvas.text(label.text, label.x, label.y, label.color, false);
		}
		int listWidth = providerListWidth();
		if (providerPageCount > 1) {
			int pageY = contentBottom - 52 - 18 - 11;
			String page = tr("autoi18n.providers.page", providerPage + 1, providerPageCount);
			canvas.text(UiRender.truncate(canvas, page, listWidth), left, pageY, COLOR_GRAY, false);
		}
		for (UiButton button : profileButtons) {
			button.render(canvas, mouseX, mouseY);
		}
		for (UiButton button : providerActionButtons) {
			button.render(canvas, mouseX, mouseY);
		}
		for (UiTextField field : providerFieldsUi) {
			field.render(canvas);
		}
		if (providerIndex < 0 || providerIndex >= draft.providers.size() || providerUnknownType) {
			return;
		}
		if (!providerFieldPageText.isEmpty()) {
			int rightX = left + listWidth + 10;
			int rightWidth = contentWidth - listWidth - 10;
			int textWidth = canvas.textWidth(providerFieldPageText);
			canvas.text(providerFieldPageText, rightX + rightWidth - textWidth, providerFieldPageTextY, COLOR_DIM, false);
		}
	}

	private void createProviderProfile() {
		applyProviderEditor();
		String type = "openai_compatible";
		if (providerIndex >= 0 && providerIndex < draft.providers.size()) {
			type = draft.providers.get(providerIndex).type;
		}
		if (ProviderRegistry.builtin().descriptor(type) == null) {
			type = ProviderRegistry.builtin().descriptors().get(0).typeId();
		}
		String name = type;
		int suffix = 2;
		while (draft.findProfile(name) != null) {
			name = type + "_" + suffix++;
		}
		ProviderProfile profile = new ProviderProfile(name, type);
		ProviderDescriptor descriptor = ProviderRegistry.builtin().descriptor(type);
		if (descriptor != null) {
			for (ProviderDescriptor.FieldSpec field : descriptor.fields()) {
				profile.settings.put(field.key(), "");
			}
		}
		draft.providers.add(profile);
		providerIndex = draft.providers.size() - 1;
		providerFieldPage = 0;
		providerTestResult = null;
		localError = "";
		rebuild();
	}

	private void deleteProviderProfile() {
		applyProviderEditor();
		if (providerIndex < 0 || providerIndex >= draft.providers.size()) {
			return;
		}
		String removedName = draft.providers.get(providerIndex).name;
		draft.providers.remove(providerIndex);
		if (removedName.equals(draft.activeProvider)) {
			draft.activeProvider = draft.providers.isEmpty() ? "" : draft.providers.get(0).name;
		}
		providerIndex = Math.min(providerIndex, draft.providers.size() - 1);
		providerFieldPage = 0;
		providerTestResult = null;
		localError = "";
		rebuild();
	}

	private void activateProviderProfile() {
		applyProviderEditor();
		if (providerIndex < 0 || providerIndex >= draft.providers.size()) {
			return;
		}
		if (!validateProviderProfiles(true)) {
			rebuild();
			return;
		}
		draft.activeProvider = draft.providers.get(providerIndex).name;
		setNotice(tr("autoi18n.notice.active_provider", draft.activeProvider));
		rebuild();
	}

	private void cycleProviderType() {
		applyProviderEditor();
		if (providerIndex < 0 || providerIndex >= draft.providers.size()) {
			return;
		}
		ProviderProfile profile = draft.providers.get(providerIndex);
		List<ProviderDescriptor> descriptors = ProviderRegistry.builtin().descriptors();
		int current = 0;
		for (int i = 0; i < descriptors.size(); i++) {
			if (descriptors.get(i).typeId().equals(profile.type)) {
				current = i;
				break;
			}
		}
		profile.type = descriptors.get((current + 1) % descriptors.size()).typeId();
		providerFieldPage = 0;
		providerTestResult = null;
		localError = "";
		rebuild();
	}

	private void testProviderConnection() {
		applyProviderEditor();
		if (providerIndex < 0 || providerIndex >= draft.providers.size()) {
			return;
		}
		if (!validateProviderProfiles(true)) {
			rebuild();
			return;
		}
		ProviderProfile testProfile = draft.providers.get(providerIndex).copy();
		providerTestResult = null;
		providerTestProfileName = testProfile.name;
		updateStates();
		AutoI18nRuntime.startProviderTest(testProfile, result -> providerTestResult = result);
	}

	// ------------------------------------------------------------ namespaces

	private void buildNamespaces() {
		shownInventory = AutoI18nRuntime.inventory();
		if (namespaceEditorOpen && shownInventory.namespace(editorNamespace) != null) {
			buildNamespaceEditor();
			return;
		}
		namespaceEditorOpen = false;
		namespaceWarning = !shownInventory.modsWithoutEnUsLang().isEmpty();
		namespaceRowsTop = contentTop + (namespaceWarning ? 27 : 15);
		namespaceListBottom = contentBottom - 24;
		int maxRows = Math.max(1, (namespaceListBottom - namespaceRowsTop) / 22);
		List<NamespaceInventory> namespaces = new ArrayList<>(shownInventory.namespaces().values());
		namespacePageCount = Math.max(1, (namespaces.size() + maxRows - 1) / maxRows);
		namespacePage = Math.max(0, Math.min(namespacePage, namespacePageCount - 1));
		if (selectedNamespace == null || shownInventory.namespace(selectedNamespace) == null) {
			selectedNamespace = namespaces.isEmpty() ? null : namespaces.get(0).namespace();
		}
		int start = namespacePage * maxRows;
		int end = Math.min(namespaces.size(), start + maxRows);
		int selectWidth = Math.min(150, Math.max(96, contentWidth / 4));
		int translateWidth = 78;
		for (int index = start; index < end; index++) {
			NamespaceInventory namespace = namespaces.get(index);
			final String name = namespace.namespace();
			int rowY = namespaceRowsTop + (index - start) * 22;
			UiButton select = addButton(namespaceButtons, left, rowY, selectWidth, 20, () -> name, () -> selectedNamespace = name);
			select.highlighted = name.equals(selectedNamespace);
			UiButton translate = addButton(namespaceButtons, left + contentWidth - translateWidth, rowY, translateWidth, 20,
				() -> tr("autoi18n.button.translate"), () -> AutoI18nRuntime.startTranslate(name));
			namespaceRows.add(new NamespaceRow(namespace, name, rowY, selectWidth, translateWidth, select, translate));
		}
		int buttonGap = 4;
		int usable = contentWidth - buttonGap * 5;
		int weights = 105 + 68 + 88 + 92 + 52 + 54;
		int translateAllWidth = usable * 105 / weights;
		int exportWidth = usable * 68 / weights;
		int rescanWidth = usable * 88 / weights;
		int editWidth = usable * 92 / weights;
		int prevWidth = usable * 52 / weights;
		int nextWidth = usable * 54 / weights;
		int x = left;
		int y = contentBottom - 20;
		namespaceTranslateAllButton = addButton(namespaceButtons, x, y, translateAllWidth, 20,
			() -> tr("autoi18n.button.translate_all"), () -> AutoI18nRuntime.startTranslate("all"));
		x += translateAllWidth + buttonGap;
		namespaceExportButton = addButton(namespaceButtons, x, y, exportWidth, 20, () -> tr("autoi18n.button.export"),
			AutoI18nRuntime::startExport);
		x += exportWidth + buttonGap;
		namespaceRescanButton = addButton(namespaceButtons, x, y, rescanWidth, 20, () -> tr("autoi18n.button.rescan"),
			() -> AutoI18nRuntime.startScan(false, "manual"));
		x += rescanWidth + buttonGap;
		namespaceEditButton = addButton(namespaceButtons, x, y, editWidth, 20, () -> tr("autoi18n.button.edit_translations"),
			this::openNamespaceEditor);
		namespaceEditButton.active = selectedNamespace != null;
		x += editWidth + buttonGap;
		namespacePrevButton = addButton(namespaceButtons, x, y, prevWidth, 20, () -> tr("autoi18n.button.prev"), () -> {
			if (namespacePage > 0) {
				namespacePage--;
				rebuild();
			}
		});
		x += prevWidth + buttonGap;
		namespaceNextButton = addButton(namespaceButtons, x, y, nextWidth, 20, () -> tr("autoi18n.button.next"), () -> {
			if (namespacePage + 1 < namespacePageCount) {
				namespacePage++;
				rebuild();
			}
		});
		namespacePrevButton.active = namespacePage > 0;
		namespaceNextButton.active = namespacePage + 1 < namespacePageCount;
	}

	private void openNamespaceEditor() {
		if (selectedNamespace == null) {
			return;
		}
		NamespaceInventory namespace = shownInventory.namespace(selectedNamespace);
		if (namespace == null) {
			return;
		}
		editorNamespace = selectedNamespace;
		editorLocale = AutoI18nRuntime.effectiveTargetLocale();
		editorValues = new TreeMap<>(AutoI18nRuntime.editorDisplayValues(editorNamespace));
		for (String key : namespace.enUs().keySet()) {
			editorValues.putIfAbsent(key, "");
		}
		editorKeys.clear();
		editorKeys.addAll(editorValues.keySet());
		editorBaseValues = new TreeMap<>(editorValues);
		editorOriginalOverrides = new TreeMap<>(AutoI18nRuntime.editorOverrides(editorLocale, editorNamespace));
		editorPage = 0;
		namespaceEditorOpen = true;
		localError = "";
		rebuild();
	}

	private void buildNamespaceEditor() {
		int headerHeight = 15;
		int rowsTop = contentTop + headerHeight;
		int buttonsY = contentBottom - 20;
		int rowsPerPage = Math.max(1, (buttonsY - 4 - rowsTop) / 22);
		editorRowsPerPage = rowsPerPage;
		editorPageCount = Math.max(1, (editorKeys.size() + rowsPerPage - 1) / rowsPerPage);
		editorPage = Math.max(0, Math.min(editorPage, editorPageCount - 1));
		editorHeaderText = tr("autoi18n.editor.header", editorNamespace, editorLocale, editorKeys.size(),
			editorPage + 1, editorPageCount);
		editorKeyLabelWidth = Math.min(200, Math.max(140, contentWidth * 2 / 5));
		NamespaceInventory namespace = shownInventory.namespace(editorNamespace);
		int start = editorPage * rowsPerPage;
		int end = Math.min(editorKeys.size(), start + rowsPerPage);
		for (int index = start; index < end; index++) {
			String key = editorKeys.get(index);
			int y = rowsTop + (index - start) * 22;
			addLabel(editorLabels, key, left, y + 6, editorOriginalOverrides.containsKey(key) ? COLOR_CYAN : COLOR_WHITE);
			String source = namespace == null ? "" : namespace.enUs().getOrDefault(key, "");
			UiTextField field = new UiTextField(left + editorKeyLabelWidth + 4, y,
				contentWidth - editorKeyLabelWidth - 4, 20, 2048, false, source);
			field.setValue(editorValues.getOrDefault(key, ""));
			editorBindings.add(new EditorBinding(key, field));
		}
		int gap = 4;
		int usable = contentWidth - gap * 3;
		int weights = 80 + 70 + 70 + 150;
		int backWidth = usable * 80 / weights;
		int prevWidth = usable * 70 / weights;
		int nextWidth = usable * 70 / weights;
		int x = left;
		int y = buttonsY;
		addButton(editorButtons, x, y, backWidth, 20, () -> tr("autoi18n.button.back"), this::closeNamespaceEditor);
		x += backWidth + gap;
		UiButton prev = addButton(editorButtons, x, y, prevWidth, 20, () -> tr("autoi18n.button.prev"), () -> {
			applyEditorPage();
			if (editorPage > 0) {
				editorPage--;
				rebuild();
			}
		});
		prev.active = editorPage > 0;
		x += prevWidth + gap;
		UiButton next = addButton(editorButtons, x, y, nextWidth, 20, () -> tr("autoi18n.button.next"), () -> {
			applyEditorPage();
			if (editorPage + 1 < editorPageCount) {
				editorPage++;
				rebuild();
			}
		});
		next.active = editorPage + 1 < editorPageCount;
		x += nextWidth + gap;
		addButton(editorButtons, x, y, usable - backWidth - prevWidth - nextWidth, 20, () -> tr("autoi18n.button.apply"),
			this::saveNamespaceEditor);
		editorPageText = tr("autoi18n.page.indicator", editorPage + 1, editorPageCount);
		editorPageTextY = buttonsY - 13;
	}

	private void applyEditorPage() {
		for (EditorBinding binding : editorBindings) {
			String value = binding.field.getValue();
			editorValues.put(binding.key, value == null ? "" : value.trim());
		}
	}

	private void saveNamespaceEditor() {
		applyEditorPage();
		int result = commitEditor(true);
		if (result < 0) {
			rebuild();
			return;
		}
		if (result > 0) {
			setNotice(tr("autoi18n.notice.editor_saved", result));
		}
		rebuild();
	}

	private void closeNamespaceEditor() {
		applyEditorPage();
		int result = commitEditor(true);
		if (result < 0) {
			rebuild();
			return;
		}
		namespaceEditorOpen = false;
		if (result > 0) {
			setNotice(tr("autoi18n.notice.editor_saved", result));
		}
		rebuild();
	}

	private int commitEditor(boolean reportErrors) {
		applyEditorPage();
		NamespaceInventory namespace = shownInventory.namespace(editorNamespace);
		if (namespace == null) {
			return 0;
		}
		Map<String, String> updated = new TreeMap<>(editorOriginalOverrides);
		int modified = 0;
		String firstError = "";
		int errorCount = 0;
		for (String key : editorKeys) {
			String before = editorBaseValues.getOrDefault(key, "");
			String after = editorValues.getOrDefault(key, "");
			before = before == null ? "" : before.trim();
			after = after == null ? "" : after.trim();
			if (after.equals(before)) {
				continue;
			}
			if (after.isEmpty()) {
				if (updated.remove(key) != null) {
					modified++;
				}
				continue;
			}
			ValidationResult validation = PlaceholderValidator.validate(namespace.enUs().getOrDefault(key, ""), after,
				draft.protection);
			if (!validation.valid()) {
				errorCount++;
				if (firstError.isEmpty()) {
					firstError = tr("autoi18n.error.override_invalid", key, validation.summary());
				}
				continue;
			}
			String previous = updated.put(key, after);
			if (!after.equals(previous)) {
				modified++;
			}
		}
		if (errorCount > 0) {
			if (reportErrors) {
				localError = errorCount > 1 ? firstError + " (+" + (errorCount - 1) + ")" : firstError;
			}
			return -1;
		}
		boolean changed = modified > 0 || !updated.equals(editorOriginalOverrides);
		if (changed) {
			if (!AutoI18nRuntime.saveOverrides(editorLocale, editorNamespace, updated)) {
				if (reportErrors) {
					localError = tr("autoi18n.error.override_save_failed");
				}
				return -1;
			}
			editorOriginalOverrides = new TreeMap<>(updated);
			Map<String, String> newBase = new TreeMap<>();
			for (String key : editorKeys) {
				newBase.put(key, editorValues.getOrDefault(key, "").trim());
			}
			editorBaseValues = newBase;
			for (String key : editorKeys) {
				editorValues.put(key, newBase.getOrDefault(key, ""));
			}
		}
		return modified;
	}

	private void renderNamespaces(UiCanvas canvas) {
		if (namespaceEditorOpen) {
			renderNamespaceEditor(canvas);
			return;
		}
		LanguageInventory inventory = shownInventory;
		String target = AutoI18nRuntime.effectiveTargetLocale();
		CoverageStats overall = inventory.overallStats(target);
		String summary = tr("autoi18n.namespaces.summary", inventory.namespaces().size(), target, overall.enUsKeys(),
			overall.translatedKeys(), Math.round(overall.coverage() * 100.0) + "%", inventory.missingKeyCount(target),
			namespacePage + 1, namespacePageCount);
		canvas.text(UiRender.truncate(canvas, summary, contentWidth), left, contentTop, COLOR_CYAN, false);
		if (namespaceWarning) {
			String warning = tr("autoi18n.namespaces.warning_no_lang", inventory.modsWithoutEnUsLang().size());
			canvas.text(UiRender.truncate(canvas, warning, contentWidth), left, contentTop + 11, COLOR_YELLOW, false);
		}
		for (UiButton button : namespaceButtons) {
			button.render(canvas, mouseX, mouseY);
		}
		if (namespaceRows.isEmpty()) {
			canvas.text(tr("autoi18n.namespaces.empty"), left, namespaceRowsTop + 16, COLOR_GRAY, false);
			return;
		}
		AutoI18nConfig currentConfig = AutoI18nRuntime.configCopy();
		for (NamespaceRow row : namespaceRows) {
			NamespaceInventory namespace = row.namespace;
			boolean selected = row.name.equals(selectedNamespace);
			if (selected) {
				canvas.fill(left - 3, row.y - 1, left + contentWidth + 3, row.y + 21, COLOR_SELECTED);
			}
			row.selectButton.highlighted = selected;
			row.selectButton.render(canvas, mouseX, mouseY);
			row.translateButton.render(canvas, mouseX, mouseY);
			CoverageStats stats = namespace.stats(target);
			String modNames = modNames(namespace.modNames());
			String info = namespace.hasEnUs()
				? tr("autoi18n.namespace.row_info", modNames, stats.enUsKeys(), stats.translatedKeys(),
					Math.round(stats.coverage() * 100.0) + "%", stats.missingKeys())
				: tr("autoi18n.namespace.no_en_us", modNames);
			if (namespace.hasEnUs() && stats.enUsKeys() > 0 && stats.coverage() < currentConfig.lowCoverageThreshold) {
				info += " ⚠";
			}
			int infoX = left + row.selectWidth + 8;
			int infoWidth = Math.max(20, contentWidth - row.selectWidth - row.translateWidth - 20);
			canvas.text(UiRender.truncate(canvas, info, infoWidth), infoX, row.y + 6,
				namespace.hasEnUs() ? (selected ? COLOR_WHITE : COLOR_GRAY) : COLOR_YELLOW, false);
		}
	}

	private void renderNamespaceEditor(UiCanvas canvas) {
		canvas.text(UiRender.truncate(canvas, editorHeaderText, contentWidth), left, contentTop, COLOR_CYAN, false);
		for (LabelEntry label : editorLabels) {
			canvas.text(UiRender.truncate(canvas, label.text, editorKeyLabelWidth), label.x, label.y, label.color, false);
		}
		for (EditorBinding binding : editorBindings) {
			binding.field.render(canvas);
		}
		if (!editorPageText.isEmpty()) {
			int textWidth = canvas.textWidth(editorPageText);
			canvas.text(editorPageText, left + contentWidth - textWidth, editorPageTextY, COLOR_DIM, false);
		}
		for (UiButton button : editorButtons) {
			button.render(canvas, mouseX, mouseY);
		}
	}

	private static String modNames(Map<String, String> modNames) {
		List<String> names = new ArrayList<>();
		for (Map.Entry<String, String> entry : modNames.entrySet()) {
			String name = entry.getValue();
			names.add(name == null || name.isBlank() ? entry.getKey() : name);
		}
		return String.join(", ", names);
	}

	// ---------------------------------------------------------------- report

	private void buildReport() {
		int buttonGap = 4;
		int usable = contentWidth - buttonGap * 3;
		int exportWidth = usable * 110 / 385;
		int refreshWidth = usable * 100 / 385;
		int pagerWidth = usable * 85 / 385;
		int x = left;
		int y = contentBottom - 20;
		addButton(reportButtons, x, y, exportWidth, 20, () -> tr("autoi18n.button.export_all"), AutoI18nRuntime::startExport);
		x += exportWidth + buttonGap;
		addButton(reportButtons, x, y, refreshWidth, 20, () -> tr("autoi18n.button.refresh_report"), () -> {
			AutoI18nRuntime.reloadLastReportFromDisk();
			reportRevision = -1;
		});
		x += refreshWidth + buttonGap;
		reportPrevButton = addButton(reportButtons, x, y, pagerWidth, 20, () -> tr("autoi18n.button.prev"), () -> {
			if (reportPage > 0) {
				reportPage--;
			}
		});
		x += pagerWidth + buttonGap;
		reportNextButton = addButton(reportButtons, x, y, usable - exportWidth - refreshWidth - pagerWidth, 20,
			() -> tr("autoi18n.button.next"), () -> {
				if (reportPage + 1 < reportPageCount) {
					reportPage++;
				}
			});
		reportRevision = -1;
		reportVisualWidth = -1;
		rebuildReportRaw();
	}

	private void addReportLine(LocalizedText text, int color) {
		reportRaw.add(new StyledLine(tr(text), color));
	}

	private void addReportLine(String literal, int color) {
		reportRaw.add(new StyledLine(literal, color));
	}

	private void rebuildReportRaw() {
		reportRaw.clear();
		reportRevision = AutoI18nRuntime.revision();
		LanguageInventory inventory = AutoI18nRuntime.inventory();
		AutoI18nConfig currentConfig = AutoI18nRuntime.configCopy();
		String target = AutoI18nRuntime.effectiveTargetLocale();
		RuntimeStatus status = AutoI18nRuntime.status();

		addReportLine(LocalizedText.of("autoi18n.report.section_runtime"), COLOR_GOLD);
		addReportLine(tr(status.message), status.lastError.isBlank() ? COLOR_CYAN : COLOR_RED);
		if (!status.lastError.isBlank()) {
			addReportLine(LocalizedText.of("autoi18n.report.last_error", status.lastError), COLOR_RED);
		}
		if (!AutoI18nRuntime.configWarning().isBlank()) {
			addReportLine(LocalizedText.of("autoi18n.report.config_warning", AutoI18nRuntime.configWarning()), COLOR_YELLOW);
		}
		addReportLine(LocalizedText.of("autoi18n.report.hardcoded_note"), COLOR_YELLOW);
		reportRaw.add(new StyledLine("", COLOR_GRAY));

		addReportLine(LocalizedText.of("autoi18n.report.section_export"), COLOR_GOLD);
		ExportReport report = AutoI18nRuntime.lastReport();
		if (report == null) {
			addReportLine(LocalizedText.of("autoi18n.report.no_export"), COLOR_GRAY);
		} else {
			addReportLine(LocalizedText.of("autoi18n.report.export_meta", report.generatedAt, report.targetLocale,
				report.provider), COLOR_GRAY);
			addReportLine(LocalizedText.of("autoi18n.report.export_totals", report.totalNamespaces,
				report.totalEnUsKeys, report.totalOriginalTranslated, report.totalAddedTranslations,
				report.totalFailedKeys, report.totalOverridesApplied), COLOR_WHITE);
			addReportLine(LocalizedText.of("autoi18n.report.export_coverage",
				Math.round(report.overallCoverageBefore * 100.0) + "%", Math.round(report.overallCoverageAfter * 100.0) + "%"),
				COLOR_CYAN);
			addReportLine(LocalizedText.of("autoi18n.report.export_directory", report.exportDirectory), COLOR_DIM);
			if (report.failures != null) {
				int shown = 0;
				for (ExportReport.FailureReport failure : report.failures) {
					if (shown >= 80) {
						addReportLine(LocalizedText.of("autoi18n.report.more_failures", report.failures.size() - shown), COLOR_DIM);
						break;
					}
					addReportLine(LocalizedText.of("autoi18n.report.failure_entry", failure.namespace, failure.key,
						failure.ownerMod, failure.reason), COLOR_RED);
					shown++;
				}
			}
		}
		reportRaw.add(new StyledLine("", COLOR_GRAY));

		addReportLine(LocalizedText.of("autoi18n.report.section_low_coverage",
			Math.round(currentConfig.lowCoverageThreshold * 100.0) + "%"), COLOR_GOLD);
		List<NamespaceInventory> lowCoverage = inventory.lowCoverageNamespaces(target, currentConfig.lowCoverageThreshold);
		if (lowCoverage.isEmpty()) {
			addReportLine(LocalizedText.of("autoi18n.report.none"), COLOR_GRAY);
		} else {
			for (NamespaceInventory namespace : lowCoverage) {
				CoverageStats stats = namespace.stats(target);
				addReportLine(LocalizedText.of("autoi18n.report.low_coverage_entry", namespace.namespace(),
					modNames(namespace.modNames()), Math.round(stats.coverage() * 100.0) + "%", stats.translatedKeys(),
					stats.enUsKeys()), COLOR_YELLOW);
			}
		}
		reportRaw.add(new StyledLine("", COLOR_GRAY));

		addReportLine(LocalizedText.of("autoi18n.report.section_no_lang"), COLOR_GOLD);
		List<ModSummary> noLang = inventory.modsWithoutEnUsLang();
		if (noLang.isEmpty()) {
			addReportLine(LocalizedText.of("autoi18n.report.none"), COLOR_GRAY);
		} else {
			for (ModSummary mod : noLang) {
				addReportLine(LocalizedText.of("autoi18n.report.no_lang_entry", mod.modName(), mod.modId()), COLOR_YELLOW);
			}
		}
		if (!inventory.warnings().isEmpty()) {
			reportRaw.add(new StyledLine("", COLOR_GRAY));
			addReportLine(LocalizedText.of("autoi18n.report.section_scan_warnings"), COLOR_GOLD);
			for (String warning : inventory.warnings()) {
				addReportLine(warning, COLOR_DIM);
			}
		}
		reportVisual.clear();
		reportVisualWidth = -1;
	}

	private void ensureReportVisual(UiCanvas canvas) {
		if (reportRevision != AutoI18nRuntime.revision()) {
			rebuildReportRaw();
		}
		if (reportVisualWidth == contentWidth && !reportVisual.isEmpty()) {
			return;
		}
		reportVisual.clear();
		for (StyledLine line : reportRaw) {
			if (line.text.isEmpty()) {
				reportVisual.add(new StyledLine("", line.color));
				continue;
			}
			for (String wrapped : UiRender.wrap(canvas, line.text, contentWidth)) {
				reportVisual.add(new StyledLine(wrapped, line.color));
			}
		}
		reportVisualWidth = contentWidth;
		updateReportPages(canvas);
	}

	private int reportLinesPerPage(UiCanvas canvas) {
		return Math.max(1, (contentBottom - 12 - contentTop) / Math.max(1, canvas.lineHeight()));
	}

	private void updateReportPages(UiCanvas canvas) {
		int perPage = reportLinesPerPage(canvas);
		reportPageCount = Math.max(1, (reportVisual.size() + perPage - 1) / perPage);
		reportPage = Math.max(0, Math.min(reportPage, reportPageCount - 1));
		if (reportPrevButton != null) {
			reportPrevButton.active = reportPage > 0;
		}
		if (reportNextButton != null) {
			reportNextButton.active = reportPage + 1 < reportPageCount;
		}
	}

	private void renderReport(UiCanvas canvas) {
		ensureReportVisual(canvas);
		int perPage = reportLinesPerPage(canvas);
		int start = reportPage * perPage;
		int end = Math.min(reportVisual.size(), start + perPage);
		int y = contentTop;
		for (int i = start; i < end; i++) {
			StyledLine line = reportVisual.get(i);
			canvas.text(line.text, left, y, line.color, false);
			y += canvas.lineHeight();
		}
		String page = tr("autoi18n.report.page", reportPage + 1, reportPageCount);
		canvas.text(page, left, contentBottom - 31, COLOR_DIM, false);
		for (UiButton button : reportButtons) {
			button.render(canvas, mouseX, mouseY);
		}
	}

	// ---------------------------------------------------------------- input

	private boolean clickButtons(List<UiButton> list) {
		for (UiButton button : new ArrayList<>(list)) {
			if (button.mouseClicked(mouseX, mouseY, 0)) {
				return true;
			}
		}
		return false;
	}

	private boolean clickFields(List<UiTextField> list) {
		for (UiTextField field : list) {
			if (field.mouseClicked(mouseX, mouseY, 0)) {
				focusedField = field;
				return true;
			}
		}
		return false;
	}

	private boolean clickEditorFields() {
		if (!namespaceEditorOpen) {
			return false;
		}
		for (EditorBinding binding : editorBindings) {
			if (binding.field.mouseClicked(mouseX, mouseY, 0)) {
				focusedField = binding.field;
				return true;
			}
		}
		return false;
	}

	public boolean mouseClicked(double mx, double my, int button) {
		mouseX = (int) mx;
		mouseY = (int) my;
		if (button != 0) {
			return false;
		}
		if (clickButtons(footerButtons) || clickButtons(tabButtons)) {
			return true;
		}
		UiTextField previousFocus = focusedField;
		focusedField = null;
		boolean fieldHit = false;
		switch (tab) {
			case GENERAL -> fieldHit = clickFields(generalFields);
			case PROVIDERS -> fieldHit = clickFields(providerFieldsUi);
			case NAMESPACES -> fieldHit = clickEditorFields();
			default -> {
			}
		}
		if (previousFocus != null && previousFocus != focusedField) {
			previousFocus.setFocused(false);
		}
		if (fieldHit) {
			return true;
		}
		return switch (tab) {
			case GENERAL -> clickButtons(generalButtons);
			case PROVIDERS -> clickButtons(profileButtons) || clickButtons(providerActionButtons);
			case NAMESPACES -> namespaceEditorOpen ? clickButtons(editorButtons) : clickButtons(namespaceButtons);
			case REPORT -> clickButtons(reportButtons);
		};
	}

	public boolean keyPressed(int keyCode, int modifiers) {
		if (focusedField != null) {
			if (keyCode == UiTextField.KEY_ESCAPE || keyCode == UiTextField.KEY_TAB || keyCode == UiTextField.KEY_ENTER) {
				focusedField.setFocused(false);
				focusedField = null;
				return true;
			}
			if (focusedField.keyPressed(keyCode, modifiers, host)) {
				return true;
			}
		}
		return false;
	}

	public boolean charTyped(char c) {
		return focusedField != null && focusedField.charTyped(c);
	}

	public void tick() {
		if (noticeTicks > 0) {
			noticeTicks--;
		}
		if (tab == Tab.NAMESPACES && shownInventory != AutoI18nRuntime.inventory()) {
			rebuild();
			return;
		}
		if (tab == Tab.REPORT && reportRevision != AutoI18nRuntime.revision()) {
			rebuildReportRaw();
		}
		updateStates();
	}

	private void updateStates() {
		boolean busy = AutoI18nRuntime.isBusy();
		RuntimeStatus status = AutoI18nRuntime.status();
		if (applyButton != null) {
			applyButton.active = !busy;
		}
		if (reloadButton != null) {
			reloadButton.active = !busy;
		}
		if (stopButton != null) {
			stopButton.active = busy && status.cancellable;
		}
		if (providerTestButton != null) {
			providerTestButton.active = !busy && providerIndex >= 0 && providerIndex < draft.providers.size();
		}
		for (NamespaceRow row : namespaceRows) {
			row.translateButton.active = !busy && row.namespace.hasEnUs();
		}
		if (namespaceTranslateAllButton != null) {
			namespaceTranslateAllButton.active = !busy && !shownInventory.namespaces().isEmpty();
		}
		if (namespaceExportButton != null) {
			namespaceExportButton.active = !busy;
		}
		if (namespaceRescanButton != null) {
			namespaceRescanButton.active = !busy;
		}
	}

	// --------------------------------------------------------------- render

	public void render(UiCanvas canvas, int mx, int my) {
		this.mouseX = mx;
		this.mouseY = my;
		updateStates();
		canvas.fill(0, 0, width, height, 0x99000000);
		canvas.fill(left - 8, 18, left + contentWidth + 8, height - 18, COLOR_PANEL);
		String title = tr("autoi18n.config.title");
		canvas.text(title, (width - canvas.textWidth(title)) / 2, 8, COLOR_WHITE, true);
		for (UiButton button : tabButtons) {
			button.render(canvas, mouseX, mouseY);
		}
		switch (tab) {
			case GENERAL -> renderGeneral(canvas);
			case PROVIDERS -> renderProviders(canvas);
			case NAMESPACES -> renderNamespaces(canvas);
			case REPORT -> renderReport(canvas);
		}
		renderFooter(canvas);
		renderHoverTooltip(canvas);
	}

	private void renderFooter(UiCanvas canvas) {
		for (UiButton button : footerButtons) {
			button.render(canvas, mouseX, mouseY);
		}
		int y = footerY - 12;
		String line;
		int color;
		if (!localError.isEmpty()) {
			line = localError;
			color = COLOR_RED;
		} else if (noticeTicks > 0) {
			line = notice;
			color = COLOR_GREEN;
		} else if (tab == Tab.PROVIDERS && providerTestResult != null) {
			line = tr(providerTestResult.success() ? "autoi18n.provider.test_success" : "autoi18n.provider.test_failed",
				providerTestProfileName, providerTestResult.message());
			color = providerTestResult.success() ? COLOR_GREEN : COLOR_RED;
		} else {
			String contextHint = focusedContextHint();
			if (contextHint != null) {
				line = contextHint;
				color = COLOR_GRAY;
			} else {
				RuntimeStatus status = AutoI18nRuntime.status();
				String message = tr(status.message);
				line = status.lastError.isBlank() ? message : message + " · " + status.lastError;
				color = status.lastError.isBlank() ? COLOR_CYAN : COLOR_RED;
			}
		}
		canvas.text(UiRender.truncate(canvas, line, contentWidth), left, y, color, false);
	}

	private String focusedContextHint() {
		if (focusedField == null) {
			return null;
		}
		if (tab == Tab.NAMESPACES && namespaceEditorOpen) {
			for (EditorBinding binding : editorBindings) {
				if (binding.field == focusedField) {
					NamespaceInventory namespace = shownInventory.namespace(editorNamespace);
					String source = namespace == null ? "" : namespace.enUs().getOrDefault(binding.key, "");
					return tr("autoi18n.editor.source_hint", source);
				}
			}
		}
		if (tab == Tab.PROVIDERS) {
			for (ProviderFieldBinding binding : providerFieldBindings) {
				if (binding.box == focusedField) {
					return tr(binding.field.hintKey());
				}
			}
		}
		return null;
	}

	private void renderHoverTooltip(UiCanvas canvas) {
		for (UiButton button : allVisibleButtons()) {
			if (button.active && button.hovered(mouseX, mouseY)) {
				String tooltip = button.tooltipText();
				if (tooltip != null && !tooltip.isEmpty()) {
					List<String> lines = UiRender.wrap(canvas, tooltip, Math.min(220, contentWidth));
					int boxWidth = 0;
					for (String line : lines) {
						boxWidth = Math.max(boxWidth, canvas.textWidth(line));
					}
					boxWidth += 8;
					int boxHeight = lines.size() * canvas.lineHeight() + 6;
					int tx = Math.min(mouseX + 10, width - boxWidth - 4);
					int ty = Math.min(mouseY + 10, height - boxHeight - 4);
					canvas.fill(tx, ty, tx + boxWidth, ty + boxHeight, 0xF010141B);
					int lineY = ty + 3;
					for (String line : lines) {
						canvas.text(line, tx + 4, lineY, COLOR_WHITE, false);
						lineY += canvas.lineHeight();
					}
				}
				return;
			}
		}
	}

	private List<UiButton> allVisibleButtons() {
		List<UiButton> all = new ArrayList<>();
		all.addAll(tabButtons);
		all.addAll(footerButtons);
		switch (tab) {
			case GENERAL -> all.addAll(generalButtons);
			case PROVIDERS -> {
				all.addAll(profileButtons);
				all.addAll(providerActionButtons);
			}
			case NAMESPACES -> {
				if (namespaceEditorOpen) {
					all.addAll(editorButtons);
				} else {
					all.addAll(namespaceButtons);
				}
			}
			case REPORT -> all.addAll(reportButtons);
		}
		return all;
	}
}
