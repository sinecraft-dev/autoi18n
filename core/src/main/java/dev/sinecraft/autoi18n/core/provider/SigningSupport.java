package dev.sinecraft.autoi18n.core.provider;

import dev.sinecraft.autoi18n.core.Hashing;

import javax.crypto.Mac;
import javax.crypto.spec.SecretKeySpec;
import java.net.URLEncoder;
import java.nio.charset.StandardCharsets;
import java.security.MessageDigest;
import java.security.NoSuchAlgorithmException;
import java.util.Base64;
import java.util.HexFormat;

public final class SigningSupport {
	private SigningSupport() {
	}

	public static String md5Hex(String text) {
		try {
			MessageDigest digest = MessageDigest.getInstance("MD5");
			return HexFormat.of().formatHex(digest.digest(text.getBytes(StandardCharsets.UTF_8)));
		} catch (NoSuchAlgorithmException e) {
			throw new IllegalStateException("MD5 unavailable", e);
		}
	}

	public static String sha256Hex(String text) {
		return Hashing.sha256(text);
	}

	public static byte[] hmacSha256(byte[] key, String data) {
		return hmac("HmacSHA256", key, data);
	}

	public static byte[] hmacSha1(byte[] key, String data) {
		return hmac("HmacSHA1", key, data);
	}

	public static String hex(byte[] bytes) {
		return HexFormat.of().formatHex(bytes);
	}

	public static String base64(byte[] bytes) {
		return Base64.getEncoder().encodeToString(bytes);
	}

	public static String percentEncodeAliyun(String value) {
		return URLEncoder.encode(value == null ? "" : value, StandardCharsets.UTF_8)
			.replace("+", "%20")
			.replace("*", "%2A")
			.replace("%7E", "~");
	}

	private static byte[] hmac(String algorithm, byte[] key, String data) {
		try {
			Mac mac = Mac.getInstance(algorithm);
			mac.init(new SecretKeySpec(key, algorithm));
			return mac.doFinal(data.getBytes(StandardCharsets.UTF_8));
		} catch (Exception e) {
			throw new IllegalStateException(algorithm + " unavailable", e);
		}
	}
}
