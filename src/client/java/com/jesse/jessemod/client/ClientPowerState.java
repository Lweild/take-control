package com.jesse.jessemod.client;

import com.jesse.jessemod.network.ModPayloads;
import com.jesse.jessemod.power.PowerConfig;

/** The client's copy of the local player's power state, as last sent by the server. */
public final class ClientPowerState {
	private ClientPowerState() {}

	public static float ammo = PowerConfig.MAX_AMMO;
	public static float energy = PowerConfig.MAX_ENERGY;
	public static boolean overheated;
	/** How many Launch objects (blocks / bodies) are currently held. */
	public static int heldCount;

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
	}
}
