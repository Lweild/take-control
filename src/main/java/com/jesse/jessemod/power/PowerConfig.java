package com.jesse.jessemod.power;

/**
 * Central place for every tuning number, so balancing doesn't mean hunting
 * through ability code. All times are in ticks (20 ticks = 1 second).
 * <p>
 * Non-final fields are player-tunable: {@code JesseModConfig} loads them from
 * {@code config/jessemod.json} (editable in-game via Mod Menu) and, on a server,
 * sends the server's values to each client. Everywhere else, treat them as read-only.
 */
public final class PowerConfig {
	private PowerConfig() {}

	// ---- Service Weapon ammo -------------------------------------------------
	public static final float MAX_AMMO = 100f;
	/** Ticks after the last shot before ammo starts refilling. */
	public static int AMMO_REGEN_DELAY = 24;
	public static float AMMO_REGEN_PER_TICK = 1.6f;
	/** Emptying the magazine "overheats" the weapon: it must refill completely before firing again. */
	public static int OVERHEAT_REGEN_DELAY = 12;
	public static float OVERHEAT_REGEN_PER_TICK = 1.25f;

	// ---- Service Weapon handling ---------------------------------------------
	/** Spread multiplier while aiming (right-click held). */
	public static double AIM_SPREAD_MULTIPLIER = 0.4;
	/** Field-of-view multiplier while aiming (smaller = more zoom). */
	public static float AIM_FOV_MULTIPLIER = 0.8f;
	/** Shatter does full damage up to this distance, then falls off toward {@link #SHATTER_MIN_FALLOFF} at max range. */
	public static double SHATTER_FULL_DAMAGE_RANGE = 4.0;
	public static final float SHATTER_MIN_FALLOFF = 0.2f;
	/** Hitscan forms (Grip, Shatter, Spin, Pierce) deal this much more on a headshot. Charge rounds don't. */
	public static float HEADSHOT_MULTIPLIER = 1.5f;
	/** The head zone starts this far below the eyes, as a share of the mob's height (min 0.2 blocks). */
	public static final double HEAD_ZONE_FRACTION = 0.13;
	/**
	 * Charge rounds: blast radius in blocks by how many rounds the shot fired (1 / 2 / 3).
	 * Every round of a 3-round volley explodes with the 11-block radius.
	 */
	public static final float[] CHARGE_BLAST_RADIUS = {3f, 7f, 11f};
	/** Blast damage per round at the centre; it falls off linearly to a quarter of this at the edge. */
	public static float CHARGE_BLAST_DAMAGE = 24f;

	// ---- Energy (shared by all abilities) ------------------------------------
	public static final float MAX_ENERGY = 100f;
	public static int ENERGY_REGEN_DELAY = 30;
	public static float ENERGY_REGEN_PER_TICK = 0.6f;

	// ---- Launch ---------------------------------------------------------------
	public static float LAUNCH_COST = 30f;
	public static double LAUNCH_GRAB_RANGE = 20.0;
	/** Radius searched for debris when the crosshair isn't on a launchable block. */
	public static final int LAUNCH_SEARCH_RADIUS = 3;
	public static final double LAUNCH_TARGET_RANGE = 40.0;
	/** Half-angle of the aim-assist cone used to pick the glowing target. */
	public static final double LAUNCH_TARGET_CONE_DEG = 12.0;
	public static double LAUNCH_SPEED = 2.4;
	public static float LAUNCH_BASE_DAMAGE = 9f;
	/** Harder blocks hit harder: damage += min(hardness, cap). */
	public static final float LAUNCH_HARDNESS_DAMAGE_CAP = 6f;
	/** Bodies of ordinary mobs. */
	public static float LAUNCH_MOB_DAMAGE = 12f;
	/** Anything in the {@code jessemod:dense_launchables} block or entity tag (obsidian, anvils, iron golems...). */
	public static float LAUNCH_DENSE_DAMAGE = 24f;
	/** A launched arrow: hits harder than ordinary debris and bodies, less than dense objects. */
	public static float LAUNCH_ARROW_DAMAGE = 18f;
	/** Arrows and dense objects carry on through their target and hit mobs up to this far behind it... */
	public static double LAUNCH_COLLATERAL_RANGE = 4.0;
	/** ...for this share of the impact damage. */
	public static float LAUNCH_COLLATERAL_FRACTION = 0.75f;
	/** Launch grabs an arrow (before mobs and blocks) within this angle of the crosshair... */
	public static final double LAUNCH_ARROW_CONE_DEG = 30.0;
	/** ...or within this many blocks of you, in any direction. */
	public static final double LAUNCH_ARROW_NEARBY = 4.0;
	public static final int LAUNCH_MAX_FLIGHT_TICKS = 60;
	/** Only truly unbreakable blocks are off-limits; obsidian (50) and friends can be launched. */
	public static final float LAUNCH_MAX_HARDNESS = 60f;
	/** How many objects can be held at once (first with the Launch key, the rest with right-click). */
	public static int LAUNCH_MAX_HELD = 3;
	/** A mob at or below this fraction of max health can be picked up (it dies and its body is held). */
	public static float LAUNCH_MOB_HEALTH_FRACTION = 0.25f;
	/** Extra targets for multi-object throws are picked from this wider cone. */
	public static final double LAUNCH_MULTI_TARGET_CONE_DEG = 25.0;

