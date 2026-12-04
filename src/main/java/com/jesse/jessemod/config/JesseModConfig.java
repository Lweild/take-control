package com.jesse.jessemod.config;

import com.google.gson.Gson;
import com.google.gson.GsonBuilder;
import com.google.gson.JsonParseException;
import com.jesse.jessemod.JesseMod;
import com.jesse.jessemod.power.PowerConfig;
import com.jesse.jessemod.power.WeaponForm;
import net.fabricmc.loader.api.FabricLoader;
import net.minecraft.util.Mth;

import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.LinkedHashMap;
import java.util.Map;

/**
 * Player-tunable values, stored in {@code config/jessemod.json}. Edited in-game via
 * Mod Menu (when Cloth Config is installed) or by hand. {@link #apply()} copies them
 * into {@link PowerConfig} / {@link WeaponForm}, which the gameplay code reads.
 * <p>
 * On a server, the server's values are sent to each joining client so the HUD and
 * client-side prediction match what the server actually does.
 */
public final class JesseModConfig {
	private static final Gson GSON = new GsonBuilder().setPrettyPrinting().create();
	private static final Path FILE = FabricLoader.getInstance().getConfigDir().resolve("jessemod.json");
	/**
	 * The shipped defaults, captured when this class first loads, before any config was
	 * applied (field initializers read PowerConfig, which apply() later overwrites).
	 */
	private static final String DEFAULTS_JSON = GSON.toJson(new JesseModConfig());

	/** The values from this machine's config file (what the settings screen edits). */
	public static JesseModConfig local = defaults();

	public static final class FormStats {
		public float ammoCost;
		public float damage;

		public FormStats(float ammoCost, float damage) {
			this.ammoCost = ammoCost;
			this.damage = damage;
		}
	}

	// ---- Service Weapon -------------------------------------------------------
	/** Per form (grip, shatter, spin, pierce, charge): ammo per shot (of 100) and damage per hit/pellet. */
	public Map<String, FormStats> forms = defaultForms();
	public float ammoRegenDelaySeconds = PowerConfig.AMMO_REGEN_DELAY / 20f;
	public float ammoRegenPerSecond = PowerConfig.AMMO_REGEN_PER_TICK * 20f;
	public float overheatRegenPerSecond = PowerConfig.OVERHEAT_REGEN_PER_TICK * 20f;
	public double aimSpreadMultiplier = PowerConfig.AIM_SPREAD_MULTIPLIER;
	public float aimZoom = PowerConfig.AIM_FOV_MULTIPLIER;
	/** Damage multiplier for headshots (Grip, Shatter, Spin, Pierce; not Charge). */
	public float headshotMultiplier = PowerConfig.HEADSHOT_MULTIPLIER;
	/** Charge blast radius (blocks) when the shot fired 1, 2 or 3 rounds. */
	public float chargeBlastRadius1 = PowerConfig.CHARGE_BLAST_RADIUS[0];
	public float chargeBlastRadius2 = PowerConfig.CHARGE_BLAST_RADIUS[1];
	public float chargeBlastRadius3 = PowerConfig.CHARGE_BLAST_RADIUS[2];
	public float chargeBlastDamage = PowerConfig.CHARGE_BLAST_DAMAGE;

	// ---- Energy ---------------------------------------------------------------
	public float energyRegenDelaySeconds = PowerConfig.ENERGY_REGEN_DELAY / 20f;
	public float energyRegenPerSecond = PowerConfig.ENERGY_REGEN_PER_TICK * 20f;

	// ---- Launch ---------------------------------------------------------------
	public float launchCost = PowerConfig.LAUNCH_COST;
	public float launchBlockDamage = PowerConfig.LAUNCH_BASE_DAMAGE;
	public float launchBodyDamage = PowerConfig.LAUNCH_MOB_DAMAGE;
	public float launchDenseDamage = PowerConfig.LAUNCH_DENSE_DAMAGE;
	public float launchArrowDamage = PowerConfig.LAUNCH_ARROW_DAMAGE;
	public double launchCollateralRange = PowerConfig.LAUNCH_COLLATERAL_RANGE;
	public float launchCollateralPercent = PowerConfig.LAUNCH_COLLATERAL_FRACTION * 100f;
	public int launchMaxHeld = PowerConfig.LAUNCH_MAX_HELD;
	public float launchPickupHealthPercent = PowerConfig.LAUNCH_MOB_HEALTH_FRACTION * 100f;
	public double launchGrabRange = PowerConfig.LAUNCH_GRAB_RANGE;

