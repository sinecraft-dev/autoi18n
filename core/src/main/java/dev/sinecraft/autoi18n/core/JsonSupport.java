package dev.sinecraft.autoi18n.core;

import com.google.gson.Gson;
import com.google.gson.GsonBuilder;
import com.google.gson.JsonElement;
import com.google.gson.JsonObject;
import com.google.gson.JsonParser;

import java.io.IOException;
import java.io.InputStream;
import java.nio.charset.StandardCharsets;
import java.nio.file.AtomicMoveNotSupportedException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.nio.file.StandardCopyOption;
import java.util.Map;
import java.util.TreeMap;

public final class JsonSupport {
	public static final Gson PRETTY_GSON = new GsonBuilder().disableHtmlEscaping().setPrettyPrinting().create();
	public static final Gson COMPACT_GSON = new GsonBuilder().disableHtmlEscaping().create();

	private JsonSupport() {
	}

	public static JsonObject parseObject(Path file) throws IOException {
		String text = Files.readString(file, StandardCharsets.UTF_8);
		try {
			JsonElement element = JsonParser.parseString(stripBom(text));
			if (!element.isJsonObject()) {
				throw new IOException("Expected a JSON object in " + file);
			}
			return element.getAsJsonObject();
		} catch (RuntimeException e) {
			throw new IOException("Invalid JSON in " + file + ": " + e.getMessage(), e);
		}
	}

	public static Map<String, String> readStringMap(Path file) throws IOException {
		return toStringMap(parseObject(file));
	}

	public static Map<String, String> readStringMap(InputStream input, String description) throws IOException {
		String text = new String(input.readAllBytes(), StandardCharsets.UTF_8);
		try {
			JsonElement element = JsonParser.parseString(stripBom(text));
			if (!element.isJsonObject()) {
				throw new IOException("Expected a JSON object in " + description);
			}
			return toStringMap(element.getAsJsonObject());
		} catch (RuntimeException e) {
			throw new IOException("Invalid JSON in " + description + ": " + e.getMessage(), e);
		}
	}

	public static Map<String, String> toStringMap(JsonObject object) {
		Map<String, String> result = new TreeMap<>();
		for (Map.Entry<String, JsonElement> entry : object.entrySet()) {
			JsonElement value = entry.getValue();
			if (value != null && value.isJsonPrimitive() && value.getAsJsonPrimitive().isString()) {
				result.put(entry.getKey(), value.getAsString());
			}
		}
		return result;
	}

	public static void writePretty(Path file, Object value) throws IOException {
		writeString(file, PRETTY_GSON.toJson(value) + System.lineSeparator());
	}

	public static void writeString(Path file, String content) throws IOException {
		Path parent = file.toAbsolutePath().getParent();
		if (parent != null) {
			Files.createDirectories(parent);
		}
		Path temp = file.resolveSibling(file.getFileName() + ".tmp");
		Files.writeString(temp, content, StandardCharsets.UTF_8);
		try {
			Files.move(temp, file, StandardCopyOption.ATOMIC_MOVE, StandardCopyOption.REPLACE_EXISTING);
		} catch (AtomicMoveNotSupportedException e) {
			Files.move(temp, file, StandardCopyOption.REPLACE_EXISTING);
		}
	}

	public static String stripBom(String text) {
		return !text.isEmpty() && text.charAt(0) == '\uFEFF' ? text.substring(1) : text;
	}

	public static JsonObject newObject() {
		return new JsonObject();
	}
}
