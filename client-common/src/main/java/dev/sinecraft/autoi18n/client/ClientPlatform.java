package dev.sinecraft.autoi18n.client;

import dev.sinecraft.autoi18n.core.ModRoot;
import dev.sinecraft.autoi18n.client.ui.UiHost;

import java.nio.file.Path;
import java.util.List;
import java.util.function.Consumer;

/**
 * Bridge between the Minecraft-agnostic client runtime and a loader/version specific adapter.
 */
public interface ClientPlatform extends UiHost {
	Path gameDirectory();

	String gameLocale();

	List<ModRoot> scanMods();

	boolean isClientReady();

	/**
	 * Requests a client resource reload. The completion callback must run on the client thread
	 * (the runtime's UI queue is drained there) and receives null on success or the failure.
	 */
	void requestResourceReload(Consumer<Throwable> completion);

	void notifyUser(LocalizedText title, LocalizedText message);

	default void sendChatMessage(LocalizedText message) {
	}

	void openConfigScreen();

	String translate(LocalizedText text);

	/**
	 * Reads a currently active translation value from the game's language storage (smoke checks).
	 */
	String languageValue(String key);

	default boolean generatedPackSelected() {
		return false;
	}

	default boolean smokeScreenReady() {
		return true;
	}

	default String smokeScreenName() {
		return "";
	}

	default boolean switchConfigTabForSmoke(int tabIndex) {
		return false;
	}

	default void stopClientForSmoke() {
	}
}