	// ---- Seize ----------------------------------------------------------------
	public float seizeCost = PowerConfig.SEIZE_COST;
	public float seizeHealthPercent = PowerConfig.SEIZE_HEALTH_FRACTION * 100f;
	public int seizeMaxAllies = PowerConfig.SEIZE_MAX_ALLIES;
	public double seizeRange = PowerConfig.SEIZE_RANGE;
	/** Out of combat, % of max health lost per second (0 = never fades). */
	public float seizeDecayPercentPerSecond = PowerConfig.SEIZE_DECAY_PER_SECOND * 100f;
	public float seizeCombatTimeoutSeconds = PowerConfig.SEIZE_COMBAT_TIMEOUT_TICKS / 20f;

	// ---- Evade ----------------------------------------------------------------
	public float evadeCost = PowerConfig.EVADE_COST;
	public double evadeDistance = PowerConfig.EVADE_DISTANCE;
	public float evadeCooldownSeconds = PowerConfig.EVADE_COOLDOWN / 20f;
	public float parryWindowSeconds = PowerConfig.PARRY_WINDOW_TICKS / 20f;

	// ---- Shield ---------------------------------------------------------------
	public float shieldCost = PowerConfig.SHIELD_COST;
	public float shieldDurability = PowerConfig.SHIELD_DURABILITY;

	// ---- Levitate -------------------------------------------------------------
	public double levitateMaxRise = PowerConfig.LEVITATE_MAX_RISE;
	public float levitateHoverSeconds = PowerConfig.LEVITATE_HOVER_TICKS / 20f;
	/** Blocks per second while slowly drifting down. */
	public double levitateSlowFallSpeed = -PowerConfig.LEVITATE_DESCEND_SPEED * 20.0;

	private static Map<String, FormStats> defaultForms() {
		Map<String, FormStats> map = new LinkedHashMap<>();
		for (WeaponForm form : WeaponForm.values()) {
			map.put(form.getSerializedName(), new FormStats(form.defaultAmmoCost, form.defaultDamage));
		}
		return map;
	}

	/** A fresh config with every value at its shipped default. */
	public static JesseModConfig defaults() {
		return GSON.fromJson(DEFAULTS_JSON, JesseModConfig.class);
	}

	// ---- Load / save / apply --------------------------------------------------

	/** Read the file (writing defaults / new keys back), then apply it. */
	public static void loadAndApply() {
		JesseModConfig loaded = null;
		if (Files.exists(FILE)) {
			try {
				loaded = GSON.fromJson(Files.readString(FILE), JesseModConfig.class);
			} catch (IOException | JsonParseException e) {
				JesseMod.LOGGER.warn("Couldn't read {}, using defaults", FILE, e);
			}
		}
		local = loaded != null ? loaded : defaults();
		local.fillMissing();
		local.save();
		local.apply();
	}

	public void save() {
		try {
			Files.createDirectories(FILE.getParent());
			Files.writeString(FILE, GSON.toJson(this));
		} catch (IOException e) {
			JesseMod.LOGGER.warn("Couldn't save {}", FILE, e);
		}
	}

	public String toJson() {
		return GSON.toJson(this);
	}

	/** A deep copy (the settings screen edits one so Cancel leaves the real config untouched). */
	public JesseModConfig copy() {
		JesseModConfig copy = GSON.fromJson(toJson(), JesseModConfig.class);
		copy.fillMissing();
		return copy;
	}

	/** Apply values received from a server (not saved to this machine's file). */
	public static void applyFromServer(String json) {
		try {
			JesseModConfig remote = GSON.fromJson(json, JesseModConfig.class);
			if (remote != null) {
				remote.fillMissing();
				remote.apply();
			}
		} catch (JsonParseException e) {
			JesseMod.LOGGER.warn("Ignoring malformed config from server", e);
		}
	}

	/** Older files or a newer server may lack some forms; fill them from defaults. */
	private void fillMissing() {
		if (forms == null) forms = new LinkedHashMap<>();
		defaultForms().forEach(forms::putIfAbsent);
	}

