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
import dev.sinecraft.autoi18n.core.TranslationProgress;
import dev.sinecraft.autoi18n.core.ValidationResult;
import dev.sinecraft.autoi18n.core.provider.ProviderDescriptor;
import dev.sinecraft.autoi18n.core.provider.ProviderRateLimits;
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
		LOW_COVERAGE("autoi18n.field.low_coverage_percent"),
		TOTAL_CONCURRENCY("autoi18n.field.total_concurrency");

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
	private UiTextField batchSizeField;
	private UiTextField timeoutField;
	private UiTextField retriesField;
	private UiTextField delayField;
	private UiTextField backoffField;
	private UiTextField lowCoverageField;
	private UiTextField exportDirectoryField;
	private UiTextField totalConcurrencyField;
	private int generalScroll;
	private int generalRowsPerPage = 11;

	private static final int GENERAL_TOTAL_ROWS = 11;

	private final List<UiButton> profileButtons = new ArrayList<>();
	private final List<UiButton> providerActionButtons = new ArrayList<>();
	private final List<UiTextField> providerFieldsUi = new ArrayList<>();
	private final List<LabelEntry> providerLabels = new ArrayList<>();
	private int providerIndex;
	private int providerScroll;
	private int providerScrollAnchor = -1;
	private int providerVisibleRows = 1;
	private int providerListX1;
	private int providerListX2;
	private int providerListY1;
	private int providerListY2;
	private boolean providerListScrollable;
	private UiTextField providerNameField;
	private UiButton providerTypeButton;
	private UiButton providerTestButton;
	private UiButton providerHelpButton;
	private final List<ProviderFieldBinding> providerFieldBindings = new ArrayList<>();
	private ProviderTestResult providerTestResult;
	private String providerTestProfileName = "";
	private int providerTestY;
	private int providerFieldScroll;
	private int providerFieldRowsPerPage = 1;
	private boolean providerFieldScrollable;
	private int providerFieldsX1;
	private int providerFieldsX2;
	private int providerFieldsY1;
	private int providerFieldsY2;
	private boolean providerTesting;
	private boolean providerUnknownType;

	private final List<UiButton> namespaceButtons = new ArrayList<>();
	private final List<NamespaceRow> namespaceRows = new ArrayList<>();
	private final List<LabelEntry> namespaceLabels = new ArrayList<>();
	private LanguageInventory shownInventory = LanguageInventory.empty();
	private String selectedNamespace;
	private int namespaceScroll;
	private int namespaceScrollAnchor = -1;
	private int namespaceVisibleRows = 1;
	private boolean namespaceListScrollable;
	private UiButton namespaceTranslateAllButton;
	private UiButton namespaceExportButton;
	private UiButton namespaceRescanButton;
	private UiButton namespaceEditButton;
	private int namespaceRowsTop;
	private int namespaceListBottom;
	private boolean namespaceWarning;
	private String namespaceWarningText = "";

	private boolean namespaceEditorOpen;
	private String editorNamespace = "";
	private String editorLocale = "";
	private int editorScroll;
	private int editorRowsPerPage = 1;
	private int editorKeyLabelWidth;
	private int editorRowsTop;
	private int editorRowsBottom;
	private boolean editorScrollable;
	private final List<String> editorKeys = new ArrayList<>();
	private final List<EditorBinding> editorBindings = new ArrayList<>();
	private final List<UiButton> editorButtons = new ArrayList<>();
	private final List<LabelEntry> editorLabels = new ArrayList<>();
	private Map<String, String> editorValues = new TreeMap<>();
	private Map<String, String> editorBaseValues = new TreeMap<>();
	private Map<String, String> editorOriginalOverrides = new TreeMap<>();
	private String editorHeaderText = "";

	private final List<UiButton> reportButtons = new ArrayList<>();
	private final List<StyledLine> reportRaw = new ArrayList<>();
	private final List<StyledLine> reportVisual = new ArrayList<>();
	private int reportRevision = -1;
	private int reportVisualWidth = -1;
	private int reportScroll;
	private int reportVisibleLines = 1;
	private boolean reportScrollable;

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

	int generalScrollTop() {
		return generalScroll;
	}

	int generalScrollMax() {
		return Math.max(0, GENERAL_TOTAL_ROWS - generalRowsPerPage);
	}

	int namespaceScrollTop() {
		return namespaceScroll;
	}

	int namespaceScrollMax() {
		return Math.max(0, shownInventory.namespaces().size() - namespaceVisibleRows);
	}

	int providerFieldScrollTop() {
		return providerFieldScroll;
	}

	int providerScrollTop() {
		return providerScroll;
	}

	int providerScrollMax() {
		return Math.max(0, draft.providers.size() - providerVisibleRows);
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
		batchSizeField = null;
		timeoutField = null;
		retriesField = null;
		delayField = null;
		backoffField = null;
		lowCoverageField = null;
		exportDirectoryField = null;
		totalConcurrencyField = null;
		providerNameField = null;
		providerTypeButton = null;
		providerTestButton = null;
		providerHelpButton = null;
		providerUnknownType = false;
		namespaceTranslateAllButton = null;
		namespaceExportButton = null;
		namespaceRescanButton = null;
		namespaceEditButton = null;
		editorBindings.clear();
		editorButtons.clear();
		editorLabels.clear();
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
		if (totalConcurrencyField != null) {
			if (!checkRange(reportErrors, GeneralField.TOTAL_CONCURRENCY, totalConcurrencyField.getValue(), 1, 50)) {
				return false;
			}
			draft.maxConcurrency = Integer.parseInt(totalConcurrencyField.getValue().trim());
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
		int totalRows = GENERAL_TOTAL_ROWS;
		int available = Math.max(step, contentBottom - contentTop);
		int rowsPerPage;
		if (available >= totalRows * step + 2) {
			rowsPerPage = totalRows;
		} else {
			int usable = available - 2 - 24;
			rowsPerPage = Math.max(1, usable / step);
		}
		generalRowsPerPage = rowsPerPage;
		generalScroll = Math.max(0, Math.min(generalScroll, Math.max(0, totalRows - rowsPerPage)));
		int pageStart = generalScroll;
		int pageEnd = Math.min(totalRows, pageStart + rowsPerPage);
		int baseY = contentTop + 2;
		for (int row = pageStart; row < pageEnd; row++) {
			int y = baseY + (row - pageStart) * step;
			switch (row + 1) {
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
				case 11 -> {
					addToggle(left, y, columnWidth, "autoi18n.option.translate_chat", () -> draft.translateChatMessages,
						v -> draft.translateChatMessages = v);
					addLabel(generalLabels, tr("autoi18n.field.total_concurrency"), rightX, y + 6, COLOR_GRAY);
					totalConcurrencyField = addNumericField(generalFields, rightX + labelWidth, y, valueWidth,
						draft.maxConcurrency);
				}
				default -> {
				}
			}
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
		renderScrollbar(canvas, left + contentWidth - 2, contentTop + 2,
			contentTop + 2 + generalRowsPerPage * 22, generalScroll, generalScrollMax(), GENERAL_TOTAL_ROWS);
	}

	private static void renderScrollbar(UiCanvas canvas, int x, int top, int bottom, int scroll, int maxScroll, int total) {
		int trackHeight = bottom - top;
		if (total <= 0 || maxScroll <= 0 || trackHeight <= 12) {
			return;
		}
		int visible = Math.max(1, total - maxScroll);
		int thumbHeight = Math.max(12, trackHeight * visible / total);
		int thumbY = top + (trackHeight - thumbHeight) * scroll / Math.max(1, maxScroll);
		canvas.fill(x, top, x + 2, bottom, 0x553E4754);
		canvas.fill(x, thumbY, x + 2, thumbY + thumbHeight, 0xFF66E0FF);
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
		int listBottom = bottom - 52;
		int visibleRows = Math.max(1, (listBottom - listTop) / 22);
		providerVisibleRows = visibleRows;
		providerListScrollable = draft.providers.size() > visibleRows;
		if (draft.providers.isEmpty()) {
			providerIndex = -1;
			providerScroll = 0;
		} else {
			providerIndex = Math.max(0, Math.min(providerIndex, draft.providers.size() - 1));
		}
		int maxScroll = Math.max(0, draft.providers.size() - visibleRows);
		providerScroll = Math.max(0, Math.min(providerScroll, maxScroll));
		if (providerIndex >= 0 && providerIndex != providerScrollAnchor) {
			if (providerIndex < providerScroll || providerIndex >= providerScroll + visibleRows) {
				providerScroll = Math.max(0, Math.min(providerIndex, maxScroll));
			}
		}
		providerScrollAnchor = providerIndex;
		providerListX1 = left;
		providerListX2 = left + listWidth;
		providerListY1 = listTop;
		providerListY2 = listTop + visibleRows * 22;
		int start = providerScroll;
		int end = Math.min(draft.providers.size(), start + visibleRows);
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
						providerFieldScroll = 0;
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

		if (descriptor == null) {
			providerUnknownType = true;
			addLabel(providerLabels, tr("autoi18n.providers.unknown_type"), rightX, y + 6, COLOR_RED);
			return;
		}
		List<ProviderDescriptor.FieldSpec> fields = descriptor.fields();
		int fieldsTop = y;
		int usableHeight = Math.max(22, providerTestY - 4 - fieldsTop);
		int rows = Math.max(1, usableHeight / 22);
		providerFieldRowsPerPage = rows;
		int maxFieldsScroll = Math.max(0, fields.size() - rows);
		providerFieldScroll = Math.max(0, Math.min(providerFieldScroll, maxFieldsScroll));
		providerFieldScrollable = maxFieldsScroll > 0;
		providerFieldsX1 = rightX;
		providerFieldsX2 = rightX + rightWidth;
		providerFieldsY1 = fieldsTop;
		providerFieldsY2 = providerTestY - 4;
		int startField = providerFieldScroll;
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
			String initialValue = profile.setting(field.key());
			if (initialValue.isBlank() && "concurrency".equals(field.key())) {
				initialValue = Integer.toString(ProviderRateLimits.defaultConcurrency(profile.type));
			} else if (initialValue.isBlank() && "requestDelayMs".equals(field.key())) {
				initialValue = Long.toString(ProviderRateLimits.defaultRequestDelayMs(profile.type));
			}
			box.setValue(initialValue);
			providerFieldsUi.add(box);
			providerFieldBindings.add(new ProviderFieldBinding(field, box));
		}
		int helpWidth = Math.min(150, rightWidth / 2);
		int testWidth = Math.min(170, rightWidth - helpWidth - 4);
		providerHelpButton = addButton(providerActionButtons, rightX, providerTestY, helpWidth, 20,
			() -> tr("autoi18n.button.provider_help"), this::openProviderHelp,
			() -> providerHelpUrl(draft.providers.get(providerIndex).type));
		providerTestButton = addButton(providerActionButtons, rightX + helpWidth + 4, providerTestY, testWidth, 20,
			() -> tr("autoi18n.button.test_connection"), this::testProviderConnection,
			() -> tr("autoi18n.provider.editor_hint"));
	}

	private void openProviderHelp() {
		if (providerIndex < 0 || providerIndex >= draft.providers.size()) {
			return;
		}
		String url = providerHelpUrl(draft.providers.get(providerIndex).type);
		if (url.isEmpty()) {
			return;
		}
		host.openUri(url);
		setNotice(tr("autoi18n.notice.provider_help_opened", url));
	}

	private static String providerHelpUrl(String type) {
		if (type == null) {
			return "";
		}
		return switch (type) {
			case "free_auto" -> "https://github.com/sinecraft-dev/autoi18n#翻译服务";
			case "bing_free" -> "https://www.bing.com/translator";
			case "google_free" -> "https://translate.google.com/";
			case "mymemory" -> "https://mymemory.translated.net/doc/spec.php";
			case "openai_compatible" -> "https://platform.deepseek.com/api_keys";
			case "anthropic" -> "https://console.anthropic.com/settings/keys";
			case "gemini" -> "https://aistudio.google.com/apikey";
			case "deepl" -> "https://www.deepl.com/your-account/keys";
			case "google_v2" -> "https://console.cloud.google.com/apis/credentials";
			case "azure_translator" -> "https://portal.azure.com/";
			case "baidu" -> "https://fanyi-api.baidu.com/chooseaccount";
			case "youdao" -> "https://ai.youdao.com/console/#/service-singleton/text-translation";
			case "tencent_tmt" -> "https://console.cloud.tencent.com/tmt";
			case "aliyun_mt" -> "https://mt.console.aliyun.com/";
			case "volcengine_mt" -> "https://console.volcengine.com/translate";
			case "aws_translate" -> "https://console.aws.amazon.com/translate/home";
			case "libretranslate" -> "https://github.com/LibreTranslate/LibreTranslate";
			case "ollama" -> "https://ollama.com/download";
			default -> "";
		};
	}

	private void renderProviders(UiCanvas canvas) {
		for (LabelEntry label : providerLabels) {
			canvas.text(label.text, label.x, label.y, label.color, false);
		}
		int listWidth = providerListWidth();
		if (providerListScrollable) {
			int trackHeight = providerVisibleRows * 22;
			int total = Math.max(1, draft.providers.size());
			int thumbHeight = Math.max(12, trackHeight * providerVisibleRows / total);
			int maxScroll = providerScrollMax();
			int thumbY = providerListY1 + (trackHeight - thumbHeight) * providerScroll / Math.max(1, maxScroll);
			canvas.fill(providerListX2 - 2, providerListY1, providerListX2, providerListY1 + trackHeight, 0x553E4754);
			canvas.fill(providerListX2 - 2, thumbY, providerListX2, thumbY + thumbHeight, 0xFF66E0FF);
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
		if (providerFieldScrollable) {
			int fieldCount = ProviderRegistry.builtin().descriptor(draft.providers.get(providerIndex).type) == null ? 0
				: ProviderRegistry.builtin().descriptor(draft.providers.get(providerIndex).type).fields().size();
			renderScrollbar(canvas, providerFieldsX2 + 2, providerFieldsY1, providerFieldsY2, providerFieldScroll,
				Math.max(0, fieldCount - providerFieldRowsPerPage), fieldCount);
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
		profile.settings.put("concurrency", Integer.toString(ProviderRateLimits.defaultConcurrency(type)));
		profile.settings.put("requestDelayMs", Long.toString(ProviderRateLimits.defaultRequestDelayMs(type)));
		draft.providers.add(profile);
		providerIndex = draft.providers.size() - 1;
		providerFieldScroll = 0;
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
		providerFieldScroll = 0;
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
		providerFieldScroll = 0;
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
		providerTesting = true;
		updateStates();
		boolean started = AutoI18nRuntime.startProviderTest(testProfile, result -> {
			providerTesting = false;
			providerTestResult = result;
		});
		if (!started) {
			providerTesting = false;
			updateStates();
		}
	}

	// ------------------------------------------------------------ namespaces

	private void buildNamespaces() {
		shownInventory = AutoI18nRuntime.inventory();
		if (namespaceEditorOpen && shownInventory.namespace(editorNamespace) != null) {
			buildNamespaceEditor();
			return;
		}
		namespaceEditorOpen = false;
		String targetLocale = AutoI18nRuntime.effectiveTargetLocale();
		int otherLangNoEnUs = shownInventory.modsWithLangFilesButNoEnUs(targetLocale).size();
		int noLang = shownInventory.modsWithoutAnyLang().size();
		namespaceWarning = otherLangNoEnUs > 0 || noLang > 0;
		namespaceWarningText = namespaceWarning
			? tr("autoi18n.namespaces.warning_no_lang", otherLangNoEnUs, noLang) : "";
		namespaceRowsTop = contentTop + (namespaceWarning ? 27 : 15);
		namespaceListBottom = contentBottom - 24;
		int maxRows = Math.max(1, (namespaceListBottom - namespaceRowsTop) / 22);
		namespaceVisibleRows = maxRows;
		List<NamespaceInventory> namespaces = new ArrayList<>(shownInventory.namespaces().values());
		namespaceListScrollable = namespaces.size() > maxRows;
		if (selectedNamespace == null || shownInventory.namespace(selectedNamespace) == null) {
			selectedNamespace = namespaces.isEmpty() ? null : namespaces.get(0).namespace();
		}
		int maxScroll = Math.max(0, namespaces.size() - maxRows);
		namespaceScroll = Math.max(0, Math.min(namespaceScroll, maxScroll));
		int selectedIndex = -1;
		for (int i = 0; i < namespaces.size(); i++) {
			if (namespaces.get(i).namespace().equals(selectedNamespace)) {
				selectedIndex = i;
				break;
			}
		}
		if (selectedIndex >= 0 && selectedIndex != namespaceScrollAnchor) {
			if (selectedIndex < namespaceScroll || selectedIndex >= namespaceScroll + maxRows) {
				namespaceScroll = Math.max(0, Math.min(selectedIndex, maxScroll));
			}
		}
		namespaceScrollAnchor = selectedIndex;
		int start = namespaceScroll;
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
		int usable = contentWidth - buttonGap * 3;
		int weights = 105 + 68 + 88 + 92;
		int translateAllWidth = usable * 105 / weights;
		int exportWidth = usable * 68 / weights;
		int rescanWidth = usable * 88 / weights;
		int editWidth = usable - translateAllWidth - exportWidth - rescanWidth;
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
		editorScroll = 0;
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
		editorRowsTop = rowsTop;
		editorRowsBottom = rowsTop + rowsPerPage * 22;
		int maxScroll = Math.max(0, editorKeys.size() - rowsPerPage);
		editorScroll = Math.max(0, Math.min(editorScroll, maxScroll));
		editorScrollable = maxScroll > 0;
		editorHeaderText = tr("autoi18n.editor.header", editorNamespace, editorLocale, editorKeys.size());
		editorKeyLabelWidth = Math.min(200, Math.max(140, contentWidth * 2 / 5));
		NamespaceInventory namespace = shownInventory.namespace(editorNamespace);
		int start = editorScroll;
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
		int usable = contentWidth - gap;
		int backWidth = Math.min(160, usable / 3);
		int x = left;
		int y = buttonsY;
		addButton(editorButtons, x, y, backWidth, 20, () -> tr("autoi18n.button.back"), this::closeNamespaceEditor);
		x += backWidth + gap;
		addButton(editorButtons, x, y, usable - backWidth, 20, () -> tr("autoi18n.button.apply"),
			this::saveNamespaceEditor);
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
			overall.translatedKeys(), Math.round(overall.coverage() * 100.0) + "%", inventory.missingKeyCount(target));
		canvas.text(UiRender.truncate(canvas, summary, contentWidth), left, contentTop, COLOR_CYAN, false);
		if (namespaceWarning && !namespaceWarningText.isEmpty()) {
			canvas.text(UiRender.truncate(canvas, namespaceWarningText, contentWidth), left, contentTop + 11, COLOR_YELLOW, false);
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
			int liveTranslated = AutoI18nRuntime.liveTranslatedCount(namespace, target);
			int totalKeys = stats.enUsKeys();
			int liveMissing = Math.max(0, totalKeys - liveTranslated);
			double liveCoverage = totalKeys == 0 ? (liveMissing == 0 ? 1.0 : 0.0) : (double) liveTranslated / totalKeys;
			String modNames = displayModNames(namespace.namespace(), namespace.modNames());
			String info;
			if (namespace.hasEnUs()) {
				info = modNames.isEmpty()
					? tr("autoi18n.namespace.row_info_nomod", totalKeys, liveTranslated,
						Math.round(liveCoverage * 100.0) + "%", liveMissing)
					: tr("autoi18n.namespace.row_info", modNames, totalKeys, liveTranslated,
						Math.round(liveCoverage * 100.0) + "%", liveMissing);
			} else {
				int targetKeys = namespace.language(target).size();
				if (targetKeys > 0) {
					info = modNames.isEmpty()
						? tr("autoi18n.namespace.has_target_only_nomod", targetKeys, target)
						: tr("autoi18n.namespace.has_target_only", modNames, targetKeys, target);
				} else {
					info = modNames.isEmpty() ? tr("autoi18n.namespace.no_en_us_nomod")
						: tr("autoi18n.namespace.no_en_us", modNames);
				}
			}
			if (namespace.hasEnUs() && totalKeys > 0 && liveCoverage < currentConfig.lowCoverageThreshold) {
				info += " ⚠";
			}
			int infoX = left + row.selectWidth + 8;
			int infoWidth = Math.max(20, contentWidth - row.selectWidth - row.translateWidth - 20);
			canvas.text(UiRender.truncate(canvas, info, infoWidth), infoX, row.y + 6,
				namespace.hasEnUs() ? (selected ? COLOR_WHITE : COLOR_GRAY) : COLOR_YELLOW, false);
		}
		if (namespaceListScrollable) {
			renderScrollbar(canvas, left + contentWidth - 2, namespaceRowsTop, namespaceRowsTop + namespaceVisibleRows * 22,
				namespaceScroll, namespaceScrollMax(), inventory.namespaces().size());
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
		if (editorScrollable) {
			renderScrollbar(canvas, left + contentWidth - 2, editorRowsTop, editorRowsBottom, editorScroll,
				Math.max(0, editorKeys.size() - editorRowsPerPage), editorKeys.size());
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

	private static String displayModNames(String namespace, Map<String, String> modNames) {
		List<String> names = new ArrayList<>();
		for (Map.Entry<String, String> entry : modNames.entrySet()) {
			String name = entry.getValue();
			String shown = name == null || name.isBlank() ? entry.getKey() : name;
			if (namespace != null && shown.equalsIgnoreCase(namespace)) {
				continue;
			}
			names.add(shown);
		}
		return String.join(", ", names);
	}

	// ---------------------------------------------------------------- report

	private void buildReport() {
		int buttonGap = 4;
		int usable = contentWidth - buttonGap;
		int exportWidth = usable / 2;
		int x = left;
		int y = contentBottom - 20;
		addButton(reportButtons, x, y, exportWidth, 20, () -> tr("autoi18n.button.export_all"), AutoI18nRuntime::startExport);
		x += exportWidth + buttonGap;
		addButton(reportButtons, x, y, usable - exportWidth, 20, () -> tr("autoi18n.button.refresh_report"), () -> {
			AutoI18nRuntime.reloadLastReportFromDisk();
			reportRevision = -1;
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
		if (status.busy && status.progress != null) {
			TranslationProgress progress = status.progress;
			addReportLine(LocalizedText.of("autoi18n.report.live_header", status.providerName), COLOR_GOLD);
			if (!status.currentNamespace.isBlank()) {
				addReportLine(LocalizedText.of("autoi18n.report.live_namespace", status.currentNamespace,
					status.namespaceIndex, status.namespaceTotal), COLOR_CYAN);
			}
			addReportLine(LocalizedText.of("autoi18n.report.live_progress", progress.processed(), progress.total(),
				progress.translated(), progress.failed(), progress.cacheHits(), progress.overridesResolved(),
				progress.batches(), progress.requests()), COLOR_WHITE);
			if (progress.currentKey() != null && !progress.currentKey().isBlank()) {
				addReportLine(LocalizedText.of("autoi18n.report.live_current_key", progress.currentKey()), COLOR_GRAY);
			}
			addReportLine(LocalizedText.of("autoi18n.report.live_totals", status.totalTranslated, status.totalFailed,
				status.totalCacheHits, status.totalRequests), COLOR_DIM);
			reportRaw.add(new StyledLine("", COLOR_GRAY));
		}
		List<LocalizedText> liveActivity = AutoI18nRuntime.liveActivity();
		if (!liveActivity.isEmpty()) {
			addReportLine(LocalizedText.of("autoi18n.report.live_activity_title"), COLOR_GOLD);
			int from = Math.max(0, liveActivity.size() - 12);
			for (int i = from; i < liveActivity.size(); i++) {
				LocalizedText entry = liveActivity.get(i);
				String text = tr(entry);
				int color = "autoi18n.live.key_failed".equals(entry.key()) ? COLOR_RED
					: "autoi18n.live.request".equals(entry.key()) ? COLOR_CYAN : COLOR_GRAY;
				reportRaw.add(new StyledLine(text, color));
			}
			reportRaw.add(new StyledLine("", COLOR_GRAY));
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
		List<ModSummary> otherLangNoEnUs = inventory.modsWithLangFilesButNoEnUs(target);
		List<ModSummary> noLang = inventory.modsWithoutAnyLang();
		addReportLine(LocalizedText.of("autoi18n.report.no_lang_other_summary", otherLangNoEnUs.size()), COLOR_YELLOW);
		if (otherLangNoEnUs.isEmpty()) {
			addReportLine(LocalizedText.of("autoi18n.report.none"), COLOR_GRAY);
		} else {
			for (ModSummary mod : otherLangNoEnUs) {
				addReportLine(LocalizedText.of("autoi18n.report.no_lang_other_entry", mod.modName(), mod.modId(),
					String.join(", ", mod.locales())), COLOR_YELLOW);
			}
		}
		addReportLine(LocalizedText.of("autoi18n.report.no_lang_none_summary", noLang.size()), COLOR_DIM);
		int shownNoLang = 0;
		for (ModSummary mod : noLang) {
			if (shownNoLang >= 40) {
				addReportLine(LocalizedText.of("autoi18n.report.more_entries", noLang.size() - shownNoLang), COLOR_DIM);
				break;
			}
			addReportLine(LocalizedText.of("autoi18n.report.no_lang_entry", mod.modName(), mod.modId()), COLOR_DIM);
			shownNoLang++;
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
		updateReportScroll(canvas);
	}

	private int reportVisibleLineCount(UiCanvas canvas) {
		return Math.max(1, (contentBottom - 24 - contentTop) / Math.max(1, canvas.lineHeight()));
	}

	private void updateReportScroll(UiCanvas canvas) {
		reportVisibleLines = reportVisibleLineCount(canvas);
		reportScrollable = reportVisual.size() > reportVisibleLines;
		reportScroll = Math.max(0, Math.min(reportScroll, Math.max(0, reportVisual.size() - reportVisibleLines)));
	}

	private void renderReport(UiCanvas canvas) {
		ensureReportVisual(canvas);
		updateReportScroll(canvas);
		int start = reportScroll;
		int end = Math.min(reportVisual.size(), start + reportVisibleLines);
		int y = contentTop;
		for (int i = start; i < end; i++) {
			StyledLine line = reportVisual.get(i);
			canvas.text(line.text, left, y, line.color, false);
			y += canvas.lineHeight();
		}
		if (reportScrollable) {
			renderScrollbar(canvas, left + contentWidth - 2, contentTop, contentTop + reportVisibleLines * canvas.lineHeight(),
				reportScroll, Math.max(0, reportVisual.size() - reportVisibleLines), reportVisual.size());
		}
		if (!reportVisual.isEmpty()) {
			String page = tr("autoi18n.report.page", start + 1, end, reportVisual.size());
			canvas.text(page, left, contentBottom - 31, COLOR_DIM, false);
		}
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

	public boolean mouseScrolled(double mx, double my, double scrollAmount) {
		int delta = (int) Math.signum(scrollAmount);
		if (delta == 0) {
			return false;
		}
		if (tab == Tab.GENERAL) {
			if (mx < left || mx >= left + contentWidth || my < contentTop || my >= contentBottom) {
				return false;
			}
			if (!applyGeneral(true)) {
				return true;
			}
			int next = Math.max(0, Math.min(generalScroll - delta, generalScrollMax()));
			if (next != generalScroll) {
				generalScroll = next;
				rebuild();
			}
			return true;
		}
		if (tab == Tab.PROVIDERS) {
			if (providerListScrollable && mx >= providerListX1 && mx < providerListX2
				&& my >= providerListY1 && my < providerListY2) {
				int next = Math.max(0, Math.min(providerScroll - delta, providerScrollMax()));
				if (next != providerScroll) {
					providerScroll = next;
					rebuild();
				}
				return true;
			}
			if (providerFieldScrollable && mx >= providerFieldsX1 && mx < providerFieldsX2
				&& my >= providerFieldsY1 && my < providerFieldsY2) {
				applyProviderEditor();
				ProviderDescriptor descriptor = providerIndex >= 0 && providerIndex < draft.providers.size()
					? ProviderRegistry.builtin().descriptor(draft.providers.get(providerIndex).type) : null;
				int fieldCount = descriptor == null ? 0 : descriptor.fields().size();
				int maxScroll = Math.max(0, fieldCount - providerFieldRowsPerPage);
				int next = Math.max(0, Math.min(providerFieldScroll - delta, maxScroll));
				if (next != providerFieldScroll) {
					providerFieldScroll = next;
					rebuild();
				}
				return true;
			}
			return false;
		}
		if (tab == Tab.NAMESPACES) {
			if (namespaceEditorOpen) {
				if (!editorScrollable || mx < left || mx >= left + contentWidth
					|| my < editorRowsTop || my >= editorRowsBottom) {
					return false;
				}
				applyEditorPage();
				int maxScroll = Math.max(0, editorKeys.size() - editorRowsPerPage);
				int next = Math.max(0, Math.min(editorScroll - delta, maxScroll));
				if (next != editorScroll) {
					editorScroll = next;
					rebuild();
				}
				return true;
			}
			if (!namespaceListScrollable || mx < left || mx >= left + contentWidth
				|| my < namespaceRowsTop || my >= namespaceListBottom) {
				return false;
			}
			int maxScroll = namespaceScrollMax();
			int next = Math.max(0, Math.min(namespaceScroll - delta, maxScroll));
			if (next != namespaceScroll) {
				namespaceScroll = next;
				rebuild();
			}
			return true;
		}
		if (tab == Tab.REPORT) {
			if (mx < left || mx >= left + contentWidth || my < contentTop || my >= contentBottom) {
				return false;
			}
			int maxScroll = Math.max(0, reportVisual.size() - reportVisibleLines);
			if (maxScroll <= 0) {
				return false;
			}
			int next = Math.max(0, Math.min(reportScroll - delta, maxScroll));
			if (next != reportScroll) {
				reportScroll = next;
			}
			return true;
		}
		return false;
	}

	public boolean hasFocusedField() {
		return focusedField != null;
	}

	public int[] focusedFieldBounds() {
		if (focusedField == null) {
			return null;
		}
		return new int[] { focusedField.x, focusedField.y, focusedField.width, focusedField.height };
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
			providerTestButton.active = !providerTesting && providerIndex >= 0 && providerIndex < draft.providers.size();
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
				if (status.busy && status.progress != null) {
					TranslationProgress progress = status.progress;
					String currentKey = progress.currentKey() == null || progress.currentKey().isBlank() ? "…"
						: progress.currentKey();
					message = message + " · " + tr("autoi18n.status.translating_progress", progress.processed(),
						progress.total(), status.totalTranslated, status.totalFailed, status.totalCacheHits,
						status.totalRequests, currentKey);
				}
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
