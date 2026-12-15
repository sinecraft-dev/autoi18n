package dev.sinecraft.autoi18n.core.provider;

import java.util.List;

public record ProviderDescriptor(String typeId, String labelKey, String descriptionKey, List<FieldSpec> fields,
		ProviderFactory factory) {
	public ProviderDescriptor {
		fields = List.copyOf(fields);
	}

	public record FieldSpec(String key, String labelKey, boolean secret, boolean required, String hintKey) {
	}
}
