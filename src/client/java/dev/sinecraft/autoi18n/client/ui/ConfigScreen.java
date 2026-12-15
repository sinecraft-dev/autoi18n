package dev.sinecraft.autoi18n.client.ui;

import dev.sinecraft.autoi18n.client.ClientRuntime;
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
import dev.sinecraft.autoi18n.core.ProviderProfile;
import dev.sinecraft.autoi18n.core.provider.ProviderDescriptor;
import dev.sinecraft.autoi18n.core.provider.ProviderRegistry;
import net.minecraft.client.gui.GuiGraphicsExtractor;
import net.minecraft.client.gui.components.Button;
import net.minecraft.client.gui.components.EditBox;
import net.minecraft.client.gui.components.Tooltip;
import net.minecraft.client.gui.screens.Screen;
import net.minecraft.network.chat.Component;
import net.minecraft.network.chat.Style;
import net.minecraft.util.FormattedCharSequence;

import java.util.ArrayList;
import java.util.HashSet;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.function.Consumer;
import java.util.function.Supplier;

public final class ConfigScreen extends Screen {
	private enum Tab {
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

	private final Screen parent;
	private Tab tab = Tab.GENERAL;
	private AutoI18nConfig draft;
	private AutoI18nConfig savedConfig;

	private Component localError = Component.empty();
	private Component notice = Component.empty();
	private int noticeTicks;

	private final List<Button> tabButtons = new ArrayList<>();
	private final List<LabelRef> labels = new ArrayList<>();
	private Button applyButton;
	private Button reloadButton;
	private Button stopButton;
	private Button doneButton;

	private Button targetModeButton;
	private Button overwriteButton;
	private Button exportMissingButton;
	private Button overridesExportButton;
	private final List<ToggleBinding> generalToggles = new ArrayList<>();
	private EditBox fixedLocaleBox;
	private EditBox batchSizeBox;
	private EditBox timeoutBox;
	private EditBox retriesBox;
	private EditBox delayBox;
	private EditBox backoffBox;
	private EditBox lowCoverageBox;
	private EditBox exportDirectoryBox;

	private Button providerTestButton;
	private EditBox providerNameBox;
	private Button providerTypeButton;
	private final List<FieldBinding> providerFields = new ArrayList<>();
	private final List<ProfileButton> profileButtons = new ArrayList<>();
	private Button providerNewButton;
	private Button providerDeleteButton;
	private Button providerActivateButton;
	private Button providerPrevButton;
	private Button providerNextButton;
	private int providerIndex;
	private int providerPage;
	private String selectedNamespace;
	private int namespacePage;
	private int reportPage;
	private ProviderTestResult providerTestResult;
	private String providerTestProfileName = "";
	private int providerPageCount = 1;
	private int providerRowsPerPage = 1;

	private Button namespaceTranslateAllButton;
	private Button namespaceExportButton;
	private Button namespaceRescanButton;
	private Button namespacePrevButton;
	private Button namespaceNextButton;
	private final List<NamespaceRow> namespaceRows = new ArrayList<>();
	private LanguageInventory shownInventory = LanguageInventory.empty();
	private int namespacePageCount = 1;

	private Button reportExportButton;
	private Button reportRefreshButton;
	private Button reportPrevButton;
	private Button reportNextButton;
	private final List<VisualLine> reportLines = new ArrayList<>();
	private int reportPageCount = 1;
	private int reportRevision = -1;

	public ConfigScreen(Screen parent) {
		super(Component.translatable("autoi18n.config.title"));
		this.parent = parent;
		this.draft = ClientRuntime.configCopy();
		this.savedConfig = draft.copy();
	}

	@Override
	protected void init() {
		resetWidgets();
		buildTabBar();
		switch (tab) {
			case GENERAL -> buildGeneral();
			case PROVIDERS -> buildProviders();
			case NAMESPACES -> buildNamespaces();
			case REPORT -> buildReport();
		}
		buildFooter();
		updateButtonStates();
	}

	private void resetWidgets() {
		tabButtons.clear();
		labels.clear();
		applyButton = null;
		reloadButton = null;
		stopButton = null;
		doneButton = null;
		targetModeButton = null;
		overwriteButton = null;
		exportMissingButton = null;
		overridesExportButton = null;
		generalToggles.clear();
		fixedLocaleBox = null;
		batchSizeBox = null;
		timeoutBox = null;
		retriesBox = null;
		delayBox = null;
		backoffBox = null;
		lowCoverageBox = null;
		exportDirectoryBox = null;
		providerTestButton = null;
		providerNameBox = null;
		providerTypeButton = null;
		providerFields.clear();
		profileButtons.clear();
		providerNewButton = null;
		providerDeleteButton = null;
		providerActivateButton = null;
		providerPrevButton = null;
		providerNextButton = null;
		providerPageCount = 1;
		providerRowsPerPage = 1;
		namespaceTranslateAllButton = null;
		namespaceExportButton = null;
		namespaceRescanButton = null;
		namespacePrevButton = null;
		namespaceNextButton = null;
		namespaceRows.clear();
		namespacePageCount = 1;
		reportExportButton = null;
		reportRefreshButton = null;
		reportPrevButton = null;
		reportNextButton = null;
		reportLines.clear();
		reportPageCount = 1;
	}

	private int left() {
		return Math.max(8, (width - Math.min(760, width - 16)) / 2);
	}

	private int contentWidth() {
		return Math.min(760, width - 16);
	}

	private int contentTop() {
		return 50;
	}

	private int footerY() {
		return height - 26;
	}

	private int contentBottom() {
		return footerY() - 20;
	}

	private int gap() {
		return 6;
	}

	private void addLabel(String key, int x, int y, int color, Object... args) {
		labels.add(new LabelRef(Component.translatable(key, args), x, y, color));
	}

	private void addLabel(Component component, int x, int y, int color) {
		labels.add(new LabelRef(component, x, y, color));
	}

	private void buildTabBar() {
		int left = left();
		int total = contentWidth();
		int tabGap = 4;
		int tabWidth = (total - tabGap * (Tab.values().length - 1)) / Tab.values().length;
		int y = 24;
		Tab[] tabs = Tab.values();
		for (int i = 0; i < tabs.length; i++) {
			Tab target = tabs[i];
			Component message = tabMessage(target);
			Button button = addRenderableWidget(Button.builder(message, pressed -> switchTab(target))
				.bounds(left + i * (tabWidth + tabGap), y, tabWidth, 20).build());
			tabButtons.add(button);
		}
	}

	private Component tabMessage(Tab target) {
		Component label = Component.translatable(target.labelKey);
		return target == tab ? Component.literal("> ").append(label) : label;
	}

