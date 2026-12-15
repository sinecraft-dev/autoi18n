package dev.sinecraft.autoi18n.core;

public final class ProtectionRules {
	public boolean checkPrintf = true;
	public boolean checkNewlines = true;
	public boolean checkFormattingCodes = true;
	public boolean checkBracePlaceholders = true;
	public boolean checkDollarPlaceholders = true;
	public boolean checkPercentPlaceholders = true;

	public ProtectionRules copy() {
		ProtectionRules copy = new ProtectionRules();
		copy.checkPrintf = checkPrintf;
		copy.checkNewlines = checkNewlines;
		copy.checkFormattingCodes = checkFormattingCodes;
		copy.checkBracePlaceholders = checkBracePlaceholders;
		copy.checkDollarPlaceholders = checkDollarPlaceholders;
		copy.checkPercentPlaceholders = checkPercentPlaceholders;
		return copy;
	}
}
