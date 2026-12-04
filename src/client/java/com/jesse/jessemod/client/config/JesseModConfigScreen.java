package com.jesse.jessemod.client.config;

import com.jesse.jessemod.config.JesseModConfig;
import com.jesse.jessemod.power.PowerConfig;
import com.jesse.jessemod.power.WeaponForm;
import me.shedaniel.clothconfig2.api.ConfigBuilder;
import me.shedaniel.clothconfig2.api.ConfigCategory;
import me.shedaniel.clothconfig2.api.ConfigEntryBuilder;
import net.minecraft.ChatFormatting;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.screens.Screen;
import net.minecraft.network.chat.Component;

import java.util.function.Consumer;

/**
 * Settings screen (Cloth Config), opened from Mod Menu. Edits a copy of the local
 * config; Save writes config/jessemod.json and applies it. While connected to a
 * multiplayer server, that server's values stay in effect until you disconnect.
 */
public final class JesseModConfigScreen {
	private JesseModConfigScreen() {}

	public static Screen create(Screen parent) {
		JesseModConfig edit = JesseModConfig.local.copy();
		JesseModConfig def = JesseModConfig.defaults();

		ConfigBuilder builder = ConfigBuilder.create()
				.setParentScreen(parent)
				.setTitle(Component.translatable("config.jessemod.title"))
				.setSavingRunnable(() -> {
					JesseModConfig.local = edit;
					edit.save();
					Minecraft mc = Minecraft.getInstance();
					// Singleplayer / main menu: apply now. On a remote server its values win while connected.
					if (mc.getConnection() == null || mc.hasSingleplayerServer()) {
						edit.apply();
					}
				});
		ConfigEntryBuilder eb = builder.entryBuilder();

		// ---- Weapon --------------------------------------------------------------
		ConfigCategory weapon = builder.getOrCreateCategory(Component.translatable("config.jessemod.category.weapon"));
		weapon.addEntry(eb.startTextDescription(Component.translatable("config.jessemod.server_note").withStyle(ChatFormatting.GRAY)).build());
		for (WeaponForm form : WeaponForm.values()) {
			JesseModConfig.FormStats stats = edit.forms.get(form.getSerializedName());
			JesseModConfig.FormStats defaults = def.forms.get(form.getSerializedName());
			weapon.addEntry(eb.startFloatField(Component.translatable("config.jessemod.form_ammo", form.displayName()), stats.ammoCost)
					.setDefaultValue(defaults.ammoCost).setMin(1f).setMax(PowerConfig.MAX_AMMO)
					.setTooltip(Component.translatable("config.jessemod.form_ammo.tooltip"))
					.setSaveConsumer(v -> stats.ammoCost = v).build());
			weapon.addEntry(eb.startFloatField(Component.translatable("config.jessemod.form_damage", form.displayName()), stats.damage)
					.setDefaultValue(defaults.damage).setMin(0f).setMax(1000f)
					.setTooltip(Component.translatable("config.jessemod.form_damage.tooltip." + form.getSerializedName()))
					.setSaveConsumer(v -> stats.damage = v).build());
		}
		floatField(weapon, eb, "ammo_regen_delay", edit.ammoRegenDelaySeconds, def.ammoRegenDelaySeconds, 0f, 30f, v -> edit.ammoRegenDelaySeconds = v);
		floatField(weapon, eb, "ammo_regen", edit.ammoRegenPerSecond, def.ammoRegenPerSecond, 1f, 1000f, v -> edit.ammoRegenPerSecond = v);
		floatField(weapon, eb, "overheat_regen", edit.overheatRegenPerSecond, def.overheatRegenPerSecond, 1f, 1000f, v -> edit.overheatRegenPerSecond = v);
		doubleField(weapon, eb, "aim_spread", edit.aimSpreadMultiplier, def.aimSpreadMultiplier, 0.0, 1.0, v -> edit.aimSpreadMultiplier = v);
		floatField(weapon, eb, "aim_zoom", edit.aimZoom, def.aimZoom, 0.3f, 1f, v -> edit.aimZoom = v);
		floatField(weapon, eb, "headshot_multiplier", edit.headshotMultiplier, def.headshotMultiplier, 1f, 10f, v -> edit.headshotMultiplier = v);
		floatField(weapon, eb, "charge_radius_1", edit.chargeBlastRadius1, def.chargeBlastRadius1, 0.5f, 24f, v -> edit.chargeBlastRadius1 = v);
		floatField(weapon, eb, "charge_radius_2", edit.chargeBlastRadius2, def.chargeBlastRadius2, 0.5f, 24f, v -> edit.chargeBlastRadius2 = v);
		floatField(weapon, eb, "charge_radius_3", edit.chargeBlastRadius3, def.chargeBlastRadius3, 0.5f, 24f, v -> edit.chargeBlastRadius3 = v);
		floatField(weapon, eb, "charge_blast_damage", edit.chargeBlastDamage, def.chargeBlastDamage, 0f, 1000f, v -> edit.chargeBlastDamage = v);

		// ---- Energy & abilities ---------------------------------------------------
		ConfigCategory abilities = builder.getOrCreateCategory(Component.translatable("config.jessemod.category.abilities"));
		floatField(abilities, eb, "energy_regen_delay", edit.energyRegenDelaySeconds, def.energyRegenDelaySeconds, 0f, 30f, v -> edit.energyRegenDelaySeconds = v);
		floatField(abilities, eb, "energy_regen", edit.energyRegenPerSecond, def.energyRegenPerSecond, 0f, 1000f, v -> edit.energyRegenPerSecond = v);

		floatField(abilities, eb, "launch_cost", edit.launchCost, def.launchCost, 0f, PowerConfig.MAX_ENERGY, v -> edit.launchCost = v);
		floatField(abilities, eb, "launch_block_damage", edit.launchBlockDamage, def.launchBlockDamage, 0f, 1000f, v -> edit.launchBlockDamage = v);
		floatField(abilities, eb, "launch_body_damage", edit.launchBodyDamage, def.launchBodyDamage, 0f, 1000f, v -> edit.launchBodyDamage = v);
		floatField(abilities, eb, "launch_dense_damage", edit.launchDenseDamage, def.launchDenseDamage, 0f, 1000f, v -> edit.launchDenseDamage = v);
		floatField(abilities, eb, "launch_arrow_damage", edit.launchArrowDamage, def.launchArrowDamage, 0f, 1000f, v -> edit.launchArrowDamage = v);
		doubleField(abilities, eb, "launch_collateral_range", edit.launchCollateralRange, def.launchCollateralRange, 0.0, 16.0, v -> edit.launchCollateralRange = v);
		floatField(abilities, eb, "launch_collateral_percent", edit.launchCollateralPercent, def.launchCollateralPercent, 0f, 100f, v -> edit.launchCollateralPercent = v);
		abilities.addEntry(eb.startIntSlider(Component.translatable("config.jessemod.launch_max_held"), edit.launchMaxHeld, 1, 3)
				.setDefaultValue(def.launchMaxHeld).setTooltip(Component.translatable("config.jessemod.launch_max_held.tooltip"))
				.setSaveConsumer(v -> edit.launchMaxHeld = v).build());
		floatField(abilities, eb, "launch_pickup_health", edit.launchPickupHealthPercent, def.launchPickupHealthPercent, 0f, 100f, v -> edit.launchPickupHealthPercent = v);
		doubleField(abilities, eb, "launch_range", edit.launchGrabRange, def.launchGrabRange, 2.0, 64.0, v -> edit.launchGrabRange = v);

		floatField(abilities, eb, "seize_cost", edit.seizeCost, def.seizeCost, 0f, PowerConfig.MAX_ENERGY, v -> edit.seizeCost = v);
		floatField(abilities, eb, "seize_health", edit.seizeHealthPercent, def.seizeHealthPercent, 0f, 100f, v -> edit.seizeHealthPercent = v);
		abilities.addEntry(eb.startIntField(Component.translatable("config.jessemod.seize_max_allies"), edit.seizeMaxAllies)
				.setDefaultValue(def.seizeMaxAllies).setMin(0).setMax(64)
				.setTooltip(Component.translatable("config.jessemod.seize_max_allies.tooltip"))
				.setSaveConsumer(v -> edit.seizeMaxAllies = v).build());
		doubleField(abilities, eb, "seize_range", edit.seizeRange, def.seizeRange, 2.0, 64.0, v -> edit.seizeRange = v);
		floatField(abilities, eb, "seize_decay", edit.seizeDecayPercentPerSecond, def.seizeDecayPercentPerSecond, 0f, 100f, v -> edit.seizeDecayPercentPerSecond = v);
		floatField(abilities, eb, "seize_combat_timeout", edit.seizeCombatTimeoutSeconds, def.seizeCombatTimeoutSeconds, 0f, 60f, v -> edit.seizeCombatTimeoutSeconds = v);

		floatField(abilities, eb, "evade_cost", edit.evadeCost, def.evadeCost, 0f, PowerConfig.MAX_ENERGY, v -> edit.evadeCost = v);
		doubleField(abilities, eb, "evade_distance", edit.evadeDistance, def.evadeDistance, 1.0, 32.0, v -> edit.evadeDistance = v);
		floatField(abilities, eb, "evade_cooldown", edit.evadeCooldownSeconds, def.evadeCooldownSeconds, 0f, 30f, v -> edit.evadeCooldownSeconds = v);
		floatField(abilities, eb, "parry_window", edit.parryWindowSeconds, def.parryWindowSeconds, 0.05f, 5f, v -> edit.parryWindowSeconds = v);

		// ---- Shield ---------------------------------------------------------------
		ConfigCategory shield = builder.getOrCreateCategory(Component.translatable("config.jessemod.category.shield"));
		floatField(shield, eb, "shield_cost", edit.shieldCost, def.shieldCost, 0f, PowerConfig.MAX_ENERGY, v -> edit.shieldCost = v);
		floatField(shield, eb, "shield_durability", edit.shieldDurability, def.shieldDurability, 1f, 1000f, v -> edit.shieldDurability = v);

		// ---- Levitate -------------------------------------------------------------
		ConfigCategory levitate = builder.getOrCreateCategory(Component.translatable("config.jessemod.category.levitate"));
		doubleField(levitate, eb, "levitate_max_rise", edit.levitateMaxRise, def.levitateMaxRise, 1.0, 64.0, v -> edit.levitateMaxRise = v);
		floatField(levitate, eb, "levitate_hover", edit.levitateHoverSeconds, def.levitateHoverSeconds, 0.05f, 600f, v -> edit.levitateHoverSeconds = v);
		doubleField(levitate, eb, "levitate_slow_fall", edit.levitateSlowFallSpeed, def.levitateSlowFallSpeed, 0.4, 20.0, v -> edit.levitateSlowFallSpeed = v);

		return builder.build();
	}

	private static void floatField(ConfigCategory category, ConfigEntryBuilder eb, String key, float value, float def,
								   float min, float max, Consumer<Float> save) {
		category.addEntry(eb.startFloatField(Component.translatable("config.jessemod." + key), value)
				.setDefaultValue(def).setMin(min).setMax(max)
				.setTooltip(Component.translatable("config.jessemod." + key + ".tooltip"))
				.setSaveConsumer(save).build());
	}

	private static void doubleField(ConfigCategory category, ConfigEntryBuilder eb, String key, double value, double def,
									double min, double max, Consumer<Double> save) {
		category.addEntry(eb.startDoubleField(Component.translatable("config.jessemod." + key), value)
				.setDefaultValue(def).setMin(min).setMax(max)
				.setTooltip(Component.translatable("config.jessemod." + key + ".tooltip"))
				.setSaveConsumer(save).build());
	}
}
