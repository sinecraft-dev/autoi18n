package dev.sinecraft.autoi18n.core.provider;

import com.google.gson.JsonElement;
import com.google.gson.JsonParser;
import dev.sinecraft.autoi18n.core.CancellableSleep;
import dev.sinecraft.autoi18n.core.CancellationToken;
import dev.sinecraft.autoi18n.core.ProviderProfile;

import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

/**
 * Keyless Google Translate web endpoint ({@code translate_a/single}). Multiple short single-line
 * texts are joined with newlines into one request; when the response does not preserve the exact
 * number of lines the batch falls back to one request per key so translations stay aligned.
 */
public final class GoogleFreeProvider extends BaseSingleItemProvider {
	public static final String DEFAULT_BASE_URL = "https://translate.googleapis.com";
	private static final int MAX_BATCH_ITEMS = 40;
	private static final int MAX_BATCH_CHARS = 1200;
	private boolean sentAny;

	public GoogleFreeProvider(ProviderProfile profile, ProviderContext context) {
		super("google_free", profile, context);
	}

	@Override
	public synchronized Map<String, String> translateBatch(List<TranslationItem> items, String sourceLocale,
			String targetLocale, CancellationToken cancel) throws ProviderException {
		Map<String, String> result = new LinkedHashMap<>();
		sentAny = false;
		List<TranslationItem> chunk = new ArrayList<>();
		int chunkChars = 0;
		for (TranslationItem item : items) {
			if (cancel != null) {
				cancel.throwIfCancelled();
			}
			String text = item.text() == null ? "" : item.text();
			if (text.isEmpty()) {
				continue;
			}
			boolean batchable = !text.contains("\n") && text.length() <= 250;
			if (!batchable) {
				flushChunk(chunk, result, sourceLocale, targetLocale, cancel);
				chunkChars = 0;
				waitBetweenRequests(cancel);
				String translated = requestText(text, sourceLocale, targetLocale, cancel);
				result.put(item.id(), translated);
				continue;
			}
			if (!chunk.isEmpty() && (chunk.size() >= MAX_BATCH_ITEMS || chunkChars + text.length() > MAX_BATCH_CHARS)) {
				flushChunk(chunk, result, sourceLocale, targetLocale, cancel);
				chunk.clear();
				chunkChars = 0;
			}
			chunk.add(item);
			chunkChars += text.length();
		}
		flushChunk(chunk, result, sourceLocale, targetLocale, cancel);
		return result;
	}

	private void flushChunk(List<TranslationItem> chunk, Map<String, String> result, String sourceLocale,
			String targetLocale, CancellationToken cancel) throws ProviderException {
		if (chunk.isEmpty()) {
			return;
		}
		List<TranslationItem> current = new ArrayList<>(chunk);
		chunk.clear();
		waitBetweenRequests(cancel);
		if (current.size() == 1) {
			result.put(current.get(0).id(), requestText(current.get(0).text(), sourceLocale, targetLocale, cancel));
			return;
		}
		StringBuilder joined = new StringBuilder();
		for (int i = 0; i < current.size(); i++) {
			if (i > 0) {
				joined.append('\n');
			}
			joined.append(current.get(i).text());
		}
		String translated = requestText(joined.toString(), sourceLocale, targetLocale, cancel);
		String[] parts = translated.split("\n", -1);
		if (parts.length == current.size()) {
			for (int i = 0; i < current.size(); i++) {
				if (!parts[i].isBlank()) {
					result.put(current.get(i).id(), parts[i]);
				}
			}
			return;
		}
		for (TranslationItem item : current) {
			waitBetweenRequests(cancel);
			result.put(item.id(), requestText(item.text(), sourceLocale, targetLocale, cancel));
		}
	}

	private void waitBetweenRequests(CancellationToken cancel) {
		if (sentAny) {
			CancellableSleep.sleep(context.requestDelayMs(), cancel);
		}
		sentAny = true;
	}

	@Override
	protected String translateOne(String text, String sourceLocale, String targetLocale, CancellationToken cancel)
			throws ProviderException {
		waitBetweenRequests(cancel);
		return requestText(text, sourceLocale, targetLocale, cancel);
	}

	private String requestText(String text, String sourceLocale, String targetLocale, CancellationToken cancel)
			throws ProviderException {
		String base = setting("baseUrl", DEFAULT_BASE_URL);
		String endpoint = base.contains("/translate_a/single") ? base : Urls.appendPath(base, "/translate_a/single");
		Map<String, String> params = new LinkedHashMap<>();
		params.put("client", "gtx");
		params.put("sl", ProviderLocales.webTarget(sourceLocale));
		params.put("tl", ProviderLocales.webTarget(targetLocale));
		params.put("dt", "t");
		params.put("q", text);
		String url = Urls.appendQuery(endpoint, params);
		Map<String, String> headers = new LinkedHashMap<>();
		headers.put("Accept", "application/json,text/plain,*/*");
		headers.put("Accept-Language", "en-US,en;q=0.9");
		headers.put("User-Agent",
			"Mozilla/5.0 (Windows NT 10.0; Win64; x64) AppleWebKit/537.36 (KHTML, like Gecko) Chrome/131.0 Safari/537.36");
		HttpResponseData response = send("GET", url, headers, null, cancel);
		if (!response.successful()) {
			throw ProviderException.http(response.status(), response.body(), profile);
		}
		if (response.body().isBlank()) {
			throw ProviderException.parse("Google free translate returned an empty response");
		}
		JsonElement parsed;
		try {
			parsed = JsonParser.parseString(response.body());
		} catch (RuntimeException e) {
			throw ProviderException.parse("Google free translate returned invalid JSON");
		}
		if (!parsed.isJsonArray() || parsed.getAsJsonArray().isEmpty()) {
			throw ProviderException.parse("Google free translate returned an unexpected response");
		}
		JsonElement first = parsed.getAsJsonArray().get(0);
		if (!first.isJsonArray()) {
			throw ProviderException.parse("Google free translate returned an unexpected response");
		}
		StringBuilder translated = new StringBuilder();
		for (JsonElement segment : first.getAsJsonArray()) {
			if (segment.isJsonArray() && !segment.getAsJsonArray().isEmpty()) {
				JsonElement value = segment.getAsJsonArray().get(0);
				if (value.isJsonPrimitive()) {
					translated.append(value.getAsString());
				}
			}
		}
		String value = translated.toString();
		if (value.isBlank()) {
			throw ProviderException.parse("Google free translate returned no translation");
		}
		return value;
	}
}
