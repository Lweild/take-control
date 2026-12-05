package com.jesse.jessemod.skill;

import net.minecraft.network.chat.Component;

/**
 * The four branches of the skill tree, in clockwise order from the top of the screen:
 * Core (up), Defensive (right), Weapon (down), Offensive (left).
 */
public enum SkillBranch {
	CORE("core", 0xFF7FE7FF),
	DEFENSIVE("defensive", 0xFF8FE88F),
	WEAPON("weapon", 0xFFFFB347),
	OFFENSIVE("offensive", 0xFFFF6A5A);

	private final String id;
	/** ARGB colour of the branch on the skill tree screen. */
	public final int color;

	SkillBranch(String id, int color) {
		this.id = id;
		this.color = color;
	}

	public String id() {
		return id;
	}

	public Component displayName() {
		return Component.translatable("skill_branch.jessemod." + id);
	}
}