	private void refreshTabButtonMessages() {
		Tab[] tabs = Tab.values();
		for (int i = 0; i < tabs.length && i < tabButtons.size(); i++) {
			tabButtons.get(i).setMessage(tabMessage(tabs[i]));
		}
	}

	private void buildFooter() {
		int left = left();
		int total = contentWidth();
		int footerGap = 4;
		int footerWidth = (total - footerGap * 3) / 4;
		int y = footerY();
		applyButton = addRenderableWidget(Button.builder(Component.translatable("autoi18n.button.apply"),
			button -> applyAndSave()).bounds(left, y, footerWidth, 20).build());
		reloadButton = addRenderableWidget(Button.builder(Component.translatable("autoi18n.button.reload_pack"),
			button -> reloadPack()).bounds(left + footerWidth + footerGap, y, footerWidth, 20).build());
		stopButton = addRenderableWidget(Button.builder(Component.translatable("autoi18n.button.stop"),
			button -> ClientRuntime.cancelCurrent()).bounds(left + (footerWidth + footerGap) * 2, y, footerWidth, 20).build());
		doneButton = addRenderableWidget(Button.builder(Component.translatable("autoi18n.button.done"),
			button -> closeScreen()).bounds(left + (footerWidth + footerGap) * 3, y, footerWidth, 20).build());
	}

	private void switchTab(Tab target) {
		if (target == tab) {
			return;
		}
		if (!applyCurrentTab(true)) {
			return;
		}
		tab = target;
		localError = Component.empty();
		rebuildWidgets();
	}

	private void applyAndSave() {
		if (!applyCurrentTab(true)) {
			return;
		}
		if (configDirty()) {
			boolean packRelevant = packRelevantChanged(savedConfig, draft);
			ClientRuntime.applyConfig(draft.copy(), packRelevant);
			savedConfig = draft.copy();
			draft = ClientRuntime.configCopy();
		} else {
			localError = Component.empty();
		}
		setNotice(Component.translatable("autoi18n.notice.config_saved"));
		rebuildWidgets();
	}

	private void reloadPack() {
		if (!applyCurrentTab(true)) {
			return;
		}
		if (configDirty()) {
			ClientRuntime.applyConfig(draft.copy(), false);
			savedConfig = draft.copy();
			draft = ClientRuntime.configCopy();
		}
		localError = Component.empty();
		setNotice(Component.translatable("autoi18n.notice.reload_started"));
		ClientRuntime.startPackRebuild(true);
		rebuildWidgets();
	}

	private void setNotice(Component message) {
		notice = message;
		noticeTicks = 80;
	}

	private void closeScreen() {
		if (minecraft != null) {
			minecraft.gui.setScreen(parent);
		}
	}

	@Override
	public void onClose() {
		if (applyCurrentTab(false) && configDirty()) {
			boolean packRelevant = packRelevantChanged(savedConfig, draft);
			ClientRuntime.applyConfig(draft.copy(), packRelevant);
			savedConfig = draft.copy();
			draft = ClientRuntime.configCopy();
		}
		closeScreen();
	}

	private boolean configDirty() {
		AutoI18nConfig a = savedConfig.copy();
		AutoI18nConfig b = draft.copy();
		a.normalize();
		b.normalize();
		return !JsonSupport.COMPACT_GSON.toJson(a).equals(JsonSupport.COMPACT_GSON.toJson(b));
	}

	private static boolean packRelevantChanged(AutoI18nConfig before, AutoI18nConfig after) {
		AutoI18nConfig a = before.copy();
		AutoI18nConfig b = after.copy();
		a.batchSize = b.batchSize;
		a.timeoutSeconds = b.timeoutSeconds;
		a.maxRetries = b.maxRetries;
		a.retryBackoffMs = b.retryBackoffMs;
		a.requestDelayMs = b.requestDelayMs;
		a.autoTranslateOnStartup = b.autoTranslateOnStartup;
		a.autoTranslateAfterReload = b.autoTranslateAfterReload;
		a.exportDirectory = b.exportDirectory;
		a.exportMissingOnly = b.exportMissingOnly;
		a.useOverridesOnExport = b.useOverridesOnExport;
		a.lowCoverageThreshold = b.lowCoverageThreshold;
		a.normalize();
		b.normalize();
		return !JsonSupport.COMPACT_GSON.toJson(a).equals(JsonSupport.COMPACT_GSON.toJson(b));
	}

	private boolean applyCurrentTab(boolean reportErrors) {
		if (reportErrors) {
			localError = Component.empty();
		}
		boolean ok;
		if (tab == Tab.GENERAL) {
			ok = applyGeneral(reportErrors);
		} else if (tab == Tab.PROVIDERS) {
			applyProviderEditor();
			ok = validateProviderProfiles(reportErrors);
		} else {
			ok = true;
		}
		return ok;
	}

	private void failValidation(boolean reportErrors, Component message) {
		if (reportErrors) {
			localError = message;
		}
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
		failValidation(reportErrors, Component.translatable("autoi18n.error.invalid_number",
			Component.translatable(field.labelKey), min, max));
		return false;
	}

	private boolean applyGeneral(boolean reportErrors) {
		if (fixedLocaleBox != null && draft.targetLocaleMode == AutoI18nConfig.TargetLocaleMode.FIXED) {
			String locale = LocaleUtil.normalize(fixedLocaleBox.getValue());
			if (!LocaleUtil.isValidLocale(locale)) {
				failValidation(reportErrors, Component.translatable("autoi18n.error.invalid_locale"));
				return false;
			}
			draft.fixedTargetLocale = locale;
		}
		if (batchSizeBox != null) {
			if (!checkRange(reportErrors, GeneralField.BATCH, batchSizeBox.getValue(), 1, 100)
				|| !checkRange(reportErrors, GeneralField.TIMEOUT, timeoutBox.getValue(), 5, 300)
				|| !checkRange(reportErrors, GeneralField.RETRIES, retriesBox.getValue(), 0, 10)
				|| !checkRange(reportErrors, GeneralField.DELAY, delayBox.getValue(), 0, 60_000)
				|| !checkRange(reportErrors, GeneralField.BACKOFF, backoffBox.getValue(), 0, 60_000)
				|| !checkRange(reportErrors, GeneralField.LOW_COVERAGE, lowCoverageBox.getValue(), 0, 100)) {
				return false;
			}
			draft.batchSize = Integer.parseInt(batchSizeBox.getValue().trim());
			draft.timeoutSeconds = Integer.parseInt(timeoutBox.getValue().trim());
			draft.maxRetries = Integer.parseInt(retriesBox.getValue().trim());
			draft.requestDelayMs = Long.parseLong(delayBox.getValue().trim());
			draft.retryBackoffMs = Long.parseLong(backoffBox.getValue().trim());
			draft.lowCoverageThreshold = Integer.parseInt(lowCoverageBox.getValue().trim()) / 100.0;
			String exportDirectory = exportDirectoryBox.getValue().trim();
			if (exportDirectory.isEmpty()) {
				failValidation(reportErrors, Component.translatable("autoi18n.error.export_directory_empty"));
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
				failValidation(reportErrors, Component.translatable("autoi18n.error.provider_name_empty"));
				return false;
			}
			if (!names.add(name)) {
				failValidation(reportErrors, Component.translatable("autoi18n.error.duplicate_provider", name));
				return false;
			}
		}
		if (!draft.providers.isEmpty() && draft.findProfile(draft.activeProvider) == null) {
			draft.activeProvider = draft.providers.getFirst().name;
		}
		return true;
	}

