package dev.sinecraft.autoi18n.core.provider;

import com.google.gson.JsonArray;
import com.google.gson.JsonElement;
import com.google.gson.JsonParser;
import dev.sinecraft.autoi18n.core.CancellationToken;
import dev.sinecraft.autoi18n.core.ProviderProfile;

import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

/**
 * Keyless Microsoft Bing web translator: loads the public translator page to obtain an IG/IID pair
 * and an abuse-prevention token, then posts each text to {@code ttranslatev3}. The edge auth
 * endpoint previously used here has been retired, while this web flow works without a proxy in
 * mainland China.
 */
public final class BingFreeProvider extends BaseSingleItemProvider {
	public static final String DEFAULT_BASE_URL = "https://cn.bing.com";
	private static final String USER_AGENT =
		"Mozilla/5.0 (Windows NT 10.0; Win64; x64) AppleWebKit/537.36 (KHTML, like Gecko) Chrome/131.0 Safari/537.36";
	private static final Pattern IG_PATTERN = Pattern.compile("IG:\"([0-9A-Fa-f]+)\"");
	private static final Pattern IID_PATTERN = Pattern.compile("data-iid=\"([^\"]+)\"");
	private static final Pattern TOKEN_PATTERN = Pattern.compile(
		"params_AbusePreventionHelper\\s*=\\s*\\[\\s*\"?(\\d+)\"?\\s*,\\s*\"([^\"]+)\"\\s*,\\s*(\\d+)\\s*]");
	private static final long MAX_SESSION_MS = 30 * 60_000L;
	private static final long SESSION_SAFETY_MS = 60_000L;

	private String sessionIg = "";
	private String sessionIid = "";
	private String sessionKey = "";
	private String sessionToken = "";
	private long sessionExpiresAt;

	public BingFreeProvider(ProviderProfile profile, ProviderContext context) {
		super("bing_free", profile, context);
	}

	@Override
	public synchronized Map<String, String> translateBatch(List<TranslationItem> items, String sourceLocale,
			String targetLocale, CancellationToken cancel) throws ProviderException {
		return super.translateBatch(items, sourceLocale, targetLocale, cancel);
	}

	@Override
	protected String translateOne(String text, String sourceLocale, String targetLocale, CancellationToken cancel)
			throws ProviderException {
		return requestText(text, sourceLocale, targetLocale, cancel);
	}

	private String requestText(String text, String sourceLocale, String targetLocale, CancellationToken cancel)
			throws ProviderException {
		String base = trimTrailingSlash(setting("baseUrl", DEFAULT_BASE_URL));
		Map<String, String> form = new LinkedHashMap<>();
		form.put("fromLang",
			ProviderLocales.isAuto(sourceLocale) ? "auto-detect" : ProviderLocales.azureTarget(sourceLocale));
		form.put("to", ProviderLocales.azureTarget(targetLocale));
		form.put("text", text == null ? "" : text);
		Map<String, String> headers = new LinkedHashMap<>();
		headers.put("Accept", "application/json,text/plain,*/*");
		headers.put("Accept-Language", "zh-CN,zh;q=0.9,en;q=0.8");
		headers.put("User-Agent", USER_AGENT);
		headers.put("Referer", base + "/translator");
		headers.put("Origin", base);
		boolean refreshed = false;
		while (true) {
			Session session = session(cancel, refreshed);
			Map<String, String> body = new LinkedHashMap<>(form);
			body.put("token", session.token);
			body.put("key", session.key);
			String url = base + "/ttranslatev3?isVertical=1&&IG=" + session.ig + "&IID=" + session.iid;
			HttpResponseData response = postForm(url, headers, body, cancel);
			if ((response.status() == 401 || response.status() == 403) && !refreshed) {
				refreshed = true;
				clearSession();
				continue;
			}
			if (!response.successful()) {
				throw ProviderException.http(response.status(), response.body(), profile);
			}
			JsonElement parsed;
			try {
				parsed = JsonParser.parseString(response.body());
			} catch (RuntimeException e) {
				throw ProviderException.parse("Bing free translate returned invalid JSON");
			}
			return translatedText(parsed);
		}
	}

	private Session session(CancellationToken cancel, boolean forceRefresh) throws ProviderException {
		long now = System.currentTimeMillis();
		if (!forceRefresh && !sessionToken.isBlank() && now < sessionExpiresAt) {
			return new Session(sessionIg, sessionIid, sessionKey, sessionToken);
		}
		String base = trimTrailingSlash(setting("baseUrl", DEFAULT_BASE_URL));
		Map<String, String> headers = new LinkedHashMap<>();
		headers.put("Accept", "text/html,application/xhtml+xml,application/xml;q=0.9,*/*;q=0.8");
		headers.put("Accept-Language", "zh-CN,zh;q=0.9,en;q=0.8");
		headers.put("User-Agent", USER_AGENT);
		HttpResponseData response = send("GET", base + "/translator", headers, null, cancel);
		if (!response.successful()) {
			throw ProviderException.http(response.status(), response.body(), profile);
		}
		String html = response.body();
		Matcher ig = IG_PATTERN.matcher(html);
		Matcher iid = IID_PATTERN.matcher(html);
		Matcher token = TOKEN_PATTERN.matcher(html);
		if (!ig.find() || !token.find()) {
			throw ProviderException.parse("Bing free translate could not read the translator page token");
		}
		String iidValue = iid.find() ? iid.group(1) : "translator.5028";
		long ttl;
		try {
			ttl = Long.parseLong(token.group(3));
		} catch (NumberFormatException e) {
			ttl = MAX_SESSION_MS;
		}
		long lifetime = Math.max(1_000L, Math.min(ttl, MAX_SESSION_MS) - SESSION_SAFETY_MS);
		sessionIg = ig.group(1);
		sessionIid = iidValue;
		sessionKey = token.group(1);
		sessionToken = token.group(2);
		sessionExpiresAt = now + lifetime;
		return new Session(sessionIg, sessionIid, sessionKey, sessionToken);
	}

	private void clearSession() {
		sessionToken = "";
		sessionExpiresAt = 0L;
	}

	private static String translatedText(JsonElement parsed) throws ProviderException {
		if (parsed == null || !parsed.isJsonArray() || parsed.getAsJsonArray().isEmpty()) {
			throw ProviderException.parse("Bing free translate returned an unexpected response");
		}
		JsonArray list = parsed.getAsJsonArray();
		JsonElement first = list.get(0);
		if (first == null || !first.isJsonObject()) {
			throw ProviderException.parse("Bing free translate returned an unexpected response");
		}
		JsonElement translations = first.getAsJsonObject().get("translations");
		if (translations == null || !translations.isJsonArray() || translations.getAsJsonArray().isEmpty()) {
			throw ProviderException.parse("Bing free translate returned no translation");
		}
		JsonElement entry = translations.getAsJsonArray().get(0);
		if (entry == null || !entry.isJsonObject()) {
			throw ProviderException.parse("Bing free translate returned no translation");
		}
		JsonElement text = entry.getAsJsonObject().get("text");
		if (text == null || !text.isJsonPrimitive() || text.getAsString().isBlank()) {
			throw ProviderException.parse("Bing free translate returned no translation");
		}
		return text.getAsString();
	}

	private static String trimTrailingSlash(String value) {
		String result = value;
		while (result.endsWith("/")) {
			result = result.substring(0, result.length() - 1);
		}
		return result;
	}

	private record Session(String ig, String iid, String key, String token) {
	}
}
