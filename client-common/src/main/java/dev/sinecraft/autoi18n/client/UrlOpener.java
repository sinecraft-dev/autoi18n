package dev.sinecraft.autoi18n.client;

import java.awt.Desktop;
import java.net.URI;

/**
 * Opens documentation / API key signup pages in the user's default browser without depending on
 * Minecraft-internal helpers (which differ across versions).
 */
public final class UrlOpener {
	private UrlOpener() {
	}

	public static boolean open(String url) {
		if (url == null || url.isBlank()) {
			return false;
		}
		try {
			if (Desktop.isDesktopSupported() && Desktop.getDesktop().isSupported(Desktop.Action.BROWSE)) {
				Desktop.getDesktop().browse(URI.create(url));
				return true;
			}
		} catch (Exception ignored) {
			// fall through to OS commands
		}
		try {
			String os = System.getProperty("os.name", "").toLowerCase();
			ProcessBuilder builder;
			if (os.contains("win")) {
				builder = new ProcessBuilder("rundll32", "url.dll,FileProtocolHandler", url);
			} else if (os.contains("mac")) {
				builder = new ProcessBuilder("open", url);
			} else {
				builder = new ProcessBuilder("xdg-open", url);
			}
			builder.start();
			return true;
		} catch (Exception ignored) {
			return false;
		}
	}
}