	// ---------------------------------------------------------------------
	// General tab

	private void buildGeneral() {
		int left = left();
		int total = contentWidth();
		int columnGap = gap();
		int columnWidth = (total - columnGap) / 2;
		int rightX = left + columnWidth + columnGap;
		int labelWidth = Math.max(78, Math.min(150, columnWidth / 3));
		int valueWidth = columnWidth - labelWidth;
		int y = contentTop() + 2;
		int step = 22;

		targetModeButton = addRenderableWidget(Button.builder(Component.empty(), button -> {
			draft.targetLocaleMode = draft.targetLocaleMode == AutoI18nConfig.TargetLocaleMode.FIXED
				? AutoI18nConfig.TargetLocaleMode.FOLLOW_GAME
				: AutoI18nConfig.TargetLocaleMode.FIXED;
			if (fixedLocaleBox != null) {
				fixedLocaleBox.setEditable(draft.targetLocaleMode == AutoI18nConfig.TargetLocaleMode.FIXED);
			}
			updateGeneralLabels();
		}).bounds(left, y, columnWidth, 20).build());
		addLabel("autoi18n.field.fixed_locale", rightX, y + 6, UiText.COLOR_GRAY);
		fixedLocaleBox = addEditBox(rightX + labelWidth, y, valueWidth, 64, "zh_cn / ja_jp / en_us");
		fixedLocaleBox.setValue(draft.fixedTargetLocale);
		fixedLocaleBox.setEditable(draft.targetLocaleMode == AutoI18nConfig.TargetLocaleMode.FIXED);

		y += step;
		addGeneralToggle(left, y, columnWidth, "autoi18n.option.auto_startup",
			() -> draft.autoTranslateOnStartup, value -> draft.autoTranslateOnStartup = value);
		addGeneralToggle(rightX, y, columnWidth, "autoi18n.option.auto_reload",
			() -> draft.autoTranslateAfterReload, value -> draft.autoTranslateAfterReload = value);

		y += step;
		overwriteButton = addGeneralToggle(left, y, columnWidth, "autoi18n.option.overwrite_existing",
			() -> draft.overwriteExistingMachineTranslations, value -> draft.overwriteExistingMachineTranslations = value);
		exportMissingButton = addGeneralToggle(rightX, y, columnWidth, "autoi18n.option.export_missing_only",
			() -> draft.exportMissingOnly, value -> draft.exportMissingOnly = value);

		y += step;
		addLabel("autoi18n.field.batch_size", left, y + 6, UiText.COLOR_GRAY);
		batchSizeBox = addNumericBox(left + labelWidth, y, valueWidth, draft.batchSize);
		addLabel("autoi18n.field.timeout_seconds", rightX, y + 6, UiText.COLOR_GRAY);
		timeoutBox = addNumericBox(rightX + labelWidth, y, valueWidth, draft.timeoutSeconds);

		y += step;
		addLabel("autoi18n.field.max_retries", left, y + 6, UiText.COLOR_GRAY);
		retriesBox = addNumericBox(left + labelWidth, y, valueWidth, draft.maxRetries);
		addLabel("autoi18n.field.request_delay_ms", rightX, y + 6, UiText.COLOR_GRAY);
		delayBox = addNumericBox(rightX + labelWidth, y, valueWidth, draft.requestDelayMs);

		y += step;
		addLabel("autoi18n.field.retry_backoff_ms", left, y + 6, UiText.COLOR_GRAY);
		backoffBox = addNumericBox(left + labelWidth, y, valueWidth, draft.retryBackoffMs);
		addLabel("autoi18n.field.low_coverage_percent", rightX, y + 6, UiText.COLOR_GRAY);
		lowCoverageBox = addNumericBox(rightX + labelWidth, y, valueWidth,
			Math.round(draft.lowCoverageThreshold * 100.0));

		y += step;
		addLabel("autoi18n.field.export_directory", left, y + 6, UiText.COLOR_GRAY);
		exportDirectoryBox = addEditBox(left + labelWidth, y, valueWidth, 512, "config/autoi18n/exports");
		exportDirectoryBox.setValue(draft.exportDirectory);
		overridesExportButton = addGeneralToggle(rightX, y, columnWidth, "autoi18n.option.overrides_export",
			() -> draft.useOverridesOnExport, value -> draft.useOverridesOnExport = value);

		y += step + 4;
		addLabel("autoi18n.section.protection", left, y, UiText.COLOR_GOLD);
		y += 13;
		addGeneralToggle(left, y, columnWidth, "autoi18n.protection.printf",
			() -> draft.protection.checkPrintf, value -> draft.protection.checkPrintf = value);
		addGeneralToggle(rightX, y, columnWidth, "autoi18n.protection.newlines",
			() -> draft.protection.checkNewlines, value -> draft.protection.checkNewlines = value);
		y += step;
		addGeneralToggle(left, y, columnWidth, "autoi18n.protection.formatting_codes",
			() -> draft.protection.checkFormattingCodes, value -> draft.protection.checkFormattingCodes = value);
		addGeneralToggle(rightX, y, columnWidth, "autoi18n.protection.brace_placeholders",
			() -> draft.protection.checkBracePlaceholders, value -> draft.protection.checkBracePlaceholders = value);
		y += step;
		addGeneralToggle(left, y, columnWidth, "autoi18n.protection.dollar_placeholders",
			() -> draft.protection.checkDollarPlaceholders, value -> draft.protection.checkDollarPlaceholders = value);
		addGeneralToggle(rightX, y, columnWidth, "autoi18n.protection.percent_placeholders",
			() -> draft.protection.checkPercentPlaceholders, value -> draft.protection.checkPercentPlaceholders = value);

		updateGeneralLabels();
	}