	// ---- Seize ----------------------------------------------------------------
	public static float SEIZE_COST = 40f;
	public static double SEIZE_RANGE = 16.0;
	public static int SEIZE_MAX_ALLIES = 3;
	/** Out of combat, a seized mob loses this fraction of its max health per second until it dies (40 s by default). */
	public static float SEIZE_DECAY_PER_SECOND = 0.025f;
	/** A seized mob counts as out of combat once it has no target and hasn't hit or been hit for this many ticks. */
	public static int SEIZE_COMBAT_TIMEOUT_TICKS = 5 * 20;
	/** Outline colour of seized mobs (RGB). */
	public static final int SEIZED_GLOW_COLOR = 0x3D8BFF;

	// ---- Evade ----------------------------------------------------------------
	public static float EVADE_COST = 20f;
	public static int EVADE_COOLDOWN = 14;
	/** Blocks per tick during the dash: 10 blocks takes 4 ticks (a fifth of a second). */
	public static final double EVADE_SPEED = 2.5;
	/** A tap of the Evade key dashes this far (or the player's whole Evade distance, if that's shorter). */
	public static final double EVADE_TAP_DISTANCE = 4.0;
	/** A dash steps up onto anything in its way whose top is less than this far above the feet (even mid-air). */
	public static final double EVADE_STEP_UP = 1.0;
	/** How long a parry blocks hits (0.4 s). */
	public static int PARRY_WINDOW_TICKS = 8;

	// ---- Shield ---------------------------------------------------------------
	/** Energy to raise the shield. Lowering it yourself refunds this times the share of durability left. */
	public static float SHIELD_COST = 30f;
	/** Radius of the bubble around the player's middle (for visuals and hit sparks only). */
	public static final double SHIELD_RADIUS = 1.3;

	// ---- Levitate (free: costs no energy) ---------------------------------------
	/** How far above the activation point you can rise while holding jump. */
	public static double LEVITATE_MAX_RISE = 10.0;
	/** How long you can hover before you start drifting down (10 s). */
	public static int LEVITATE_HOVER_TICKS = 200;
	/** Vertical speed targets, eased toward like the vanilla Levitation effect. */
	public static final double LEVITATE_RISE_SPEED = 0.5;
	public static double LEVITATE_DESCEND_SPEED = -0.3;
	public static final double LEVITATE_EASING = 0.2;
	/** Stronger easing while hovering so you stop where you released jump instead of overshooting. */
	public static final double LEVITATE_HOVER_EASING = 0.5;
	/** Horizontal air acceleration while levitating (vanilla air control is 0.02). */
	public static final float LEVITATE_AIR_SPEED = 0.03f;
	public static final float LEVITATE_AIR_SPEED_SPRINT = 0.042f;
	/** Max ticks between two jump presses to count as a double press. */
	public static final int DOUBLE_JUMP_WINDOW = 7;

	// ---- Ground Slam (dive down from levitation) --------------------------------
	public static final float SLAM_COST = 20f;
	/** Dive speed, blocks per tick (toward the aimed ground, then straight down). */
	public static final double SLAM_SPEED = -2.0;
	/**
	 * The slam dives at the ground under the crosshair if it's within this many blocks (base value:
	 * Defensive Mastery's mastery raises it, see {@code SkillTree.slamAimRange}).
	 */
	public static final double SLAM_AIM_RANGE = 48.0;
	/** Damage is one Charge round's blast (see GroundSlamAbility.centerDamage), over this radius (base, see {@code SkillTree.slamRadius}). */
	public static final double SLAM_RADIUS = 4.0;
	public static final double SLAM_KNOCKBACK = 1.0;
	/**
	 * The player takes no damage at all (bar /kill and the void) through the whole dive and for this
	 * many ticks after it ends, landed or not (see {@code LevitateAbility.allowDamage}).
	 */
	public static final int SLAM_INVULNERABLE_TICKS = 10;
	/** How far below the aimed dive's end the landing is looked for (the client's plan and the server's dive time limit). */
	public static final double SLAM_GROUND_SEARCH = 64.0;
	/**
	 * Spare ticks on top of the longest dive the server allows ({@code GroundSlamAbility.maxDiveTicks}),
	 * for lag. Past that the server ends the dive with no blast, and the immunity with it.
	 */
	public static final int SLAM_LAG_TICKS = 40;
}
