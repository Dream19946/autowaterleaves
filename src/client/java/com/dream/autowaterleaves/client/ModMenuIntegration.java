package com.dream.autowaterleaves.client;

import com.terraformersmc.modmenu.api.ConfigScreenFactory;
import com.terraformersmc.modmenu.api.ModMenuApi;

/** Mod Menu'de "Ayarlar" butonu bu ekranı açar. Mod Menu kurulu değilse hiç yüklenmez. */
public class ModMenuIntegration implements ModMenuApi {
	@Override
	public ConfigScreenFactory<?> getModConfigScreenFactory() {
		return WLSettingsScreen::new;
	}
}
