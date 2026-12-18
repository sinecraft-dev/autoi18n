package dev.sinecraft.autoi18n.client.mc;

import dev.sinecraft.autoi18n.client.AutoI18nRuntime;
import dev.sinecraft.autoi18n.client.ClientPlatform;
import dev.sinecraft.autoi18n.client.LocalizedText;
import dev.sinecraft.autoi18n.core.ModRoot;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.components.toasts.SystemToast;
import net.minecraft.client.gui.components.toasts.ToastComponent;
import net.minecraft.client.gui.screens.TitleScreen;
import net.minecraft.locale.Language;
import net.minecraft.network.chat.Component;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;

import java.lang.reflect.Method;
import java.nio.file.Path;
import java.util.List;
import java.util.concurrent.CompletableFuture;
import java.util.function.Consumer;
import java.util.function.Supplier;

/**
 * ClientPlatform implementation shared by 1.20.1 and 1.21.1 entry points.
 */
public class LegacyAClientPlatform implements ClientPlatform {
	private static final Logger LOGGER = LoggerFactory.getLogger("autoi18n");
	private static Method toastAddMethod;
	private static Object periodicNotification;
	private final Path gameDir;
	private final Supplier<List<ModRoot>> modScanner;

	public LegacyAClientPlatform(Path gameDir, Supplier<List<ModRoot>> modScanner) {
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
		return client != null && client.getLanguageManager() != null;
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
		Component titleComponent = toComponent(title);
		Component messageComponent = toComponent(message);
		try {
			ToastComponent toasts = client.getToasts();
			if (toastAddMethod == null) {
				Class<?> idType;
				try {
					idType = Class.forName("net.minecraft.client.gui.components.toasts.SystemToast$SystemToastId");
				} catch (ClassNotFoundException e) {
					idType = Class.forName("net.minecraft.client.gui.components.toasts.SystemToast$SystemToastIds");
				}
				periodicNotification = idType.getField("PERIODIC_NOTIFICATION").get(null);
				toastAddMethod = SystemToast.class.getMethod("add", ToastComponent.class, idType, Component.class, Component.class);
			}
			toastAddMethod.invoke(null, toasts, periodicNotification, titleComponent, messageComponent);
		} catch (ReflectiveOperationException | RuntimeException e) {
			LOGGER.debug("AutoI18n toast failed ({})", e.getClass().getSimpleName());
		}
		if (client.level != null && client.player != null) {
			try {
				client.player.displayClientMessage(Component.empty().append(titleComponent).append(" ").append(messageComponent), false);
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
			client.player.displayClientMessage(toComponent(message), false);
		} catch (RuntimeException e) {
			LOGGER.debug("AutoI18n chat message failed ({})", e.getClass().getSimpleName());
		}
	}

	@Override
	public void openConfigScreen() {
		Minecraft client = Minecraft.getInstance();
		if (client != null) {
			client.setScreen(new LegacyAConfigScreen(client.screen, this));
		}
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
	public boolean smokeScreenReady() {
		Minecraft client = Minecraft.getInstance();
		if (client == null || client.screen == null) {
			return false;
		}
		// Forge development clients show a mod-loading warning screen (for unsigned dev jars)
		// instead of the title screen; the smoke hook can open the settings screen over it.
		return client.screen instanceof TitleScreen
			|| "LoadingErrorScreen".equals(client.screen.getClass().getSimpleName());
	}

	@Override
	public String smokeScreenName() {
		Minecraft client = Minecraft.getInstance();
		if (client == null || client.screen == null) {
			return "null";
		}
		return client.screen.getClass().getName();
	}

	@Override
	public boolean switchConfigTabForSmoke(int tabIndex) {
		Minecraft client = Minecraft.getInstance();
		if (client != null && client.screen instanceof LegacyAConfigScreen screen) {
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
