package dev.sinecraft.autoi18n.core;

public record CoverageStats(int enUsKeys, int translatedKeys, int missingKeys, int extraTargetKeys, double coverage) {
	public static CoverageStats empty() {
		return new CoverageStats(0, 0, 0, 0, 0.0);
	}

	public int coveragePercent() {
		return (int) Math.round(coverage * 100.0);
	}
}
