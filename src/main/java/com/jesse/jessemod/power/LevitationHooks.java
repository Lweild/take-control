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

	/** Is this entity the local, client-side player and currently levitating? */
	public static boolean isLocalLevitating(Entity entity) {
		return localPlayerLevitating
				&& entity instanceof Player player
				&& player.level().isClientSide()
				&& player.isLocalPlayer()
				&& !player.getAbilities().flying;
	}
}
