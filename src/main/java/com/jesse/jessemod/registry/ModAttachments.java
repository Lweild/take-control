package com.jesse.jessemod.registry;

import com.jesse.jessemod.JesseMod;
import com.jesse.jessemod.power.PowerState;
import com.jesse.jessemod.power.Unlock;
import com.jesse.jessemod.power.Unlocks;
import net.fabricmc.fabric.api.attachment.v1.AttachmentRegistry;
import net.fabricmc.fabric.api.attachment.v1.AttachmentSyncPredicate;
import net.fabricmc.fabric.api.attachment.v1.AttachmentType;
import net.minecraft.core.UUIDUtil;
import net.minecraft.network.codec.ByteBufCodecs;

import java.util.Set;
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
	 * On a player: the Shield's durability left (absent = no shield). Not saved, and synced to
	 * every client so they can draw the bubble; the owner's HUD shows it on the XP bar.
	 */
	public static final AttachmentType<Float> SHIELD = AttachmentRegistry.<Float>builder()
			.syncWith(ByteBufCodecs.FLOAT, AttachmentSyncPredicate.all())
			.buildAndRegister(JesseMod.id("shield"));

	/**
	 * On a player: which abilities and weapon forms they have unlocked (absent = starting kit only).
	 * Saved, kept on death, and synced to that player only (see {@link Unlocks}).
	 */
	public static final AttachmentType<Set<Unlock>> UNLOCKS = AttachmentRegistry.<Set<Unlock>>builder()
			.persistent(Unlocks.CODEC)
			.copyOnDeath()
			.syncWith(Unlocks.STREAM_CODEC, AttachmentSyncPredicate.targetOnly())
			.buildAndRegister(JesseMod.id("unlocks"));

	public static void init() {}
}
