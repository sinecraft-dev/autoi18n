package dev.sinecraft.autoi18n.core;

import java.util.ArrayList;
import java.util.List;

public final class ExportReport {
	public String generatedAt = "";
	public String targetLocale = "";
	public String provider = "";
	public boolean exportMissingOnly;
	public boolean useOverridesOnExport;
	public String exportDirectory = "";
	public int totalNamespaces;
	public int totalEnUsKeys;
	public int totalOriginalTranslated;
	public int totalAddedTranslations;
	public int totalFailedKeys;
	public int totalOverridesApplied;
	public double overallCoverageBefore;
	public double overallCoverageAfter;
	public List<NamespaceReport> namespaces = new ArrayList<>();
	public List<ModRef> modsWithoutEnUsLang = new ArrayList<>();
	public List<LowCoverageReport> lowCoverageNamespaces = new ArrayList<>();
	public List<FailureReport> failures = new ArrayList<>();
	public List<String> warnings = new ArrayList<>();
	public List<String> notes = new ArrayList<>();

	public static final class NamespaceReport {
		public String namespace = "";
		public List<ModRef> mods = new ArrayList<>();
		public String locale = "";
		public int enUsKeys;
		public int originalTranslated;
		public int addedTranslations;
		public int overridesApplied;
		public int failedKeys;
		public int exportedKeys;
		public double coverageBefore;
		public double coverageAfter;
		public String outputFile = "";
		public List<String> overrideErrors = new ArrayList<>();
	}

	public static final class ModRef {
		public String id = "";
		public String name = "";

		public ModRef() {
		}

		public ModRef(String id, String name) {
			this.id = id;
			this.name = name;
		}
	}

	public static final class LowCoverageReport {
		public String namespace = "";
		public List<ModRef> mods = new ArrayList<>();
		public int enUsKeys;
		public int translatedKeys;
		public double coverage;
	}

	public static final class FailureReport {
		public String namespace = "";
		public String key = "";
		public String ownerMod = "";
		public String reason = "";

		public FailureReport() {
		}

		public FailureReport(String namespace, String key, String ownerMod, String reason) {
			this.namespace = namespace;
			this.key = key;
			this.ownerMod = ownerMod;
			this.reason = reason;
		}
	}
}