	private Button addGeneralToggle(int x, int y, int width, String labelKey, Supplier<Boolean> getter,
			Consumer<Boolean> setter) {
		Button button = addRenderableWidget(Button.builder(Component.empty(), pressed -> {
			setter.accept(!getter.get());
			updateGeneralLabels();
		}).bounds(x, y, width, 20).build());
		generalToggles.add(new ToggleBinding(labelKey, button, getter));
		return button;
	}

	private EditBox addNumericBox(int x, int y, int width, long value) {
		EditBox box = addEditBox(x, y, width, 12, "0");
		box.setValue(Long.toString(value));
		return box;
	}

	private EditBox addEditBox(int x, int y, int width, int maxLength, String hint) {
		EditBox box = new EditBox(font, x, y, width, 20, Component.empty());
		box.setMaxLength(maxLength);
		box.setHint(Component.literal(hint));
		return addRenderableWidget(box);
	}

	private void updateGeneralLabels() {
		if (targetModeButton != null) {
			targetModeButton.setMessage(UiText.optionLabel("autoi18n.option.target_mode",
				UiText.targetMode(draft.targetLocaleMode == AutoI18nConfig.TargetLocaleMode.FIXED)));
		}
		for (ToggleBinding binding : generalToggles) {
			binding.button.setMessage(UiText.optionLabel(binding.labelKey, UiText.onOff(binding.getter.get())));
		}
	}

	// ---------------------------------------------------------------------
	// Providers tab

	private int providerLeftWidth() {
		return Math.min(190, Math.max(142, contentWidth() / 4));
	}

	private int providerRowsPerPage() {
		int reserved = 52 + 18;
		int available = contentBottom() - reserved - (contentTop() + 12);
		return Math.max(1, available / 22);
	}

	private void selectProvider(int index) {
		if (index >= 0 && index < draft.providers.size()) {
			providerIndex = index;
		}
		rebuildWidgets();
	}

	private void buildProviders() {
		int left = left();
		int total = contentWidth();
		int listWidth = providerLeftWidth();
		int rightX = left + listWidth + 10;
		int rightWidth = total - listWidth - 10;
		int top = contentTop();
		int bottom = contentBottom();

		addLabel("autoi18n.providers.profiles", left, top + 1, UiText.COLOR_GOLD);
		int listTop = top + 13;
		int maxRows = providerRowsPerPage();
		providerRowsPerPage = maxRows;
		int pageCount = Math.max(1, (draft.providers.size() + maxRows - 1) / maxRows);
		providerPageCount = pageCount;
		if (draft.providers.isEmpty()) {
			providerIndex = -1;
		} else {
			providerIndex = Math.max(0, Math.min(providerIndex, draft.providers.size() - 1));
		}
		int maxPage = Math.max(0, pageCount - 1);
		providerPage = Math.max(0, Math.min(providerPage, maxPage));
		if (providerIndex >= 0) {
			providerPage = Math.max(providerPage, 0);
			int start = providerPage * maxRows;
			if (providerIndex < start || providerIndex >= start + maxRows) {
				providerPage = providerIndex / maxRows;
			}
		}

		int listBottom = bottom - 52;
		if (pageCount > 1) {
			int pageY = listBottom - 18;
			int half = (listWidth - 4) / 2;
			providerPrevButton = addRenderableWidget(Button.builder(Component.translatable("autoi18n.button.prev"),
				button -> {
					if (applyCurrentTab(true) && providerPage > 0) {
						providerPage--;
						rebuildWidgets();
					}
				}).bounds(left, pageY, half, 18).build());
			providerNextButton = addRenderableWidget(Button.builder(Component.translatable("autoi18n.button.next"),
				button -> {
					if (applyCurrentTab(true) && providerPage + 1 < providerPageCount) {
						providerPage++;
						rebuildWidgets();
					}
				}).bounds(left + half + 4, pageY, half, 18).build());
		}

		int start = Math.max(0, providerPage) * maxRows;
		int end = Math.min(draft.providers.size(), start + maxRows);
		for (int index = start; index < end; index++) {
			ProviderProfile profile = draft.providers.get(index);
			final int targetIndex = index;
			boolean active = profile.name.equals(draft.activeProvider);
			Component message = Component.literal(profile.name).append(active ? " ★" : "");
			Button button = addRenderableWidget(Button.builder(message, pressed -> {
				if (providerIndex != targetIndex) {
					applyProviderEditor();
					providerTestResult = null;
					localError = Component.empty();
					providerIndex = targetIndex;
					rebuildWidgets();
				}
			}).bounds(left, listTop + (index - start) * 22, listWidth, 20).build());
			profileButtons.add(new ProfileButton(index, button));
		}

		int half = (listWidth - 4) / 2;
		providerNewButton = addRenderableWidget(Button.builder(Component.translatable("autoi18n.button.new_profile"),
			button -> createProviderProfile()).bounds(left, bottom - 44, half, 20).build());
		providerDeleteButton = addRenderableWidget(Button.builder(Component.translatable("autoi18n.button.delete_profile"),
			button -> deleteProviderProfile()).bounds(left + half + 4, bottom - 44, half, 20).build());
		providerActivateButton = addRenderableWidget(Button.builder(Component.translatable("autoi18n.button.set_active"),
			button -> activateProviderProfile()).bounds(left, bottom - 20, listWidth, 20).build());
		providerActivateButton.active = providerIndex >= 0 && providerIndex < draft.providers.size();

		if (providerIndex < 0 || providerIndex >= draft.providers.size()) {
			addLabel("autoi18n.providers.none_selected", rightX, top + 30, UiText.COLOR_GRAY);
			return;
		}

		ProviderProfile profile = draft.providers.get(providerIndex);
		ProviderDescriptor descriptor = ProviderRegistry.builtin().descriptor(profile.type);
		int labelWidth = Math.max(92, Math.min(170, rightWidth / 3));
		int fieldX = rightX + labelWidth;
		int fieldWidth = rightWidth - labelWidth;
		int y = top;

		addLabel("autoi18n.field.profile_name", rightX, y + 6, UiText.COLOR_GRAY);
		providerNameBox = addEditBox(fieldX, y, fieldWidth, 48, "openai");
		providerNameBox.setValue(profile.name);
		y += 22;

		addLabel("autoi18n.field.provider_type", rightX, y + 6, UiText.COLOR_GRAY);
		providerTypeButton = addRenderableWidget(Button.builder(typeButtonMessage(descriptor, profile.type),
			button -> cycleProviderType()).bounds(fieldX, y, fieldWidth, 20).build());
		if (descriptor != null) {
			providerTypeButton.setTooltip(Tooltip.create(Component.translatable(descriptor.descriptionKey())));
		}
		y += 24;

		if (descriptor == null) {
			addLabel("autoi18n.providers.unknown_type", rightX, y + 6, UiText.COLOR_RED);
			return;
		}

		for (ProviderDescriptor.FieldSpec field : descriptor.fields()) {
			addLabel(Component.translatable(field.labelKey()).append(field.required() ? " *" : ""),
				rightX, y + 6, field.required() ? UiText.COLOR_WHITE : UiText.COLOR_GRAY);
			int maxLength = switch (field.key()) {
				case "baseUrl" -> 512;
				case "headersJson", "bodyTemplate", "extraBodyJson" -> 2048;
				default -> 512;
			};
			EditBox box = new EditBox(font, fieldX, y, fieldWidth, 20, Component.empty());
			box.setMaxLength(maxLength);
			box.setHint(Component.translatable(field.hintKey()));
			box.setTooltip(Tooltip.create(Component.translatable(field.hintKey())));
			if (field.secret()) {
				box.addFormatter((value, cursor) -> FormattedCharSequence.forward("*".repeat(value.length()), Style.EMPTY));
			}
			box.setValue(profile.setting(field.key()));
			addRenderableWidget(box);
			providerFields.add(new FieldBinding(field, box));
			y += 22;
		}

		final int testY = Math.min(y + 8, bottom - 62);
		providerTestButton = addRenderableWidget(Button.builder(Component.translatable("autoi18n.button.test_connection"),
			button -> testProviderConnection()).bounds(rightX, testY, Math.min(170, rightWidth), 20).build());
		providerFieldsEnd = testY;
		providerHintX = rightX;
		providerHintY = testY + 24;
		providerHintWidth = rightWidth;
	}

