package com.jesse.jessemod.skill;

import com.jesse.jessemod.power.PowerConfig;
import com.jesse.jessemod.power.WeaponForm;
import com.jesse.jessemod.registry.ModAttachments;
import net.minecraft.world.entity.player.Player;

/**
 * Every number of the skill tree, and the per-player values gameplay reads from it. All of it
 * works on both sides: a player's {@link SkillData} is synced to their own client, so the HUD and
 * client-side prediction see the same values the server uses.
 * <p>
 * Percent bonuses all add up (e.g. Core speed 60% + mastery 20% = +80%), and multiply the base
 * values from {@link PowerConfig} / {@link WeaponForm}, which stay player-tunable in the config.
 * Tables are indexed by level - 1. Creative players count as having the whole tree maxed.
 */
public final class SkillTree {
	private SkillTree() {}

	// ---- Core -------------------------------------------------------------------
	public static final float[] SPEED_BONUS = {0.20f, 0.40f, 0.60f};
	public static final float[] MAX_ENERGY_BONUS = {0.25f, 0.50f, 0.75f};
	public static final float[] ENERGY_REGEN_BONUS = {0.15f, 0.30f, 0.45f};
	public static final int[] HEALTH_BONUS_HEARTS = {3, 6, 10};
	public static final float MASTERY_SPEED_BONUS = 0.20f;
	public static final float MASTERY_MAX_ENERGY_BONUS = 0.25f;
	public static final float MASTERY_ENERGY_REGEN_BONUS = 0.15f;
	/** Food for killing a hostile mob: one shank of the hunger bar... */
	public static final int MASTERY_KILL_FOOD = 2;
	/** ...plus saturation (vanilla's formula: food x this x 2 = 2 saturation). */
	public static final float MASTERY_KILL_SATURATION = 0.5f;

	// ---- Defensive ----------------------------------------------------------------
	public static final double[] EVADE_DISTANCE = {4.0, 7.0, 10.0};
	public static final float[] EVADE_COST_DISCOUNT = {0.10f, 0.20f, 0.30f};
	/** Share of max ammo given back by each Evade or parry. */
	public static final float[] EVADE_AMMO_BACK = {0.03f, 0.06f, 0.10f};
	public static final float[] PROJECTILE_SLOW = {0.20f, 0.40f, 0.60f};
	public static final float[] SHIELD_DURABILITY = {25f, 35f, 45f};

	// ---- Weapon -----------------------------------------------------------------
	/** Weapon forms level: 1 = Shatter, 2 = Spin, 3 = Pierce and Charge. */
	public static final float[] MAX_AMMO_BONUS = {0.20f, 0.40f, 0.60f};
	public static final float[] WEAPON_DAMAGE_BONUS = {0.25f, 0.50f, 0.75f};
	public static final float[] AMMO_REGEN_BONUS = {0.15f, 0.30f, 0.45f};
	/** Weapon cooling at this level: emptying the magazine no longer overheats the weapon. */
	public static final int NO_OVERHEAT_LEVEL = 3;
	/** Ultimates. Grip: a shot that hits gives its ammo back. */
	public static final int SHATTER_EXTRA_PELLETS = 4;
	public static final double SHATTER_SPREAD_MULTIPLIER = 1.5;
	/**
	 * Spin: four times the magazine (a quarter of the ammo per shot), 2.25x the fire rate
	 * (22.5 shots a second) and 1.2x damage (on top of Weapon Damage, not added to it).
	 */
	public static final float SPIN_AMMO_COST_MULTIPLIER = 0.25f;
	public static final float SPIN_FIRE_RATE_MULTIPLIER = 2.25f;
	public static final float SPIN_DAMAGE_MULTIPLIER = 1.2f;
	/** Pierce: no charge, fires on click, at most once a second, and +100% damage. */
	public static final int PIERCE_FIRE_COOLDOWN = 20;
	public static final float PIERCE_DAMAGE_BONUS = 1.00f;
	/** Charge: blasts are twice as wide, +75% damage. */
	public static final float CHARGE_BLAST_RADIUS_MULTIPLIER = 2f;
	public static final float CHARGE_DAMAGE_BONUS = 0.75f;

	// ---- Offensive ----------------------------------------------------------------
	public static final float[] SEIZE_HEALTH_FRACTION = {0.10f, 0.20f, 0.30f};
	public static final float[] LAUNCH_COST_DISCOUNT = {0.10f, 0.20f, 0.30f};
	/** Extra damage for caught projectiles (on top of the Launch damage bonus). */
	public static final float[] PROJECTILE_DAMAGE_BONUS = {0.15f, 0.30f, 0.45f};
	public static final float[] LAUNCH_DAMAGE_BONUS = {0.40f, 0.60f, 0.80f};

	// ---- Buying points with XP -------------------------------------------------------

