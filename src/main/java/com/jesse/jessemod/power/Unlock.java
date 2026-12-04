package com.jesse.jessemod.power;

import net.minecraft.network.chat.Component;
import net.minecraft.util.StringRepresentable;

/**
 * Everything a player has to unlock before they can use it. A new player starts with only the
 * Grip form and basic Launch (blocks from the world, one held at a time); see {@link Unlocks}.
 * <p>
 * This is only the lock layer: what can be locked. Costs, prerequisites and how points are
 * earned belong to the skill tree, which isn't designed yet.
 */
public enum Unlock implements StringRepresentable {
	FORM_SHATTER("form_shatter"),
	FORM_SPIN("form_spin"),
	FORM_PIERCE("form_pierce"),
	FORM_CHARGE("form_charge"),
	/** Pick up arrows with Launch. */
	LAUNCH_ARROWS("launch_arrows"),
	/** Pick up the body of a weakened mob with Launch. */
	LAUNCH_BODIES("launch_bodies"),
	/** Sneak + Launch: take a block from the offhand / hotbar. */
	LAUNCH_INVENTORY("launch_inventory"),
	/** Hold 2 Launch objects (3 needs {@link #LAUNCH_HOLD_3} as well). */
	LAUNCH_HOLD_2("launch_hold_2"),
	LAUNCH_HOLD_3("launch_hold_3"),
	EVADE("evade"),
	/** Sneak + Evade. */
	PARRY("parry"),
	SEIZE("seize"),
	SHIELD("shield"),
	LEVITATE("levitate");

	private final String id;

	Unlock(String id) {
		this.id = id;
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

	/** Null for an unknown id (e.g. from a save made by a newer version). */
	public static Unlock byId(String id) {
		for (Unlock u : values()) {
			if (u.id.equals(id)) return u;
		}
		return null;
	}

	public Component displayName() {
		return Component.translatable("unlock.jessemod." + id);
	}

	@Override
	public String getSerializedName() {
		return id;
	}
}
