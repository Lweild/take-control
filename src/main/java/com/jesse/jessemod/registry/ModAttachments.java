package com.jesse.jessemod.registry;

import com.jesse.jessemod.JesseMod;
import com.jesse.jessemod.ability.ShieldAbility;
import com.jesse.jessemod.power.PowerState;
import com.jesse.jessemod.skill.SkillData;
import com.jesse.jessemod.soulbound.WeaponBond;
import net.fabricmc.fabric.api.attachment.v1.AttachmentRegistry;
import net.fabricmc.fabric.api.attachment.v1.AttachmentSyncPredicate;
import net.fabricmc.fabric.api.attachment.v1.AttachmentType;
import net.minecraft.core.UUIDUtil;

import java.util.UUID;

public final class ModAttachments {
	private ModAttachments() {}

	/** Per-player ammo/energy/ability state. Server-only and not saved. */
	public static final AttachmentType<PowerState> POWER_STATE = AttachmentRegistry.create(JesseMod.id("power_state"));

	/**
	 * On a seized mob: the UUID of the player it now fights for. Saved with the
	 * mob, and synced to every client so they can skip allies when picking targets.
	 */
	public static final AttachmentType<UUID> SEIZED_BY = AttachmentRegistry.<UUID>builder()
			.persistent(UUIDUtil.CODEC)
			.syncWith(UUIDUtil.STREAM_CODEC, AttachmentSyncPredicate.all())
			.buildAndRegister(JesseMod.id("seized_by"));

	/**
	 * On a player: the Shield's durability left and what it started at (absent = no shield). Not
	 * saved, and synced to every client so they can draw the bubble; the owner's HUD shows it on the XP bar.
	 */
	public static final AttachmentType<ShieldAbility.Charge> SHIELD = AttachmentRegistry.<ShieldAbility.Charge>builder()
			.syncWith(ShieldAbility.Charge.STREAM_CODEC, AttachmentSyncPredicate.all())
			.buildAndRegister(JesseMod.id("shield"));

	/**
	 * On a player: their skill tree, node levels and unspent ability points (absent = nothing yet:
	 * the starting kit only). Saved, kept on death, and synced to that player only (see
	 * {@link com.jesse.jessemod.skill.SkillTree}).
	 */
	public static final AttachmentType<SkillData> SKILLS = AttachmentRegistry.<SkillData>builder()
			.persistent(SkillData.CODEC)
			.copyOnDeath()
			.syncWith(SkillData.STREAM_CODEC, AttachmentSyncPredicate.targetOnly())
			.buildAndRegister(JesseMod.id("skills"));

	/**
	 * On a player: their soulbound weapon's generation, its last form, and weapons set aside at
	 * death (see {@link com.jesse.jessemod.soulbound.Soulbound}). Saved and kept on death; server only.
	 */
	public static final AttachmentType<WeaponBond> WEAPON_BOND = AttachmentRegistry.<WeaponBond>builder()
			.persistent(WeaponBond.CODEC)
			.copyOnDeath()
			.buildAndRegister(JesseMod.id("weapon_bond"));

	public static void init() {}
}
