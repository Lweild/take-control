package com.jesse.jessemod.power;

import com.jesse.jessemod.skill.SkillNode;
import net.minecraft.network.chat.Component;
import net.minecraft.util.StringRepresentable;

/**
 * Everything a player has to unlock before they can use it, and the skill tree node (and level)
 * that unlocks it. A new player starts with only the Grip form and basic Launch (blocks from the
 * world, one held at a time); see {@link Unlocks}.
 */
public enum Unlock implements StringRepresentable {
	FORM_SHATTER("form_shatter", SkillNode.WEAPON_FORMS, 1),
	FORM_SPIN("form_spin", SkillNode.WEAPON_FORMS, 2),
	FORM_PIERCE("form_pierce", SkillNode.WEAPON_FORMS, 3),
	FORM_CHARGE("form_charge", SkillNode.WEAPON_FORMS, 3),
	/** Catch projectiles (arrows, fireballs...) with Launch. */
	LAUNCH_PROJECTILES("launch_projectiles", SkillNode.LAUNCH_PROJECTILES, 1),
	/** Pick up the body of a weakened mob with Launch. */
	LAUNCH_BODIES("launch_bodies", SkillNode.LAUNCH_MASTERY, 1),
	/** Sneak + Launch: take a block from the offhand / hotbar. */
	LAUNCH_INVENTORY("launch_inventory", SkillNode.LAUNCH_POWER, 1),
	/** Hold up to 3 Launch objects (1 without it). */
	LAUNCH_HOLD_3("launch_hold_3", SkillNode.LAUNCH_MASTERY, 1),
	EVADE("evade", SkillNode.EVADE, 1),
	/** Sneak + Evade. */
	PARRY("parry", SkillNode.DEFENSIVE_MASTERY, 1),
	SEIZE("seize", SkillNode.SEIZE, 1),
	SHIELD("shield", SkillNode.SHIELD, 1),
	LEVITATE("levitate", SkillNode.DEFENSIVE_MASTERY, 1);

	private final String id;
	/** The skill tree node that unlocks this... */
	public final SkillNode node;
	/** ...at this level. */
	public final int level;

	Unlock(String id, SkillNode node, int level) {
		this.id = id;
		this.node = node;
		this.level = level;
	}

	/** The unlock a weapon form needs, or null for Grip (always available). */
	public static Unlock forForm(WeaponForm form) {
		return switch (form) {
			case GRIP -> null;
			case SHATTER -> FORM_SHATTER;
			case SPIN -> FORM_SPIN;
			case PIERCE -> FORM_PIERCE;
			case CHARGE -> FORM_CHARGE;
		};
	}

	public Component displayName() {
		return Component.translatable("unlock.jessemod." + id);
	}

	@Override
	public String getSerializedName() {
		return id;
	}
}