	/** One ability point costs the XP it takes to go from level 0 to this level. */
	public static final int XP_LEVELS_PER_POINT = 10;
	/** That cost in XP points: 160 (7 + 9 + ... + 25). Taken off as points, not levels, so it's cheaper in levels the higher you are. */
	public static final int XP_PER_POINT = xpBetween(0, XP_LEVELS_PER_POINT);

	/** XP points to go from {@code level} to the next one (vanilla's formula). */
	public static int xpForLevel(int level) {
		if (level >= 30) return 112 + (level - 30) * 9;
		if (level >= 15) return 37 + (level - 15) * 5;
		return 7 + level * 2;
	}

	private static int xpBetween(int fromLevel, int toLevel) {
		int total = 0;
		for (int level = fromLevel; level < toLevel; level++) total += xpForLevel(level);
		return total;
	}

	/**
	 * All the XP points the player has, from their level and bar. (Vanilla's {@code totalExperience}
	 * isn't kept in step by commands like {@code /xp set ... levels}, so it isn't used.)
	 */
	public static int totalXp(Player player) {
		return xpBetween(0, player.experienceLevel) + Math.round(player.experienceProgress * xpForLevel(player.experienceLevel));
	}

	/** Can the player trade XP for another point now? (Enough XP, and the tree isn't already paid for in full.) */
	public static boolean canBuyPoint(Player player) {
		SkillData data = data(player);
		return data.spent() + data.points() < SkillNode.TOTAL_LEVELS && totalXp(player) >= XP_PER_POINT;
	}

	// ---- Levels -------------------------------------------------------------------

	/** The player's tree (empty if they have none yet). */
	public static SkillData data(Player player) {
		SkillData data = player.getAttached(ModAttachments.SKILLS);
		return data != null ? data : SkillData.EMPTY;
	}

	/** Level of {@code node}; creative players have every node maxed. */
	public static int level(Player player, SkillNode node) {
		return player.isCreative() ? node.maxLevel : data(player).level(node);
	}

	public static boolean has(Player player, SkillNode node) {
		return level(player, node) > 0;
	}

	private static float value(float[] table, int level) {
		return level <= 0 ? 0f : table[Math.min(level, table.length) - 1];
	}

	private static float value(Player player, SkillNode node, float[] table) {
		return value(table, level(player, node));
	}

	private static float mastery(Player player, SkillNode mastery, float bonus) {
		return has(player, mastery) ? bonus : 0f;
	}

	// ---- Core ---------------------------------------------------------------------

	/** Extra movement speed, as a fraction (0.8 = 80% faster). */
	public static float speedBonus(Player player) {
		return value(player, SkillNode.CORE_SPEED, SPEED_BONUS) + mastery(player, SkillNode.CORE_MASTERY, MASTERY_SPEED_BONUS);
	}

	public static float maxEnergy(Player player) {
		float bonus = value(player, SkillNode.CORE_ENERGY, MAX_ENERGY_BONUS) + mastery(player, SkillNode.CORE_MASTERY, MASTERY_MAX_ENERGY_BONUS);
		return PowerConfig.MAX_ENERGY * (1f + bonus);
	}

	public static float energyRegenPerTick(Player player) {
		float bonus = value(player, SkillNode.CORE_ENERGY_REGEN, ENERGY_REGEN_BONUS)
				+ mastery(player, SkillNode.CORE_MASTERY, MASTERY_ENERGY_REGEN_BONUS);
		return PowerConfig.ENERGY_REGEN_PER_TICK * (1f + bonus);
	}

	/** Extra max health in health points (2 per heart). */
	public static float bonusHealth(Player player) {
		int level = level(player, SkillNode.CORE_HEALTH);
		return level <= 0 ? 0f : HEALTH_BONUS_HEARTS[Math.min(level, HEALTH_BONUS_HEARTS.length) - 1] * 2f;
	}

	// ---- Defensive ----------------------------------------------------------------

	/** Dash length in blocks (0 while Evade is locked). */
	public static double evadeDistance(Player player) {
		int level = level(player, SkillNode.EVADE);
		return level <= 0 ? 0.0 : EVADE_DISTANCE[Math.min(level, EVADE_DISTANCE.length) - 1];
	}

	/** Energy for a dash (a parry costs half of it up front, half when it blocks). */
	public static float evadeCost(Player player) {
		return PowerConfig.EVADE_COST * (1f - value(player, SkillNode.EVADE_MASTERY, EVADE_COST_DISCOUNT));
	}

	/** Ammo given back by each Evade or parry. */
	public static float evadeAmmoBack(Player player) {
		return maxAmmo(player) * value(player, SkillNode.EVADE_MASTERY, EVADE_AMMO_BACK);
	}

	/** How much slower projectiles flying at the player get (0.6 = 60% slower). */
	public static float projectileSlow(Player player) {
		return value(player, SkillNode.PROJECTILE_SLOW, PROJECTILE_SLOW);
	}

