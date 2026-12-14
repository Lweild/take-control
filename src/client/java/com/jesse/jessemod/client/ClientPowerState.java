package com.jesse.jessemod.client;

import com.jesse.jessemod.network.ModPayloads;
import com.jesse.jessemod.power.PowerConfig;
import net.minecraft.client.player.LocalPlayer;

/** The client's copy of the local player's power state, as last sent by the server. */
public final class ClientPowerState {
	private ClientPowerState() {}

	public static float ammo = PowerConfig.MAX_AMMO;
	public static float energy = PowerConfig.MAX_ENERGY;
	public static boolean overheated;
	/** How many Launch objects (blocks / bodies) are currently held. */
	public static int heldCount;
	private static int parryRemaining;
	private static int parryDuration;
	public static boolean parryLanded;

	public static void applyParry(ModPayloads.ParryWindow window) {
		if (window.remaining() <= 0) {
			clearParry();
			return;
		}
		if (parryDuration == 0 || !window.landed()) {
			// Transfers report the remaining ticks, including a possible first block.
			// Never treat a partial resync as the original length of the parry.
			parryRemaining = window.remaining();
			parryDuration = Math.max(window.remaining(), PowerConfig.PARRY_WINDOW_TICKS);
		} else {
			// A delayed block notification must never extend or reopen a finished window.
			parryRemaining = Math.min(parryRemaining, window.remaining());
		}
		parryLanded = window.landed();
	}

	/** The client keeps ticking while the destination chunk is loading and its player is not. */
	static void tickParry(boolean paused) {
		if (!paused && parryRemaining > 0) parryRemaining--;
	}

	/** Fraction of the accepted window left. A blocked hit changes colour without restarting the arc. */
	public static float parryFraction(LocalPlayer player, float partialTick) {
		if (parryDuration <= 0 || !player.isAlive()) return 0;
		return Math.clamp((parryRemaining - partialTick) / parryDuration, 0f, 1f);
	}

	public static void clearParry() {
		parryRemaining = parryDuration = 0;
		parryLanded = false;
	}

	public static void apply(ModPayloads.PowerSync sync) {
		ammo = sync.ammo();
		energy = sync.energy();
		overheated = sync.overheated();
		heldCount = sync.heldCount();
	}

	public static boolean isHoldingBlock() {
		return heldCount > 0;
	}

	public static void reset() {
		ammo = PowerConfig.MAX_AMMO;
		energy = PowerConfig.MAX_ENERGY;
		overheated = false;
		heldCount = 0;
		clearParry();
	}
}
