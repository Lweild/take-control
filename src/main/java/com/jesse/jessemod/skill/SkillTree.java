package com.jesse.jessemod.skill;

import com.jesse.jessemod.power.PowerConfig;
import com.jesse.jessemod.power.WeaponForm;
import com.jesse.jessemod.registry.ModAttachments;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.player.Player;

/**
 * Every number of the skill tree, and the per-player values gameplay reads from it. All of it
 * works on both sides: a player's {@link SkillData} is synced to their own client, so the HUD and
 * client-side prediction see the same values the server uses.
 * <p>
 * Stat bonuses add up (e.g. Core speed 60% + mastery 20% = +80%) before multiplying the base
 * values from {@link PowerConfig} / {@link WeaponForm}. Spin and headshot multipliers apply on top.
 * Tables are indexed by level - 1. Creative players count as having the whole tree maxed.
 * Mastery (see {@link #masteryCap}) builds on a node's maximum level once the tree is maxed.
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
	/**
	 * Defensive Mastery's mastery: each point adds this share of the base Ground Slam reach
	 * ({@link PowerConfig#SLAM_AIM_RANGE}) and of the base blast radius ({@link PowerConfig#SLAM_RADIUS}),
	 * up to {@link #SLAM_MASTERY_CAP} points (+100%: 48 -> 96 blocks, 4 -> 8 blocks with the defaults).
	 */
	public static final double SLAM_MASTERY_STEP = 0.02;
	public static final int SLAM_MASTERY_CAP = 50;

	// ---- Weapon -----------------------------------------------------------------
	/** Weapon forms level: 1 = Shatter, 2 = Spin, 3 = Pierce and Charge. */
	public static final float[] MAX_AMMO_BONUS = {0.20f, 0.40f, 0.60f};
	public static final float[] WEAPON_DAMAGE_BONUS = {0.25f, 0.50f, 0.75f};
	public static final float[] AMMO_REGEN_BONUS = {0.15f, 0.30f, 0.45f};
	/** Weapon cooling at this level: emptying the magazine no longer overheats the weapon. */
	public static final int NO_OVERHEAT_LEVEL = 3;
	/** Grip mastery searches this far from each impact for the next target. */
	public static final double GRIP_BOUNCE_RANGE = 10.0;
	private static final float GRIP_MAX_BOUNCE_CHANCE = 2.5f;
	private static final float GRIP_MAX_INITIAL_HIT_DAMAGE_BONUS = 0.50f;
	public static final int SHATTER_EXTRA_PELLETS = 4;
	private static final int SHATTER_MAX_EXTRA_PELLETS = 6;
	public static final double SHATTER_SPREAD_MULTIPLIER = 1.5;
	/**
	 * Spin keeps the 2.25x firing rate. Mastery scales ammo cost from 1/4 to 1/6
	 * and adds 20% to 100% of base damage.
	 */
	public static final float SPIN_AMMO_COST_MULTIPLIER = 0.25f;
	private static final float SPIN_MIN_AMMO_COST_MULTIPLIER = 1f / 6f;
	public static final float SPIN_FIRE_RATE_MULTIPLIER = 2.25f;
	private static final float SPIN_DAMAGE_BONUS = 0.20f;
	private static final float SPIN_MAX_DAMAGE_BONUS = 1.00f;
	/** Pierce: no charge, fires on click, at most once a second, and +100% damage. */
	public static final int PIERCE_FIRE_COOLDOWN = 20;
	public static final float PIERCE_DAMAGE_BONUS = 1.00f;
	public static final double PIERCE_LONG_RANGE = 30.0;
	private static final float PIERCE_MAX_HEADSHOT_DAMAGE_BONUS = 1.50f;
	/** Charge: blasts are twice as wide, +75% to +150% damage. */
	public static final float CHARGE_BLAST_RADIUS_MULTIPLIER = 2f;
	public static final float CHARGE_DAMAGE_BONUS = 0.75f;
	private static final float CHARGE_MAX_DAMAGE_BONUS = 1.50f;

	// ---- Offensive ----------------------------------------------------------------
	public static final float[] SEIZE_HEALTH_FRACTION = {0.10f, 0.20f, 0.30f};
	public static final float[] LAUNCH_COST_DISCOUNT = {0.10f, 0.20f, 0.30f};
	/** Extra damage for caught projectiles (on top of the Launch damage bonus). */
	public static final float[] PROJECTILE_DAMAGE_BONUS = {0.15f, 0.30f, 0.45f};
	public static final float[] LAUNCH_DAMAGE_BONUS = {0.40f, 0.60f, 0.80f};
	/** Extra fraction of max health added to the pickup threshold at full mastery. */
	private static final float LAUNCH_MASTERY_HEALTH_BONUS = 0.25f;

	// ---- Mastery ----------------------------------------------------------------------
	/*
	 * Most stat skills gain one percentage point, heart, block or durability per mastery point.
	 * Branch mastery nodes use their own scaling. A bonus only counts while its skill is maxed.
	 */
	public static final int CORE_MASTERY_CAP = 50;
	public static final int WEAPON_MASTERY_CAP = 100;
	public static final int LAUNCH_MASTERY_CAP = 50;
	/** One mastery point costs this many XP points (not levels). */
	public static final int MASTERY_XP_PER_POINT = 100;
	/**
	 * ...or this many hostile mob kills while mastery is open. A kill counts one per
	 * {@link #MASTERY_KILL_HEALTH} max health of the victim, never less than one (zombie 1, 28 HP 1.4, Wither 15).
	 */
	public static final int MASTERY_KILLS_PER_POINT = 15;
	/** Max health (20 = 10 hearts) worth one kill toward a mastery point. */
	public static final float MASTERY_KILL_HEALTH = 20f;
	/** What one mastery point adds to a percentage bonus. */
	public static final float MASTERY_STEP = 0.01f;
	/** Stasis Field stops here instead of at twice its level 3 value: 100% would freeze projectiles in the air. */
	public static final float PROJECTILE_SLOW_MAX = 0.95f;

	/**
	 * What killing {@code victim} adds toward a mastery point, in tenths of a kill: its max health
	 * (attribute changes count) over {@link #MASTERY_KILL_HEALTH}, never less than one kill.
	 */
	public static int masteryKillTenths(LivingEntity victim) {
		return Math.max(10, Math.round(victim.getMaxHealth() * 10f / MASTERY_KILL_HEALTH));
	}

	/** Kills from tenths for display: "3" when whole, "1.4" otherwise. */
	public static String formatKills(int tenths) {
		return tenths % 10 == 0 ? Integer.toString(tenths / 10) : tenths / 10 + "." + tenths % 10;
	}

	/** Most mastery points {@code node} takes (0 = no mastery). Every value fits in a byte. */
	public static int masteryCap(SkillNode node) {
		return switch (node) {
			case CORE_SPEED -> percentCap(SPEED_BONUS);
			case CORE_ENERGY -> percentCap(MAX_ENERGY_BONUS);
			case CORE_ENERGY_REGEN -> percentCap(ENERGY_REGEN_BONUS);
			case CORE_HEALTH -> lastOf(HEALTH_BONUS_HEARTS); // +1 heart a point
			case CORE_MASTERY -> CORE_MASTERY_CAP;
			case EVADE -> (int) Math.round(lastOf(EVADE_DISTANCE)); // +1 block a point
			case EVADE_MASTERY -> Math.max(percentCap(EVADE_COST_DISCOUNT), percentCap(EVADE_AMMO_BACK));
			case PROJECTILE_SLOW -> Math.round((PROJECTILE_SLOW_MAX - lastOf(PROJECTILE_SLOW)) / MASTERY_STEP);
			case SHIELD -> Math.round(lastOf(SHIELD_DURABILITY)); // +1 durability a point
			case DEFENSIVE_MASTERY -> SLAM_MASTERY_CAP; // +2% Ground Slam reach and radius a point
			case WEAPON_AMMO -> percentCap(MAX_AMMO_BONUS);
			case WEAPON_DAMAGE -> percentCap(WEAPON_DAMAGE_BONUS);
			case WEAPON_COOLING -> percentCap(AMMO_REGEN_BONUS);
			case WEAPON_ULTIMATE -> WEAPON_MASTERY_CAP;
			case SEIZE -> percentCap(SEIZE_HEALTH_FRACTION);
			case LAUNCH_EFFICIENCY -> percentCap(LAUNCH_COST_DISCOUNT);
			case LAUNCH_PROJECTILES -> percentCap(PROJECTILE_DAMAGE_BONUS);
			case LAUNCH_POWER -> percentCap(LAUNCH_DAMAGE_BONUS);
			case LAUNCH_MASTERY -> LAUNCH_MASTERY_CAP;
			case WEAPON_FORMS -> 0;
		};
	}

	/** Every mastery point the tree can take (the cap on a player's mastery points). */
	public static final int TOTAL_MASTERY = computeTotalMastery();

	private static int computeTotalMastery() {
		int total = 0;
		for (SkillNode node : SkillNode.values()) total += masteryCap(node);
		return total;
	}

	private static float lastOf(float[] table) {
		return table[table.length - 1];
	}

	private static int lastOf(int[] table) {
		return table[table.length - 1];
	}

	private static double lastOf(double[] table) {
		return table[table.length - 1];
	}

	/** Points to double a bonus from its level 3 value: as many as it has percent. */
	private static int percentCap(float[] table) {
		return percentPoints(lastOf(table));
	}

	private static int percentPoints(float bonus) {
		return Math.round(bonus / MASTERY_STEP);
	}

	/**
	 * Mastery points in {@code node} that count right now: only while the node is maxed. (Creative
	 * players count as having the tree maxed, but their mastery is what they really put in.)
	 */
	public static int mastery(Player player, SkillNode node) {
		return level(player, node) >= node.maxLevel ? data(player).mastery(node) : 0;
	}

	/** Is mastery open (the whole tree maxed, or creative)? */
	public static boolean masteryOpen(Player player) {
		return player.isCreative() || data(player).isTreeMaxed();
	}

	/**
	 * A percentage bonus with its mastery: {@code base} plus one step per mastery point, but a bonus
	 * never grows past {@code cap} (a skill with several bonuses raises them all; the smaller ones stop first).
	 */
	private static float withMastery(Player player, SkillNode node, float base, float cap) {
		if (base <= 0f) return base;
		return Math.min(base + mastery(player, node) * MASTERY_STEP, cap);
	}

	/** Level bonus of {@code node} plus its mastery, capped at twice the level 3 value. */
	private static float mastered(Player player, SkillNode node, float[] table) {
		return withMastery(player, node, value(player, node, table), 2f * lastOf(table));
	}

	public static boolean canBuyMasteryPoint(Player player) {
		return masteryOpen(player) && !data(player).masteryPointsFull() && totalXp(player) >= MASTERY_XP_PER_POINT;
	}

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

	// ---- Core ---------------------------------------------------------------------

	/** Each Core Mastery bonus rises linearly from its base value to twice that value. */
	public static float coreMasteryBonus(float base, int mastery) {
		return base * (1f + (float) Math.clamp(mastery, 0, CORE_MASTERY_CAP) / CORE_MASTERY_CAP);
	}

	private static float coreMastery(Player player, float bonus) {
		return has(player, SkillNode.CORE_MASTERY) ? coreMasteryBonus(bonus, mastery(player, SkillNode.CORE_MASTERY)) : 0f;
	}

	/** Extra movement speed, as a fraction (0.8 = 80% faster). */
	public static float speedBonus(Player player) {
		return mastered(player, SkillNode.CORE_SPEED, SPEED_BONUS) + coreMastery(player, MASTERY_SPEED_BONUS);
	}

	public static float maxEnergy(Player player) {
		float bonus = mastered(player, SkillNode.CORE_ENERGY, MAX_ENERGY_BONUS) + coreMastery(player, MASTERY_MAX_ENERGY_BONUS);
		return PowerConfig.MAX_ENERGY * (1f + bonus);
	}

	public static float energyRegenPerTick(Player player) {
		float bonus = mastered(player, SkillNode.CORE_ENERGY_REGEN, ENERGY_REGEN_BONUS)
				+ coreMastery(player, MASTERY_ENERGY_REGEN_BONUS);
		return PowerConfig.ENERGY_REGEN_PER_TICK * (1f + bonus);
	}

	/** Extra max health in health points (2 per heart). */
	public static float bonusHealth(Player player) {
		int level = level(player, SkillNode.CORE_HEALTH);
		if (level <= 0) return 0f;
		return (HEALTH_BONUS_HEARTS[Math.min(level, HEALTH_BONUS_HEARTS.length) - 1] + mastery(player, SkillNode.CORE_HEALTH)) * 2f;
	}

	// ---- Defensive ----------------------------------------------------------------

	/** Longest dash in blocks, with the key held all the way (0 while Evade is locked). Mastery adds a block a point. */
	public static double evadeDistance(Player player) {
		int level = level(player, SkillNode.EVADE);
		return level <= 0 ? 0.0 : EVADE_DISTANCE[Math.min(level, EVADE_DISTANCE.length) - 1] + mastery(player, SkillNode.EVADE);
	}

	/** Energy for a dash (a parry costs half of it up front, half when it blocks). */
	public static float evadeCost(Player player) {
		return PowerConfig.EVADE_COST * (1f - mastered(player, SkillNode.EVADE_MASTERY, EVADE_COST_DISCOUNT));
	}

	/** Ammo given back by each Evade or parry. */
	public static float evadeAmmoBack(Player player) {
		return maxAmmo(player) * mastered(player, SkillNode.EVADE_MASTERY, EVADE_AMMO_BACK);
	}

	/** How much slower projectiles flying at the player get (0.6 = 60% slower). */
	public static float projectileSlow(Player player) {
		return withMastery(player, SkillNode.PROJECTILE_SLOW, value(player, SkillNode.PROJECTILE_SLOW, PROJECTILE_SLOW), PROJECTILE_SLOW_MAX);
	}

	/** Ground Slam's base value (reach or radius) raised by Defensive Mastery's mastery. */
	private static double slamMastered(Player player, double base) {
		return base * (1.0 + mastery(player, SkillNode.DEFENSIVE_MASTERY) * SLAM_MASTERY_STEP);
	}

	/** How far away (blocks) a Ground Slam can aim its landing: both the client's dive plan and its ring use it. */
	public static double slamAimRange(Player player) {
		return slamMastered(player, PowerConfig.SLAM_AIM_RANGE);
	}

	/** Ground Slam's blast radius in blocks (the server's blast and the client's landing ring). */
	public static double slamRadius(Player player) {
		return slamMastered(player, PowerConfig.SLAM_RADIUS);
	}

	/** Durability of a freshly raised shield. */
	public static float shieldDurability(Player player) {
		float durability = value(player, SkillNode.SHIELD, SHIELD_DURABILITY);
		return durability <= 0f ? 0f : durability + mastery(player, SkillNode.SHIELD);
	}

	// ---- Weapon -------------------------------------------------------------------

	public static float maxAmmo(Player player) {
		return PowerConfig.MAX_AMMO * (1f + mastered(player, SkillNode.WEAPON_AMMO, MAX_AMMO_BONUS));
	}

	public static float ammoRegenMultiplier(Player player) {
		return 1f + mastered(player, SkillNode.WEAPON_COOLING, AMMO_REGEN_BONUS);
	}

	/** False once Weapon cooling is maxed: an empty magazine just refills, no lock-out. */
	public static boolean overheats(Player player) {
		return level(player, SkillNode.WEAPON_COOLING) < NO_OVERHEAT_LEVEL;
	}

	public static boolean hasUltimate(Player player) {
		return has(player, SkillNode.WEAPON_ULTIMATE);
	}

	private static float weaponMasteryFraction(int rank) {
		return Math.clamp(rank, 0, WEAPON_MASTERY_CAP) / (float) WEAPON_MASTERY_CAP;
	}

	/** A whole unit of chance guarantees one hop; the fractional part is the chance for one more. */
	public static float gripBounceChance(int rank) {
		return GRIP_MAX_BOUNCE_CHANCE * weaponMasteryFraction(rank);
	}

	public static float gripInitialHitDamageBonus(int rank) {
		return GRIP_MAX_INITIAL_HIT_DAMAGE_BONUS * weaponMasteryFraction(rank);
	}

	public static int shatterExtraPellets(int rank) {
		return SHATTER_EXTRA_PELLETS + (int) ((SHATTER_MAX_EXTRA_PELLETS - SHATTER_EXTRA_PELLETS) * weaponMasteryFraction(rank));
	}

	public static float shatterFireRateMultiplier(int rank) {
		return 1f + weaponMasteryFraction(rank);
	}

	/** Shatter's average ticks per shot before scheduling it on whole ticks. */
	public static double shatterFireInterval(Player player) {
		return WeaponForm.SHATTER.cooldown / (double) shatterFireRateMultiplier(weaponMasteryRank(player));
	}

	public static float spinDamageBonus(int rank) {
		return SPIN_DAMAGE_BONUS + (SPIN_MAX_DAMAGE_BONUS - SPIN_DAMAGE_BONUS) * weaponMasteryFraction(rank);
	}

	public static float spinAmmoCostMultiplier(int rank) {
		return SPIN_AMMO_COST_MULTIPLIER + (SPIN_MIN_AMMO_COST_MULTIPLIER - SPIN_AMMO_COST_MULTIPLIER) * weaponMasteryFraction(rank);
	}

	public static float pierceHeadshotDamageBonus(int rank) {
		return PIERCE_MAX_HEADSHOT_DAMAGE_BONUS * weaponMasteryFraction(rank);
	}

	public static float pierceRangeDamageMultiplier(int rank, double distance) {
		return distance >= PIERCE_LONG_RANGE ? 1f + weaponMasteryFraction(rank) : 1f;
	}

	public static float chargeSpeedMultiplier(int rank) {
		return 1f + weaponMasteryFraction(rank);
	}

	public static float chargeDamageBonus(int rank) {
		return CHARGE_DAMAGE_BONUS + (CHARGE_MAX_DAMAGE_BONUS - CHARGE_DAMAGE_BONUS) * weaponMasteryFraction(rank);
	}

	public static int weaponMasteryRank(Player player) {
		return mastery(player, SkillNode.WEAPON_ULTIMATE);
	}

	/** Damage multiplier shared by every hit of the form, before bonuses specific to the hit. */
	public static float weaponDamageMultiplier(Player player, WeaponForm form) {
		float bonus = mastered(player, SkillNode.WEAPON_DAMAGE, WEAPON_DAMAGE_BONUS);
		if (hasUltimate(player)) {
			bonus += switch (form) {
				case SPIN -> spinDamageBonus(weaponMasteryRank(player));
				case PIERCE -> PIERCE_DAMAGE_BONUS;
				case CHARGE -> chargeDamageBonus(weaponMasteryRank(player));
				default -> 0f;
			};
		}
		return 1f + bonus;
	}

	/** The fraction of base damage added by a headshot. */
	public static float headshotDamageBonus(WeaponForm form, int rank) {
		float bonus = PowerConfig.HEADSHOT_MULTIPLIER - 1f;
		if (form == WeaponForm.PIERCE) bonus += pierceHeadshotDamageBonus(rank);
		return bonus;
	}

	public static float ammoCost(Player player, WeaponForm form) {
		return form == WeaponForm.SPIN && hasUltimate(player) ? form.ammoCost * spinAmmoCostMultiplier(weaponMasteryRank(player)) : form.ammoCost;
	}

	/** With its ultimate, Pierce fires on click like Grip instead of charging. */
	public static WeaponForm.FireMode fireMode(Player player, WeaponForm form) {
		return form == WeaponForm.PIERCE && hasUltimate(player) ? WeaponForm.FireMode.SEMI : form.mode;
	}

	/** Ticks between shots for SEMI / AUTO fire (see {@link #fireMode}). */
	public static int fireCooldown(Player player, WeaponForm form) {
		if (form == WeaponForm.PIERCE && hasUltimate(player)) return PIERCE_FIRE_COOLDOWN;
		if (form == WeaponForm.SHATTER) return (int) Math.round(shatterFireInterval(player));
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
		return form == WeaponForm.SHATTER && hasUltimate(player) ? form.pellets + shatterExtraPellets(weaponMasteryRank(player)) : form.pellets;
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
		return mastered(player, SkillNode.SEIZE, SEIZE_HEALTH_FRACTION);
	}

	/** Energy per Launch object (also what Cancel Launch refunds). */
	public static float launchCost(Player player) {
		return PowerConfig.LAUNCH_COST * (1f - mastered(player, SkillNode.LAUNCH_EFFICIENCY, LAUNCH_COST_DISCOUNT));
	}

	/** Damage multiplier for a thrown object; caught projectiles get their own bonus on top. */
	public static float launchDamageMultiplier(Player player, boolean projectile) {
		float bonus = mastered(player, SkillNode.LAUNCH_POWER, LAUNCH_DAMAGE_BONUS);
		if (projectile) bonus += mastered(player, SkillNode.LAUNCH_PROJECTILES, PROJECTILE_DAMAGE_BONUS);
		return 1f + bonus;
	}

	/** Highest fraction of max health at which Launch can pick up a mob. */
	public static float launchPickupHealthFraction(int masteryPoints) {
		return Math.min(1f, PowerConfig.LAUNCH_MOB_HEALTH_FRACTION
				+ LAUNCH_MASTERY_HEALTH_BONUS * launchMasteryFraction(masteryPoints));
	}

	public static float launchPickupHealthFraction(Player player) {
		return launchPickupHealthFraction(mastery(player, SkillNode.LAUNCH_MASTERY));
	}

	/** Chance that a thrown object deals a second hit to each target it damages. */
	public static float launchDoubleHitChance(int masteryPoints) {
		return launchMasteryFraction(masteryPoints);
	}

	public static float launchDoubleHitChance(Player player) {
		return launchDoubleHitChance(mastery(player, SkillNode.LAUNCH_MASTERY));
	}

	private static float launchMasteryFraction(int masteryPoints) {
		return Math.clamp(masteryPoints, 0, LAUNCH_MASTERY_CAP) / (float) LAUNCH_MASTERY_CAP;
	}
}