	private int providerFieldsEnd;
	private int providerHintX;
	private int providerHintY;
	private int providerHintWidth;

	private Component typeButtonMessage(ProviderDescriptor descriptor, String fallbackType) {
		Component label = descriptor == null ? Component.literal(fallbackType) : Component.translatable(descriptor.labelKey());
		return Component.empty().append(label).append(" ▾");
	}

	private void applyProviderEditor() {
		if (providerIndex < 0 || providerIndex >= draft.providers.size() || providerNameBox == null) {
			return;
		}
		ProviderProfile profile = draft.providers.get(providerIndex);
		String oldName = profile.name;
		String newName = providerNameBox.getValue().trim();
		if (newName.isEmpty()) {
			newName = "provider";
		}
		profile.name = newName;
		if (oldName != null && oldName.equals(draft.activeProvider)) {
			draft.activeProvider = newName;
		}
		for (FieldBinding binding : providerFields) {
			profile.settings.put(binding.field.key(), binding.box.getValue().trim());
		}
	}

	private void createProviderProfile() {
		applyProviderEditor();
		String type = "openai_compatible";
		if (providerIndex >= 0 && providerIndex < draft.providers.size()) {
			type = draft.providers.get(providerIndex).type;
		}
		if (ProviderRegistry.builtin().descriptor(type) == null) {
			type = ProviderRegistry.builtin().descriptors().getFirst().typeId();
		}
		String baseName = type;
		String name = baseName;
		int suffix = 2;
		while (draft.findProfile(name) != null) {
			name = baseName + "_" + suffix++;
		}
		ProviderProfile profile = new ProviderProfile(name, type);
		draft.providers.add(profile);
		providerIndex = draft.providers.size() - 1;
		providerTestResult = null;
		localError = Component.empty();
		ProviderDescriptor descriptor = ProviderRegistry.builtin().descriptor(type);
		if (descriptor != null) {
			for (ProviderDescriptor.FieldSpec field : descriptor.fields()) {
				profile.settings.put(field.key(), "");
			}
		}
		rebuildWidgets();
	}

	private void deleteProviderProfile() {
		applyProviderEditor();
		if (providerIndex < 0 || providerIndex >= draft.providers.size()) {
			return;
		}
		String removedName = draft.providers.get(providerIndex).name;
		draft.providers.remove(providerIndex);
		if (removedName.equals(draft.activeProvider)) {
			draft.activeProvider = draft.providers.isEmpty() ? "" : draft.providers.getFirst().name;
		}
		providerIndex = Math.min(providerIndex, draft.providers.size() - 1);
		providerTestResult = null;
		localError = Component.empty();
		rebuildWidgets();
	}

	private void activateProviderProfile() {
		applyProviderEditor();
		if (providerIndex < 0 || providerIndex >= draft.providers.size()) {
			return;
		}
		if (!validateProviderProfiles(true)) {
			rebuildWidgets();
			return;
		}
		draft.activeProvider = draft.providers.get(providerIndex).name;
		setNotice(Component.translatable("autoi18n.notice.active_provider", draft.activeProvider));
		rebuildWidgets();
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
		providerTestResult = null;
		localError = Component.empty();
		rebuildWidgets();
	}

	private void testProviderConnection() {
		applyProviderEditor();
		if (providerIndex < 0 || providerIndex >= draft.providers.size()) {
			return;
		}
		if (!validateProviderProfiles(true)) {
			return;
		}
		ProviderProfile testProfile = draft.providers.get(providerIndex).copy();
		if (draft.findProfile(draft.activeProvider) == null) {
			// The editor may be for a newly added profile; test the selected one directly.
			testProfile = draft.providers.get(providerIndex).copy();
		}
		providerTestResult = null;
		providerTestProfileName = testProfile.name;
		final String testedName = testProfile.name;
		Boolean started = ClientRuntime.startProviderTest(testProfile, result -> {
			providerTestResult = result;
			providerTestProfileName = testedName;
		});
		if (!started && providerTestResult == null) {
			providerTestResult = new ProviderTestResult(false, "Another AutoI18n operation is already running");
		}
	}

	// ---------------------------------------------------------------------
	// Namespaces tab

	private boolean namespaceWarningLineNeeded() {
		return !ClientRuntime.inventory().modsWithoutEnUsLang().isEmpty();
	}

	private int namespaceRowsTop() {
		return contentTop() + (namespaceWarningLineNeeded() ? 27 : 15);
	}

