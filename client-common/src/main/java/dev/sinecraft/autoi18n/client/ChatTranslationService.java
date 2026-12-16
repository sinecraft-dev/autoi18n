package dev.sinecraft.autoi18n.client;

import org.slf4j.Logger;
import org.slf4j.LoggerFactory;

import java.util.Collections;
import java.util.LinkedHashMap;
import java.util.Map;
import java.util.Set;
import java.util.concurrent.ConcurrentHashMap;
import java.util.concurrent.Executor;
import java.util.function.Consumer;

/**
 * Asynchronous, de-duplicated translation pipeline for in-game chat lines. Network work runs off
 * the client thread and results are handed back through the supplied UI dispatcher.
 */
public final class ChatTranslationService {
	public interface Translator {
		String translate(String text, String targetLocale) throws Exception;
	}

	private static final Logger LOGGER = LoggerFactory.getLogger("autoi18n");
	public static final int MAX_TEXT_LENGTH = 500;
	private static final int MAX_CACHE_ENTRIES = 512;

	private final Executor executor;
	private final Consumer<Runnable> uiDispatcher;
	private final Map<String, String> cache = Collections.synchronizedMap(new LinkedHashMap<>(64, 0.75f, true) {
		@Override
		protected boolean removeEldestEntry(Map.Entry<String, String> eldest) {
			return size() > MAX_CACHE_ENTRIES;
		}
	});
	private final Set<String> inFlight = ConcurrentHashMap.newKeySet();

	public ChatTranslationService(Executor executor, Consumer<Runnable> uiDispatcher) {
		this.executor = executor;
		this.uiDispatcher = uiDispatcher;
	}

	public void submit(String rawText, String targetLocale, Translator translator, Consumer<String> onTranslated) {
		String text = rawText == null ? "" : rawText.trim();
		String locale = targetLocale == null ? "" : targetLocale.trim();
		if (text.isEmpty() || text.length() > MAX_TEXT_LENGTH || locale.isEmpty() || translator == null
			|| onTranslated == null || !hasTranslatableContent(text)) {
			return;
		}
		String key = locale + '\u0000' + text;
		String cached = cache.get(key);
		if (cached != null) {
			dispatch(onTranslated, cached);
			return;
		}
		if (!inFlight.add(key)) {
			return;
		}
		executor.execute(() -> {
			String translated = null;
			try {
				translated = translator.translate(text, locale);
			} catch (Throwable error) {
				LOGGER.debug("AutoI18n chat translation failed ({})", error.getClass().getSimpleName());
			} finally {
				inFlight.remove(key);
			}
			if (translated == null) {
				return;
			}
			String value = translated.trim();
			if (value.isEmpty() || value.equalsIgnoreCase(text)) {
				return;
			}
			cache.put(key, value);
			dispatch(onTranslated, value);
		});
	}

	private void dispatch(Consumer<String> callback, String value) {
		uiDispatcher.accept(() -> {
			try {
				callback.accept(value);
			} catch (RuntimeException e) {
				LOGGER.debug("AutoI18n chat translation callback failed ({})", e.getClass().getSimpleName());
			}
		});
	}

	private static boolean hasTranslatableContent(String text) {
		for (int i = 0; i < text.length(); i++) {
			if (Character.isLetterOrDigit(text.charAt(i))) {
				return true;
			}
		}
		return false;
	}
}
