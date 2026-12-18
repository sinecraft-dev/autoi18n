package dev.sinecraft.autoi18n.fabric;

import com.terraformersmc.modmenu.api.ConfigScreenFactory;
import com.terraformersmc.modmenu.api.ModMenuApi;
import dev.sinecraft.autoi18n.client.mc.LegacyAConfigScreen;

public final class ModMenuIntegration implements ModMenuApi {
	@Override
	public ConfigScreenFactory<?> getModConfigScreenFactory() {
		return parent -> new LegacyAConfigScreen(parent, AutoI18nFabric.platform());
	}
}