	private void buildNamespaces() {
		shownInventory = ClientRuntime.inventory();
		int left = left();
		int total = contentWidth();
		int bottom = contentBottom();
		int rowsTop = namespaceRowsTop();
		int listBottom = bottom - 24;
		int maxRows = Math.max(1, (listBottom - rowsTop) / 22);
		List<NamespaceInventory> namespaces = new ArrayList<>(shownInventory.namespaces().values());
		namespacePageCount = Math.max(1, (namespaces.size() + maxRows - 1) / maxRows);
		namespacePage = Math.max(0, Math.min(namespacePage, namespacePageCount - 1));
		if (selectedNamespace == null || shownInventory.namespace(selectedNamespace) == null) {
			selectedNamespace = namespaces.isEmpty() ? null : namespaces.getFirst().namespace();
		}

		int start = namespacePage * maxRows;
		int end = Math.min(namespaces.size(), start + maxRows);
		int selectWidth = Math.min(150, Math.max(96, total / 4));
		int translateWidth = 78;
		int actionGap = 4;
		for (int index = start; index < end; index++) {
			NamespaceInventory namespace = namespaces.get(index);
			int rowY = rowsTop + (index - start) * 22;
			final String namespaceName = namespace.namespace();
			Button select = addRenderableWidget(Button.builder(Component.literal(namespaceName), pressed -> {
				selectedNamespace = namespaceName;
			}).bounds(left, rowY, selectWidth, 20).build());
			Button translate = addRenderableWidget(Button.builder(Component.translatable("autoi18n.button.translate"),
				pressed -> ClientRuntime.startTranslate(namespaceName))
				.bounds(left + total - translateWidth, rowY, translateWidth, 20).build());
			translate.active = !ClientRuntime.isBusy() && namespace.hasEnUs();
			namespaceRows.add(new NamespaceRow(namespace, select, translate, rowY, selectWidth, translateWidth));
		}

		int buttonGap = 4;
		int weights = 135 + 100 + 100 + 75 + 75;
		int usable = total - buttonGap * 4;
		int translateAllWidth = usable * 135 / weights;
		int exportWidth = usable * 100 / weights;
		int rescanWidth = usable * 100 / weights;
		int pagerWidth = usable * 75 / weights;
		int x = left;
		int buttonY = bottom - 20;
		namespaceTranslateAllButton = addRenderableWidget(Button.builder(Component.translatable("autoi18n.button.translate_all"),
			button -> ClientRuntime.startTranslate("all")).bounds(x, buttonY, translateAllWidth, 20).build());
		x += translateAllWidth + buttonGap;
		namespaceExportButton = addRenderableWidget(Button.builder(Component.translatable("autoi18n.button.export"),
			button -> ClientRuntime.startExport()).bounds(x, buttonY, exportWidth, 20).build());
		x += exportWidth + buttonGap;
		namespaceRescanButton = addRenderableWidget(Button.builder(Component.translatable("autoi18n.button.rescan"),
			button -> ClientRuntime.startScan(false, "manual")).bounds(x, buttonY, rescanWidth, 20).build());
		x += rescanWidth + buttonGap;
		namespacePrevButton = addRenderableWidget(Button.builder(Component.translatable("autoi18n.button.prev"),
			button -> {
				if (namespacePage > 0) {
					namespacePage--;
					rebuildWidgets();
				}
			}).bounds(x, buttonY, pagerWidth, 20).build());
		x += pagerWidth + buttonGap;
		namespaceNextButton = addRenderableWidget(Button.builder(Component.translatable("autoi18n.button.next"),
			button -> {
				if (namespacePage + 1 < namespacePageCount) {
					namespacePage++;
					rebuildWidgets();
				}
			}).bounds(x, buttonY, usable - translateAllWidth - exportWidth - rescanWidth - pagerWidth, 20).build());
	}

	// ---------------------------------------------------------------------
	// Report tab

	private void buildReport() {
		int left = left();
		int total = contentWidth();
		int bottom = contentBottom();
		int gap = 4;
		int usable = total - gap * 3;
		int exportWidth = usable * 110 / 385;
		int refreshWidth = usable * 100 / 385;
		int pagerWidth = usable * 85 / 385;
		int x = left;
		int y = bottom - 20;
		reportExportButton = addRenderableWidget(Button.builder(Component.translatable("autoi18n.button.export_all"),
			button -> ClientRuntime.startExport()).bounds(x, y, exportWidth, 20).build());
		x += exportWidth + gap;
		reportRefreshButton = addRenderableWidget(Button.builder(Component.translatable("autoi18n.button.refresh_report"),
			button -> {
				ClientRuntime.reloadLastReportFromDisk();
				rebuildReportLines();
			}).bounds(x, y, refreshWidth, 20).build());
		x += refreshWidth + gap;
		reportPrevButton = addRenderableWidget(Button.builder(Component.translatable("autoi18n.button.prev"),
			button -> {
				if (reportPage > 0) {
					reportPage--;
					rebuildWidgets();
				}
			}).bounds(x, y, pagerWidth, 20).build());
		x += pagerWidth + gap;
		reportNextButton = addRenderableWidget(Button.builder(Component.translatable("autoi18n.button.next"),
			button -> {
				if (reportPage + 1 < reportPageCount) {
					reportPage++;
					rebuildWidgets();
				}
			}).bounds(x, y, usable - exportWidth - refreshWidth - pagerWidth, 20).build());
		rebuildReportLines();
	}

	private void addReportLine(Component component, int color) {
		int maxWidth = Math.max(40, contentWidth());
		List<FormattedCharSequence> split = font.split(component, maxWidth);
		if (split.isEmpty()) {
			split = List.of(FormattedCharSequence.forward("", Style.EMPTY));
		}
		for (FormattedCharSequence sequence : split) {
			reportLines.add(new VisualLine(sequence, color));
		}
	}

