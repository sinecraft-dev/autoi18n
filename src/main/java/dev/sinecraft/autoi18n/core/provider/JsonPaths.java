package dev.sinecraft.autoi18n.core.provider;

import com.google.gson.JsonArray;
import com.google.gson.JsonElement;
import com.google.gson.JsonObject;

import java.util.ArrayList;
import java.util.List;

public final class JsonPaths {
	private JsonPaths() {
	}

	public static String readString(JsonElement root, String path) throws ProviderException {
		if (path == null || path.isBlank()) {
			if (root != null && root.isJsonPrimitive()) {
				return root.getAsString();
			}
			throw ProviderException.config("responsePath is required when the response root is not a string");
		}
		JsonElement current = root;
		for (Segment segment : parseSegments(path.trim())) {
			if (current == null || current.isJsonNull()) {
				throw ProviderException.parse("Response path '" + path + "' not found");
			}
			if (segment.index >= 0) {
				if (!current.isJsonArray()) {
					throw ProviderException.parse("Response path '" + path + "' expected an array");
				}
				JsonArray array = current.getAsJsonArray();
				if (segment.index >= array.size()) {
					throw ProviderException.parse("Response path '" + path + "' index out of bounds");
				}
				current = array.get(segment.index);
			} else {
				if (!current.isJsonObject()) {
					throw ProviderException.parse("Response path '" + path + "' expected an object");
				}
				JsonObject object = current.getAsJsonObject();
				if (!object.has(segment.field)) {
					throw ProviderException.parse("Response path '" + path + "' not found");
				}
				current = object.get(segment.field);
			}
		}
		if (current == null || current.isJsonNull() || !current.isJsonPrimitive()) {
			throw ProviderException.parse("Response path '" + path + "' did not resolve to a string");
		}
		return current.getAsString();
	}

	private static List<Segment> parseSegments(String path) throws ProviderException {
		List<Segment> segments = new ArrayList<>();
		for (String part : path.split("\\.")) {
			if (part.isEmpty()) {
				throw ProviderException.config("Invalid responsePath '" + path + "'");
			}
			int bracket = part.indexOf('[');
			if (bracket < 0) {
				segments.add(new Segment(part, -1));
				continue;
			}
			if (bracket > 0) {
				segments.add(new Segment(part.substring(0, bracket), -1));
			}
			int position = bracket;
			while (position < part.length()) {
				if (part.charAt(position) != '[') {
					throw ProviderException.config("Invalid responsePath '" + path + "'");
				}
				int close = part.indexOf(']', position + 1);
				if (close < 0) {
					throw ProviderException.config("Invalid responsePath '" + path + "'");
				}
				String number = part.substring(position + 1, close);
				try {
					segments.add(new Segment("", Integer.parseInt(number)));
				} catch (NumberFormatException e) {
					throw ProviderException.config("Invalid array index in responsePath '" + path + "'");
				}
				position = close + 1;
			}
		}
		return segments;
	}

	private record Segment(String field, int index) {
	}
}