	/** Durability of a freshly raised shield. */
	public static float shieldDurability(Player player) {
		return value(player, SkillNode.SHIELD, SHIELD_DURABILITY);
	}

	// ---- Weapon -------------------------------------------------------------------

	public static float maxAmmo(Player player) {
		return PowerConfig.MAX_AMMO * (1f + value(player, SkillNode.WEAPON_AMMO, MAX_AMMO_BONUS));
	}

	public static float ammoRegenMultiplier(Player player) {
		return 1f + value(player, SkillNode.WEAPON_COOLING, AMMO_REGEN_BONUS);
	}

	/** False once Weapon cooling is maxed: an empty magazine just refills, no lock-out. */
	public static boolean overheats(Player player) {
		return level(player, SkillNode.WEAPON_COOLING) < NO_OVERHEAT_LEVEL;
	}

	public static boolean hasUltimate(Player player) {
		return has(player, SkillNode.WEAPON_ULTIMATE);
	}

	/** Damage multiplier for every hit of {@code form} (pellets, rounds and blasts). */
	public static float weaponDamageMultiplier(Player player, WeaponForm form) {
		float bonus = value(player, SkillNode.WEAPON_DAMAGE, WEAPON_DAMAGE_BONUS);
		if (form == WeaponForm.CHARGE && hasUltimate(player)) bonus += CHARGE_DAMAGE_BONUS;
		if (form == WeaponForm.PIERCE && hasUltimate(player)) bonus += PIERCE_DAMAGE_BONUS;
		float multiplier = 1f + bonus;
		if (form == WeaponForm.SPIN && hasUltimate(player)) multiplier *= SPIN_DAMAGE_MULTIPLIER;
		return multiplier;
	}

	public static float ammoCost(Player player, WeaponForm form) {
		return form == WeaponForm.SPIN && hasUltimate(player) ? form.ammoCost * SPIN_AMMO_COST_MULTIPLIER : form.ammoCost;
	}

	/** With its ultimate, Pierce fires on click like Grip instead of charging. */
	public static WeaponForm.FireMode fireMode(Player player, WeaponForm form) {
		return form == WeaponForm.PIERCE && hasUltimate(player) ? WeaponForm.FireMode.SEMI : form.mode;
	}

	/** Ticks between shots for SEMI / AUTO fire (see {@link #fireMode}). */
	public static int fireCooldown(Player player, WeaponForm form) {
		if (form == WeaponForm.PIERCE && hasUltimate(player)) return PIERCE_FIRE_COOLDOWN;
		return form.cooldown;
	}

	/**
	 * Shots fired each time the cooldown comes round, on average. Spin's base rate is already one
	 * shot every 2 ticks, and a tick is the finest step there is, so its mastery fires several at
	 * once instead; a fraction carries over (2.25 = 2, 2, 2, 3...), see {@code PowerState.shotCredit}.
	 */
	public static float shotsPerFire(Player player, WeaponForm form) {
		return form == WeaponForm.SPIN && hasUltimate(player) ? SPIN_FIRE_RATE_MULTIPLIER : 1;
	}

	public static int pellets(Player player, WeaponForm form) {
		return form == WeaponForm.SHATTER && hasUltimate(player) ? form.pellets + SHATTER_EXTRA_PELLETS : form.pellets;
	}

	public static double spread(Player player, WeaponForm form) {
		return form == WeaponForm.SHATTER && hasUltimate(player) ? form.spread * SHATTER_SPREAD_MULTIPLIER : form.spread;
	}

	public static float chargeBlastRadiusMultiplier(Player player) {
		return hasUltimate(player) ? CHARGE_BLAST_RADIUS_MULTIPLIER : 1f;
	}

	// ---- Offensive ------------------------------------------------------------------

	/** An enemy at or below this share of its max health can be seized (0 while Seize is locked). */
	public static float seizeHealthFraction(Player player) {
		return value(player, SkillNode.SEIZE, SEIZE_HEALTH_FRACTION);
	}

	/** Energy per Launch object (also what Cancel Launch refunds). */
	public static float launchCost(Player player) {
		return PowerConfig.LAUNCH_COST * (1f - value(player, SkillNode.LAUNCH_EFFICIENCY, LAUNCH_COST_DISCOUNT));
	}

	/** Damage multiplier for a thrown object; caught projectiles get their own bonus on top. */
	public static float launchDamageMultiplier(Player player, boolean projectile) {
		float bonus = value(player, SkillNode.LAUNCH_POWER, LAUNCH_DAMAGE_BONUS);
		if (projectile) bonus += value(player, SkillNode.LAUNCH_PROJECTILES, PROJECTILE_DAMAGE_BONUS);
		return 1f + bonus;
	}
}
