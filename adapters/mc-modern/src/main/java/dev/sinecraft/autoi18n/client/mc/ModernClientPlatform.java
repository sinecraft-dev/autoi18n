package dev.sinecraft.autoi18n.client.mc;

import dev.sinecraft.autoi18n.client.AutoI18nRuntime;
import dev.sinecraft.autoi18n.client.ClientPlatform;
import dev.sinecraft.autoi18n.client.LocalizedText;
import dev.sinecraft.autoi18n.core.ModRoot;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.components.toasts.SystemToast;
import net.minecraft.client.gui.screens.TitleScreen;
import net.minecraft.locale.Language;
import net.minecraft.network.chat.Component;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;

import java.nio.file.Path;
import java.util.List;
import java.util.concurrent.CompletableFuture;
import java.util.function.Consumer;
import java.util.function.Supplier;

/**
 * ClientPlatform implementation shared by all 26.x loader entry points.
 */
public class ModernClientPlatform implements ClientPlatform {
	private static final Logger LOGGER = LoggerFactory.getLogger("autoi18n");
	private final Path gameDir;
	private final Supplier<List<ModRoot>> modScanner;

	public ModernClientPlatform(Path gameDir, Supplier<List<ModRoot>> modScanner) {
		this.gameDir = gameDir;
		this.modScanner = modScanner;
	}

	public static Component toComponent(LocalizedText text) {
		if (text == null) {
			return Component.empty();
		}
		if (text.isLiteral()) {
			return Component.literal(text.literal());
		}
		Object[] raw = text.copyArgs();
		Object[] args = new Object[raw.length];
		for (int i = 0; i < raw.length; i++) {
			args[i] = raw[i] instanceof LocalizedText nested ? toComponent(nested) : raw[i];
		}
		return Component.translatable(text.key(), args);
	}

	@Override
	public Path gameDirectory() {
		return gameDir;
	}

	@Override
	public String gameLocale() {
		Minecraft client = Minecraft.getInstance();
		if (client != null && client.getLanguageManager() != null) {
			String selected = client.getLanguageManager().getSelected();
			if (selected != null && !selected.isBlank()) {
				return selected;
			}
		}
		return "en_us";
	}

	@Override
	public List<ModRoot> scanMods() {
		return modScanner.get();
	}

	@Override
	public boolean isClientReady() {
		Minecraft client = Minecraft.getInstance();
		return client != null && client.gui != null;
	}

	@Override
	public void requestResourceReload(Consumer<Throwable> completion) {
		Minecraft client = Minecraft.getInstance();
		if (client == null) {
			throw new IllegalStateException("Minecraft client is not available");
		}
		CompletableFuture<Void> future = client.reloadResourcePacks();
		future.whenComplete((ignored, error) -> AutoI18nRuntime.enqueueUi(() -> completion.accept(error)));
	}

	@Override
	public void notifyUser(LocalizedText title, LocalizedText message) {
		Minecraft client = Minecraft.getInstance();
		if (client == null) {
			return;
		}
		try {
			SystemToast.add(client.gui.toastManager(), SystemToast.SystemToastId.PERIODIC_NOTIFICATION,
				toComponent(title), toComponent(message));
		} catch (RuntimeException e) {
			LOGGER.debug("AutoI18n toast failed ({})", e.getClass().getSimpleName());
		}
		if (client.level != null && client.player != null) {
			try {
				client.gui.hud.getChat().addClientSystemMessage(
					Component.empty().append(toComponent(title)).append(" ").append(toComponent(message)));
			} catch (RuntimeException e) {
				LOGGER.debug("AutoI18n chat notification failed ({})", e.getClass().getSimpleName());
			}
		}
	}

	@Override
	public void sendChatMessage(LocalizedText message) {
		Minecraft client = Minecraft.getInstance();
		if (client == null || client.level == null || client.player == null || message == null) {
			return;
		}
		try {
			client.gui.hud.getChat().addClientSystemMessage(toComponent(message));
		} catch (RuntimeException e) {
			LOGGER.debug("AutoI18n chat message failed ({})", e.getClass().getSimpleName());
		}
	}

	@Override
	public void openConfigScreen() {
		ModernConfigScreen.open(this);
	}

	@Override
	public String translate(LocalizedText text) {
		return toComponent(text).getString();
	}

	@Override
	public String clipboardGet() {
		Minecraft client = Minecraft.getInstance();
		return client == null ? "" : client.keyboardHandler.getClipboard();
	}

	@Override
	public void clipboardSet(String text) {
		Minecraft client = Minecraft.getInstance();
		if (client != null && text != null) {
			client.keyboardHandler.setClipboard(text);
		}
	}

	@Override
	public String languageValue(String key) {
		return Language.getInstance().getOrDefault(key);
	}

	@Override
	public boolean generatedPackSelected() {
		Minecraft client = Minecraft.getInstance();
		if (client == null) {
			return false;
		}
		return client.getResourcePackRepository().getSelectedIds().contains("autoi18n_generated");
	}

	@Override
	public boolean smokeScreenReady() {
		Minecraft client = Minecraft.getInstance();
		return client != null && client.gui != null && client.gui.screen() instanceof TitleScreen;
	}

	@Override
	public boolean switchConfigTabForSmoke(int tabIndex) {
		Minecraft client = Minecraft.getInstance();
		if (client != null && client.gui.screen() instanceof ModernConfigScreen screen) {
			return screen.selectTabForSmoke(tabIndex);
		}
		return false;
	}

	@Override
	public void stopClientForSmoke() {
		Minecraft client = Minecraft.getInstance();
		if (client != null) {
			client.stop();
		}
	}
}
