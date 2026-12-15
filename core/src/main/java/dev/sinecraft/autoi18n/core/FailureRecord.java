package dev.sinecraft.autoi18n.core;

public final class FailureRecord {
	public String key = "";
	public String reason = "";
	public String sourceHash = "";
	public String time = "";

	public FailureRecord() {
	}

	public FailureRecord(String key, String reason, String sourceHash, String time) {
		this.key = key;
		this.reason = reason;
		this.sourceHash = sourceHash;
		this.time = time;
	}
}
