package dev.sinecraft.autoi18n.core.provider;

import com.google.gson.JsonArray;
import com.google.gson.JsonElement;
import com.google.gson.JsonObject;
import dev.sinecraft.autoi18n.core.CancellationToken;
import dev.sinecraft.autoi18n.core.ProviderProfile;

import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

public final class BaiduProvider extends BaseSingleItemProvider {
	public BaiduProvider(ProviderProfile profile, ProviderContext context) {
		super("baidu", profile, context);
	}

	@Override
	protected String translateOne(String text, String sourceLocale, String targetLocale, CancellationToken cancel)
			throws ProviderException {
		String url = requireSetting("baseUrl");
		String appId = requireSetting("appId");
		String appSecret = requireSetting("appSecret");
		String salt = Long.toString(System.currentTimeMillis());
		String sign = SigningSupport.md5Hex(appId + text + salt + appSecret);
		Map<String, String> form = new LinkedHashMap<>();
		form.put("q", text);
		form.put("from", ProviderLocales.language(sourceLocale));
		form.put("to", ProviderLocales.baiduTarget(targetLocale));
		form.put("appid", appId);
		form.put("salt", salt);
		form.put("sign", sign);
		HttpResponseData response = postForm(url, Map.of(), form, cancel);
		if (!response.successful()) {
			throw ProviderException.http(response.status(), response.body(), profile);
		}
		JsonObject root = parseResponseObject(response.body());
		JsonElement errorCode = root.get("error_code");
		if (errorCode != null && !errorCode.isJsonNull()) {
			String code = errorCode.getAsString();
			String message = root.has("error_msg") ? root.get("error_msg").getAsString() : "";
			boolean retryable = code.equals("52001") || code.equals("52002") || code.equals("54003");
			throw new ProviderException("vendor_error", "Baidu Translate error " + code + ": "
				+ SecretRedactor.sanitize(message, profile), retryable);
		}
		JsonElement result = root.get("trans_result");
		if (result == null || !result.isJsonArray()) {
			throw ProviderException.parse("Baidu Translate response did not contain trans_result");
		}
		JsonArray array = result.getAsJsonArray();
		List<String> pieces = new ArrayList<>();
		for (JsonElement element : array) {
			if (element.isJsonObject()) {
				JsonElement dst = element.getAsJsonObject().get("dst");
				if (dst != null && dst.isJsonPrimitive()) {
					pieces.add(dst.getAsString());
				}
			}
		}
		if (pieces.isEmpty()) {
			throw ProviderException.parse("Baidu Translate returned no translation");
		}
		return String.join("\n", pieces);
	}

	private static JsonObject parseResponseObject(String body) throws ProviderException {
		try {
			JsonElement parsed = com.google.gson.JsonParser.parseString(body);
			if (!parsed.isJsonObject()) {
				throw ProviderException.parse("Baidu Translate returned a non-object JSON response");
			}
			return parsed.getAsJsonObject();
		} catch (ProviderException e) {
			throw e;
		} catch (RuntimeException e) {
			throw ProviderException.parse("Baidu Translate returned invalid JSON");
		}
	}
}