	private void rebuildReportLines() {
		reportLines.clear();
		reportRevision = ClientRuntime.revision();
		LanguageInventory inventory = ClientRuntime.inventory();
		AutoI18nConfig currentConfig = ClientRuntime.configCopy();
		String target = ClientRuntime.effectiveTargetLocale();
		RuntimeStatus status = ClientRuntime.status();

		addReportLine(Component.translatable("autoi18n.report.section_runtime"), UiText.COLOR_GOLD);
		addReportLine(status.message, status.lastError.isBlank() ? UiText.COLOR_CYAN : UiText.COLOR_RED);
		if (!status.lastError.isBlank()) {
			addReportLine(Component.translatable("autoi18n.report.last_error", status.lastError), UiText.COLOR_RED);
		}
		if (!ClientRuntime.configWarning().isBlank()) {
			addReportLine(Component.translatable("autoi18n.report.config_warning", ClientRuntime.configWarning()), UiText.COLOR_YELLOW);
		}
		addReportLine(Component.translatable("autoi18n.report.hardcoded_note"), UiText.COLOR_YELLOW);
		addReportLine(Component.empty(), UiText.COLOR_GRAY);

		addReportLine(Component.translatable("autoi18n.report.section_export"), UiText.COLOR_GOLD);
		ExportReport report = ClientRuntime.lastReport();
		if (report == null) {
			addReportLine(Component.translatable("autoi18n.report.no_export"), UiText.COLOR_GRAY);
		} else {
			addReportLine(Component.translatable("autoi18n.report.export_meta", report.generatedAt, report.targetLocale,
				report.provider), UiText.COLOR_GRAY);
			addReportLine(Component.translatable("autoi18n.report.export_totals", report.totalNamespaces,
				report.totalEnUsKeys, report.totalOriginalTranslated, report.totalAddedTranslations,
				report.totalFailedKeys, report.totalOverridesApplied), UiText.COLOR_WHITE);
			addReportLine(Component.translatable("autoi18n.report.export_coverage",
				UiText.percent(report.overallCoverageBefore), UiText.percent(report.overallCoverageAfter)),
				UiText.COLOR_CYAN);
			addReportLine(Component.translatable("autoi18n.report.export_directory", report.exportDirectory), UiText.COLOR_DIM);
			int shownFailures = 0;
			for (ExportReport.FailureReport failure : report.failures) {
				if (shownFailures >= 80) {
					addReportLine(Component.translatable("autoi18n.report.more_failures", report.failures.size() - shownFailures),
						UiText.COLOR_DIM);
					break;
				}
				addReportLine(Component.translatable("autoi18n.report.failure_entry", failure.namespace, failure.key,
					failure.ownerMod, failure.reason), UiText.COLOR_RED);
				shownFailures++;
			}
		}
		addReportLine(Component.empty(), UiText.COLOR_GRAY);

		addReportLine(Component.translatable("autoi18n.report.section_low_coverage", UiText.percent(currentConfig.lowCoverageThreshold)),
			UiText.COLOR_GOLD);
		List<NamespaceInventory> lowCoverage = inventory.lowCoverageNamespaces(target, currentConfig.lowCoverageThreshold);
		if (lowCoverage.isEmpty()) {
			addReportLine(Component.translatable("autoi18n.report.none"), UiText.COLOR_GRAY);
		} else {
			for (NamespaceInventory namespace : lowCoverage) {
				CoverageStats stats = namespace.stats(target);
				addReportLine(Component.translatable("autoi18n.report.low_coverage_entry", namespace.namespace(),
					UiText.modNames(namespace.modNames()), UiText.percent(stats.coverage()), stats.translatedKeys(),
					stats.enUsKeys()), UiText.COLOR_YELLOW);
			}
		}
		addReportLine(Component.empty(), UiText.COLOR_GRAY);

		addReportLine(Component.translatable("autoi18n.report.section_no_lang"), UiText.COLOR_GOLD);
		List<ModSummary> noLang = inventory.modsWithoutEnUsLang();
		if (noLang.isEmpty()) {
			addReportLine(Component.translatable("autoi18n.report.none"), UiText.COLOR_GRAY);
		} else {
			for (ModSummary mod : noLang) {
				addReportLine(Component.translatable("autoi18n.report.no_lang_entry", mod.modName(), mod.modId()),
					UiText.COLOR_YELLOW);
			}
		}
		if (!inventory.warnings().isEmpty()) {
			addReportLine(Component.empty(), UiText.COLOR_GRAY);
			addReportLine(Component.translatable("autoi18n.report.section_scan_warnings"), UiText.COLOR_GOLD);
			for (String warning : inventory.warnings()) {
				addReportLine(Component.literal(warning), UiText.COLOR_DIM);
			}
		}

		int linesPerPage = Math.max(1, (contentBottom() - 12 - contentTop()) / Math.max(1, font.lineHeight));
		reportPageCount = Math.max(1, (reportLines.size() + linesPerPage - 1) / linesPerPage);
		reportPage = Math.max(0, Math.min(reportPage, reportPageCount - 1));
	}

	// ---------------------------------------------------------------------
	// Tick + rendering

	@Override
	public void tick() {
		super.tick();
		if (noticeTicks > 0) {
			noticeTicks--;
		}
		if (tab == Tab.NAMESPACES && shownInventory != ClientRuntime.inventory()) {
			rebuildWidgets();
			return;
		}
		if (tab == Tab.REPORT && reportRevision != ClientRuntime.revision()) {
			rebuildReportLines();
		}
		updateButtonStates();
	}

	private void updateButtonStates() {
		boolean busy = ClientRuntime.isBusy();
		RuntimeStatus status = ClientRuntime.status();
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
			if (row.translateButton != null) {
				row.translateButton.active = !busy && row.namespace.hasEnUs();
			}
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
		if (namespacePrevButton != null) {
			namespacePrevButton.active = namespacePage > 0;
		}
		if (namespaceNextButton != null) {
			namespaceNextButton.active = namespacePage + 1 < namespacePageCount;
		}
		if (reportExportButton != null) {
			reportExportButton.active = !busy;
		}
		if (reportPrevButton != null) {
			reportPrevButton.active = reportPage > 0;
		}
		if (reportNextButton != null) {
			reportNextButton.active = reportPage + 1 < reportPageCount;
		}
		updateGeneralLabels();
	}

	@Override
	public void extractRenderState(GuiGraphicsExtractor graphics) {
		int left = left();
		int total = contentWidth();
		graphics.fill(left - 8, 18, left + total + 8, height - 18, UiText.COLOR_PANEL);
		graphics.centeredText(font, title, width / 2, 8, UiText.COLOR_WHITE);
		for (LabelRef label : labels) {
			graphics.text(font, label.text, label.x, label.y, label.color);
		}
		switch (tab) {
			case GENERAL -> renderGeneral(graphics);
			case PROVIDERS -> renderProviders(graphics);
			case NAMESPACES -> renderNamespaces(graphics);
			case REPORT -> renderReport(graphics);
		}
		renderFooterStatus(graphics);
		super.extractRenderState(graphics);
	}

	private void renderGeneral(GuiGraphicsExtractor graphics) {
		Component effective = Component.translatable("autoi18n.general.effective_target",
			draft.effectiveTargetLocale(ClientRuntime.gameLocaleForDisplay()), ClientRuntime.gameLocaleForDisplay());
		graphics.text(font, effective, left(), contentBottom() - 10,
			font.width(effective) <= contentWidth() ? UiText.COLOR_GRAY : UiText.COLOR_RED);
	}

