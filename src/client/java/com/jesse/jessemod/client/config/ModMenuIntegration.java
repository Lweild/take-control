package com.jesse.jessemod.client.config;

import com.terraformersmc.modmenu.api.ConfigScreenFactory;
import com.terraformersmc.modmenu.api.ModMenuApi;
import net.fabricmc.loader.api.FabricLoader;

/**
 * Mod Menu entrypoint: adds the Config button for this mod. Only loaded when Mod Menu
 * is installed; the screen itself needs Cloth Config, so without it there is no button
 * (values can still be edited in config/jessemod.json).
 */
public class ModMenuIntegration implements ModMenuApi {
	@Override
	public ConfigScreenFactory<?> getModConfigScreenFactory() {
		if (!FabricLoader.getInstance().isModLoaded("cloth-config")) {
			return parent -> null;
		}
		return JesseModConfigScreen::create;
	}
}
