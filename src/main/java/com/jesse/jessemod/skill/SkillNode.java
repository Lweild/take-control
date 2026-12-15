package com.jesse.jessemod.skill;

import net.minecraft.network.chat.Component;
import net.minecraft.util.StringRepresentable;

/**
 * Every node of the skill tree. Each branch has the same plus shape around the centre (node 0,
 * always unlocked); 2 and 3 sit beside 4 but hang off 1:
 * <pre>
 *         5
 *         |
 *    2    4    3
 *    |    |    |
 *    +--- 1 ---+
 *         |
 *         0
 * </pre>
 * A node needs its parent at max level: 1 needs nothing, 2 / 3 / 4 need 1, and 5 needs 4 (so
 * 1 and 4, but not 2 or 3). One ability point buys one level. What each level does is in
 * {@link SkillTree}.
 */
public enum SkillNode implements StringRepresentable {
	// ---- Core ----
	/** +20 / 40 / 60% movement speed. */
	CORE_SPEED(SkillBranch.CORE, 1, 3, "core_speed"),
	/** +25 / 50 / 75% max energy. */
	CORE_ENERGY(SkillBranch.CORE, 2, 3, "core_energy"),
	/** +15 / 30 / 45% energy regen. */
	CORE_ENERGY_REGEN(SkillBranch.CORE, 3, 3, "core_energy_regen"),
	/** +3 / 6 / 10 hearts. */
	CORE_HEALTH(SkillBranch.CORE, 4, 3, "core_health"),
	/** Food on hostile kills, +25% max energy, +20% speed, +15% energy regen. */
	CORE_MASTERY(SkillBranch.CORE, 5, 1, "core_mastery"),

	// ---- Defensive ----
	/** Unlocks Evade: up to 4 / 7 / 10 blocks with the key held (a tap goes 4). Mastery: +1 block a point. */
	EVADE(SkillBranch.DEFENSIVE, 1, 3, "evade"),
	/** Evade (and parry) cost -10 / 20 / 30%, and each one gives back 3 / 6 / 10% of max ammo. */
	EVADE_MASTERY(SkillBranch.DEFENSIVE, 2, 3, "evade_mastery"),
	/** Projectiles within 10 blocks of the player (any direction) are 20 / 40 / 60% slower. */
	PROJECTILE_SLOW(SkillBranch.DEFENSIVE, 3, 3, "projectile_slow"),
	/** Unlocks the Shield: 25 / 35 / 45 durability. */
	SHIELD(SkillBranch.DEFENSIVE, 4, 3, "shield"),
	/** Unlocks Levitate and Parry. */
	DEFENSIVE_MASTERY(SkillBranch.DEFENSIVE, 5, 1, "defensive_mastery"),

	// ---- Weapon ----
	/** Unlocks Shatter / Spin / Pierce and Charge. */
	WEAPON_FORMS(SkillBranch.WEAPON, 1, 3, "weapon_forms"),
	/** +20 / 40 / 60% max ammo. */
	WEAPON_AMMO(SkillBranch.WEAPON, 2, 3, "weapon_ammo"),
	/** +25 / 50 / 75% weapon damage. */
	WEAPON_DAMAGE(SkillBranch.WEAPON, 3, 3, "weapon_damage"),
	/** +15 / 30 / 45% ammo regen; level 3 also removes overheating. */
	WEAPON_COOLING(SkillBranch.WEAPON, 4, 3, "weapon_cooling"),
	/** Every form gets its ultimate upgrade. */
	WEAPON_ULTIMATE(SkillBranch.WEAPON, 5, 1, "weapon_ultimate"),

	// ---- Offensive ----
	/** Unlocks Seize: works from 10 / 20 / 30% of the enemy's max health. */
	SEIZE(SkillBranch.OFFENSIVE, 1, 3, "seize"),
	/** Launch costs 10 / 20 / 30% less. */
	LAUNCH_EFFICIENCY(SkillBranch.OFFENSIVE, 2, 3, "launch_efficiency"),
	/** Launch catches projectiles (arrows, fireballs...), which hit 15 / 30 / 45% harder. */
	LAUNCH_PROJECTILES(SkillBranch.OFFENSIVE, 3, 3, "launch_projectiles"),
	/** Launch damage +40 / 60 / 80%; level 1 unlocks launching from the inventory. */
	LAUNCH_POWER(SkillBranch.OFFENSIVE, 4, 3, "launch_power"),
	/** Hold up to 3 Launch objects, and pick up weakened mobs. */
	LAUNCH_MASTERY(SkillBranch.OFFENSIVE, 5, 1, "launch_mastery");

	public final SkillBranch branch;
	/** Position in its branch, 1..5 (see the class comment). */
	public final int index;
	public final int maxLevel;
	private final String id;

	SkillNode(SkillBranch branch, int index, int maxLevel, String id) {
		this.branch = branch;
		this.index = index;
		this.maxLevel = maxLevel;
		this.id = id;
	}

	/** Points needed to max out the whole tree (the cap on a player's points). */
	public static final int TOTAL_LEVELS = computeTotal();

	private static int computeTotal() {
		int total = 0;
		for (SkillNode node : values()) total += node.maxLevel;
		return total;
	}

	/** The node that must be maxed before this one, or null for node 1 (it hangs off the always-unlocked centre). */
	public SkillNode parent() {
		int parentIndex = switch (index) {
			case 2, 3, 4 -> 1;
			case 5 -> 4;
			default -> 0;
		};
		return parentIndex == 0 ? null : get(branch, parentIndex);
	}

	public static SkillNode get(SkillBranch branch, int index) {
		for (SkillNode node : values()) {
			if (node.branch == branch && node.index == index) return node;
		}
		throw new IllegalArgumentException(branch + " has no node " + index);
	}

	/** Null for an unknown id (e.g. from a save made by a newer version, or a typo in a command). */
	public static SkillNode byId(String id) {
		for (SkillNode node : values()) {
			if (node.id.equals(id)) return node;
		}
		return null;
	}

	public Component displayName() {
		return Component.translatable("skill.jessemod." + id);
	}

	@Override
	public String getSerializedName() {
		return id;
	}
}
