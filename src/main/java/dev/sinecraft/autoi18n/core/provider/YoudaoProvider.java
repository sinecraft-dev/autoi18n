package dev.sinecraft.autoi18n.core.provider;

import com.google.gson.JsonArray;
import com.google.gson.JsonElement;
import com.google.gson.JsonObject;
import com.google.gson.JsonParser;
import dev.sinecraft.autoi18n.core.CancellationToken;
import dev.sinecraft.autoi18n.core.ProviderProfile;

import java.time.Instant;
import java.util.LinkedHashMap;
import java.util.Map;
import java.util.UUID;

public final class YoudaoProvider extends BaseSingleItemProvider {
	public YoudaoProvider(ProviderProfile profile, ProviderContext context) {
		super("youdao", profile, context);
	}

	@Override
	protected String translateOne(String text, String sourceLocale, String targetLocale, CancellationToken cancel)
			throws ProviderException {
		String url = requireSetting("baseUrl");
		String appKey = requireSetting("appId");
		String appSecret = requireSetting("appSecret");
		String salt = UUID.randomUUID().toString();
		String curtime = Long.toString(Instant.now().getEpochSecond());
		String sign = SigningSupport.sha256Hex(appKey + truncate(text) + salt + curtime + appSecret);
		Map<String, String> form = new LinkedHashMap<>();
		form.put("q", text);
		form.put("from", ProviderLocales.language(sourceLocale));
		form.put("to", ProviderLocales.youdaoTarget(targetLocale));
		form.put("appKey", appKey);
		form.put("salt", salt);
		form.put("sign", sign);
		form.put("signType", "v3");
		form.put("curtime", curtime);
		HttpResponseData response = postForm(url, Map.of(), form, cancel);
		if (!response.successful()) {
			throw ProviderException.http(response.status(), response.body(), profile);
		}
		JsonObject root;
		try {
			JsonElement parsed = JsonParser.parseString(response.body());
			if (!parsed.isJsonObject()) {
				throw ProviderException.parse("Youdao returned a non-object JSON response");
			}
			root = parsed.getAsJsonObject();
		} catch (ProviderException e) {
			throw e;
		} catch (RuntimeException e) {
			throw ProviderException.parse("Youdao returned invalid JSON");
		}
		String errorCode = root.has("errorCode") ? root.get("errorCode").getAsString() : "";
		if (!"0".equals(errorCode)) {
			String message = youdaoError(errorCode);
			boolean retryable = "411".equals(errorCode) || "500".equals(errorCode) || "501".equals(errorCode);
			throw new ProviderException("vendor_error", "Youdao Translate error " + errorCode + ": " + message, retryable);
		}
		JsonElement translation = root.get("translation");
		if (translation == null || !translation.isJsonArray() || translation.getAsJsonArray().isEmpty()) {
			throw ProviderException.parse("Youdao response did not contain translation");
		}
		JsonArray array = translation.getAsJsonArray();
		StringBuilder builder = new StringBuilder();
		for (int i = 0; i < array.size(); i++) {
			if (i > 0) {
				builder.append('\n');
			}
			builder.append(array.get(i).getAsString());
		}
		return builder.toString();
	}

	public static String truncate(String text) {
		if (text.length() <= 20) {
			return text;
		}
		return text.substring(0, 10) + text.length() + text.substring(text.length() - 10);
	}

	private static String youdaoError(String code) {
		return switch (code) {
			case "101" -> "missing appKey";
			case "102" -> "invalid account";
			case "108" -> "invalid appKey";
			case "110" -> "invalid signature";
			case "111" -> "invalid salt/curtime";
			case "113" -> "invalid signType";
			case "202" -> "invalid signature";
			case "401" -> "unsupported language";
			case "411" -> "rate limited";
			case "500" -> "server error";
			default -> "provider rejected the request";
		};
	}
}
