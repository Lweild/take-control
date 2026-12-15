package com.jesse.jessemod.power;

import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.player.Player;

/**
 * Bridge between the client (which knows the local player is levitating, from
 * the server's sync packet) and the common movement mixins (which run in
 * shared physics code). Only ever true on a client.
 */
public final class LevitationHooks {
	private LevitationHooks() {}

	public static volatile boolean localPlayerLevitating;
	/** The local player is in a Ground Slam dive: no air control (see {@code PlayerFlyingSpeedMixin}). */
	public static volatile boolean localPlayerSlamming;
	/**
	 * The local player's hover height while in HOVER (NaN otherwise). For a few ticks after a hit,
	 * {@code LivingEntityGravityMixin} sets the vertical speed to exactly what keeps it there, before
	 * the move: the server's knockback packet (or an explosion's) would otherwise bob it.
	 */
	public static volatile double localHoverY = Double.NaN;

	/** Is this entity the local, client-side player and currently levitating? */
	public static boolean isLocalLevitating(Entity entity) {
		return localPlayerLevitating
				&& entity instanceof Player player
				&& player.level().isClientSide()
				&& player.isLocalPlayer()
				&& !player.getAbilities().flying;
	}
}
