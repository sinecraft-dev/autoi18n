package dev.sinecraft.autoi18n.core;

import java.util.Map;
import java.util.TreeMap;

public final class FailureFile {
	public String namespace = "";
	public String provider = "";
	public String locale = "";
	public Map<String, FailureRecord> failures = new TreeMap<>();

	public FailureFile() {
	}
}