	/** Copy into the live gameplay values, clamped to sane ranges. */
	public void apply() {
		for (WeaponForm form : WeaponForm.values()) {
			FormStats stats = forms.get(form.getSerializedName());
			form.ammoCost = Mth.clamp(stats.ammoCost, 1f, PowerConfig.MAX_AMMO);
			form.damage = Mth.clamp(stats.damage, 0f, 1000f);
		}
		PowerConfig.AMMO_REGEN_DELAY = ticks(ammoRegenDelaySeconds);
		PowerConfig.AMMO_REGEN_PER_TICK = Math.max(0.05f, ammoRegenPerSecond / 20f);
		PowerConfig.OVERHEAT_REGEN_PER_TICK = Math.max(0.05f, overheatRegenPerSecond / 20f);
		PowerConfig.AIM_SPREAD_MULTIPLIER = Mth.clamp(aimSpreadMultiplier, 0.0, 1.0);
		PowerConfig.AIM_FOV_MULTIPLIER = Mth.clamp(aimZoom, 0.3f, 1.0f);
		PowerConfig.HEADSHOT_MULTIPLIER = Mth.clamp(headshotMultiplier, 1f, 10f);
		PowerConfig.CHARGE_BLAST_RADIUS[0] = Mth.clamp(chargeBlastRadius1, 0.5f, 24f);
		PowerConfig.CHARGE_BLAST_RADIUS[1] = Mth.clamp(chargeBlastRadius2, 0.5f, 24f);
		PowerConfig.CHARGE_BLAST_RADIUS[2] = Mth.clamp(chargeBlastRadius3, 0.5f, 24f);
		PowerConfig.CHARGE_BLAST_DAMAGE = Mth.clamp(chargeBlastDamage, 0f, 1000f);

		PowerConfig.ENERGY_REGEN_DELAY = ticks(energyRegenDelaySeconds);
		PowerConfig.ENERGY_REGEN_PER_TICK = Math.max(0f, energyRegenPerSecond / 20f);

		PowerConfig.LAUNCH_COST = clampCost(launchCost);
		PowerConfig.LAUNCH_BASE_DAMAGE = Math.max(0f, launchBlockDamage);
		PowerConfig.LAUNCH_MOB_DAMAGE = Math.max(0f, launchBodyDamage);
		PowerConfig.LAUNCH_DENSE_DAMAGE = Math.max(0f, launchDenseDamage);
		PowerConfig.LAUNCH_ARROW_DAMAGE = Math.max(0f, launchArrowDamage);
		PowerConfig.LAUNCH_COLLATERAL_RANGE = Mth.clamp(launchCollateralRange, 0.0, 16.0);
		PowerConfig.LAUNCH_COLLATERAL_FRACTION = Mth.clamp(launchCollateralPercent, 0f, 100f) / 100f;
		PowerConfig.LAUNCH_MAX_HELD = Mth.clamp(launchMaxHeld, 1, 3); // three hold positions exist
		PowerConfig.LAUNCH_MOB_HEALTH_FRACTION = Mth.clamp(launchPickupHealthPercent, 0f, 100f) / 100f;
		PowerConfig.LAUNCH_GRAB_RANGE = Mth.clamp(launchGrabRange, 2.0, 64.0);

		PowerConfig.SEIZE_COST = clampCost(seizeCost);
		PowerConfig.SEIZE_HEALTH_FRACTION = Mth.clamp(seizeHealthPercent, 0f, 100f) / 100f;
		PowerConfig.SEIZE_MAX_ALLIES = Mth.clamp(seizeMaxAllies, 0, 64);
		PowerConfig.SEIZE_RANGE = Mth.clamp(seizeRange, 2.0, 64.0);
		PowerConfig.SEIZE_DECAY_PER_SECOND = Mth.clamp(seizeDecayPercentPerSecond, 0f, 100f) / 100f;
		PowerConfig.SEIZE_COMBAT_TIMEOUT_TICKS = ticks(seizeCombatTimeoutSeconds);

		PowerConfig.EVADE_COST = clampCost(evadeCost);
		PowerConfig.EVADE_DISTANCE = Mth.clamp(evadeDistance, 1.0, 32.0);
		PowerConfig.EVADE_COOLDOWN = ticks(evadeCooldownSeconds);
		PowerConfig.PARRY_WINDOW_TICKS = Math.max(1, ticks(parryWindowSeconds));

		PowerConfig.SHIELD_COST = clampCost(shieldCost);
		PowerConfig.SHIELD_DURABILITY = Mth.clamp(shieldDurability, 1f, 1000f);

		PowerConfig.LEVITATE_MAX_RISE = Mth.clamp(levitateMaxRise, 1.0, 64.0);
		PowerConfig.LEVITATE_HOVER_TICKS = Math.max(1, ticks(levitateHoverSeconds));
		PowerConfig.LEVITATE_DESCEND_SPEED = -Mth.clamp(levitateSlowFallSpeed, 0.4, 20.0) / 20.0;
	}

	private static int ticks(float seconds) {
		return Math.round(Mth.clamp(seconds, 0f, 600f) * 20f);
	}

	private static float clampCost(float cost) {
		return Mth.clamp(cost, 0f, PowerConfig.MAX_ENERGY);
	}
}