	private void renderProviders(GuiGraphicsExtractor graphics) {
		int left = left();
		int total = contentWidth();
		int listWidth = providerLeftWidth();
		int rightX = left + listWidth + 10;
		int rightWidth = total - listWidth - 10;
		int top = contentTop();
		if (providerPageCount > 1) {
			int pageY = contentBottom() - 52 - 18;
			Component page = Component.translatable("autoi18n.providers.page", providerPage + 1, providerPageCount);
			graphics.centeredText(font, page, left + listWidth / 2, pageY - 11, UiText.COLOR_GRAY);
		}
		if (providerIndex < 0 || providerIndex >= draft.providers.size()) {
			return;
		}
		ProviderProfile profile = draft.providers.get(providerIndex);
		ProviderDescriptor descriptor = ProviderRegistry.builtin().descriptor(profile.type);
		if (descriptor == null) {
			return;
		}
		int testY = providerFieldsEnd;
		int buttonWidth = Math.min(170, rightWidth);
		Component hint = Component.translatable("autoi18n.provider.editor_hint");
		if (rightWidth - buttonWidth - 8 >= 120) {
			graphics.textWithWordWrap(font, hint, rightX + buttonWidth + 8, testY + 1, rightWidth - buttonWidth - 8,
				UiText.COLOR_DIM);
		} else {
			graphics.textWithWordWrap(font, hint, rightX, testY + 24, rightWidth, UiText.COLOR_DIM);
		}
		if (providerTestResult != null) {
			Component result = Component.translatable(providerTestResult.success()
					? "autoi18n.provider.test_success" : "autoi18n.provider.test_failed",
				providerTestProfileName, providerTestResult.message());
			graphics.textWithWordWrap(font, result, rightX, testY + 24, rightWidth,
				providerTestResult.success() ? UiText.COLOR_GREEN : UiText.COLOR_RED);
		}
		if (descriptor.fields().isEmpty()) {
			graphics.text(font, Component.translatable("autoi18n.provider.no_fields"), rightX, top + 50, UiText.COLOR_DIM);
		}
	}

	private void renderNamespaces(GuiGraphicsExtractor graphics) {
		int left = left();
		int total = contentWidth();
		LanguageInventory inventory = shownInventory;
		String target = ClientRuntime.effectiveTargetLocale();
		CoverageStats overall = inventory.overallStats(target);
		Component summary = Component.translatable("autoi18n.namespaces.summary", inventory.namespaces().size(),
			target, overall.enUsKeys(), overall.translatedKeys(), UiText.percent(overall.coverage()),
			inventory.missingKeyCount(target), namespacePage + 1, namespacePageCount);
		graphics.text(font, summary, left, contentTop(), UiText.COLOR_CYAN);
		if (namespaceWarningLineNeeded()) {
			Component warning = Component.translatable("autoi18n.namespaces.warning_no_lang",
				inventory.modsWithoutEnUsLang().size());
			graphics.text(font, font.plainSubstrByWidth(warning.getString(), total), left, contentTop() + 11,
				UiText.COLOR_YELLOW);
		}
		if (namespaceRows.isEmpty()) {
			graphics.text(font, Component.translatable("autoi18n.namespaces.empty"), left, namespaceRowsTop() + 16,
				UiText.COLOR_GRAY);
			return;
		}
		AutoI18nConfig currentConfig = ClientRuntime.configCopy();
		for (NamespaceRow row : namespaceRows) {
			NamespaceInventory namespace = row.namespace;
			boolean selected = namespace.namespace().equals(selectedNamespace);
			if (selected) {
				graphics.fill(left - 3, row.y - 1, left + total + 3, row.y + 21, UiText.COLOR_SELECTED);
			}
			CoverageStats stats = namespace.stats(target);
			String modNames = UiText.modNames(namespace.modNames());
			Component info = namespace.hasEnUs()
				? Component.translatable("autoi18n.namespace.row_info", modNames, stats.enUsKeys(), stats.translatedKeys(),
					UiText.percent(stats.coverage()), stats.missingKeys())
				: Component.translatable("autoi18n.namespace.no_en_us", modNames);
			String infoText = info.getString();
			if (namespace.hasEnUs() && stats.enUsKeys() > 0 && stats.coverage() < currentConfig.lowCoverageThreshold) {
				infoText += " ⚠";
			}
			int infoX = left + row.selectWidth + 8;
			int infoWidth = Math.max(20, total - row.selectWidth - row.translateWidth - 20);
			graphics.text(font, font.plainSubstrByWidth(infoText, infoWidth), infoX, row.y + 6,
				namespace.hasEnUs() ? (selected ? UiText.COLOR_WHITE : UiText.COLOR_GRAY) : UiText.COLOR_YELLOW);
		}
	}

	private void renderReport(GuiGraphicsExtractor graphics) {
		int left = left();
		int linesPerPage = Math.max(1, (contentBottom() - 12 - contentTop()) / Math.max(1, font.lineHeight));
		int start = reportPage * linesPerPage;
		int end = Math.min(reportLines.size(), start + linesPerPage);
		int y = contentTop();
		for (int i = start; i < end; i++) {
			VisualLine line = reportLines.get(i);
			graphics.text(font, line.text, left, y, line.color);
			y += font.lineHeight;
		}
		Component page = Component.translatable("autoi18n.report.page", reportPage + 1, reportPageCount);
		graphics.text(font, page, left, contentBottom() - 31, UiText.COLOR_DIM);
	}

	private void renderFooterStatus(GuiGraphicsExtractor graphics) {
		int left = left();
		int total = contentWidth();
		int y = footerY() - 12;
		Component line;
		int color;
		if (!localError.getString().isEmpty()) {
			line = localError;
			color = UiText.COLOR_RED;
		} else if (noticeTicks > 0) {
			line = notice;
			color = UiText.COLOR_GREEN;
		} else {
			RuntimeStatus status = ClientRuntime.status();
			line = status.lastError.isBlank() ? status.message
				: Component.empty().append(status.message).append(" · ").append(status.lastError);
			color = status.lastError.isBlank() ? UiText.COLOR_CYAN : UiText.COLOR_RED;
		}
		graphics.text(font, font.plainSubstrByWidth(line.getString(), total), left, y, color);
	}

	private record LabelRef(Component text, int x, int y, int color) {
	}

	private record ToggleBinding(String labelKey, Button button, Supplier<Boolean> getter) {
	}

	private record FieldBinding(ProviderDescriptor.FieldSpec field, EditBox box) {
	}

	private record ProfileButton(int index, Button button) {
	}

	private record NamespaceRow(NamespaceInventory namespace, Button selectButton, Button translateButton, int y,
			int selectWidth, int translateWidth) {
	}

	private record VisualLine(FormattedCharSequence text, int color) {
	}
}
