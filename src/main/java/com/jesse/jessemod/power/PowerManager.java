package com.jesse.jessemod.power;

import com.jesse.jessemod.ability.EvadeAbility;
import com.jesse.jessemod.ability.LaunchAbility;
import com.jesse.jessemod.ability.LevitateAbility;
import com.jesse.jessemod.ability.ShieldAbility;
import com.jesse.jessemod.item.WeaponFiring;
import com.jesse.jessemod.network.ModPayloads;
import com.jesse.jessemod.registry.ModAttachments;
import net.fabricmc.fabric.api.networking.v1.ServerPlayNetworking;
import net.minecraft.server.MinecraftServer;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.sounds.SoundSource;

/** Owns ammo/energy bookkeeping and drives every per-tick ability update. */
public final class PowerManager {
	private PowerManager() {}

	public static PowerState get(ServerPlayer player) {
		return player.getAttachedOrCreate(ModAttachments.POWER_STATE, PowerState::new);
	}

	// ---- Energy ---------------------------------------------------------------

	/** Spend energy if the player has enough; plays a "fizzle" and returns false otherwise. */
	public static boolean trySpendEnergy(ServerPlayer player, PowerState state, float cost) {
		if (player.isCreative()) {
			return true;
		}
		if (state.energy < cost) {
			player.level().playSound(null, player.getX(), player.getY(), player.getZ(),
					SoundEvents.DISPENSER_FAIL, SoundSource.PLAYERS, 0.5f, 1.8f);
			return false;
		}
		state.energy -= cost;
		state.energyRegenDelay = PowerConfig.ENERGY_REGEN_DELAY;
		return true;
	}

	// ---- Ammo -----------------------------------------------------------------

	/**
	 * Spend ammo for one shot. The last shot is always allowed even if it costs
	 * more than what's left; hitting zero overheats the weapon, which then must
	 * refill to full before it can fire again.
	 */
	public static boolean trySpendAmmo(ServerPlayer player, PowerState state, float cost) {
		if (state.overheated || state.ammo <= 0f) {
			if (state.dryFireCooldown <= 0) {
				player.level().playSound(null, player.getX(), player.getY(), player.getZ(),
						SoundEvents.DISPENSER_FAIL, SoundSource.PLAYERS, 0.6f, 1.4f);
				state.dryFireCooldown = 8;
			}
			return false;
		}
		if (!player.isCreative()) {
			state.ammo = state.ammo - cost;
			// Snap float crumbs to zero (e.g. 3 Charge rounds of 33.33.. from 100).
			if (state.ammo < 0.01f) state.ammo = 0f;
			if (state.ammo <= 0f) {
				state.overheated = true;
				player.level().playSound(null, player.getX(), player.getY(), player.getZ(),
						SoundEvents.FIRE_EXTINGUISH, SoundSource.PLAYERS, 0.6f, 1.6f);
			}
		}
		state.ammoRegenDelay = state.overheated ? PowerConfig.OVERHEAT_REGEN_DELAY : PowerConfig.AMMO_REGEN_DELAY;
		return true;
	}

	public static boolean canFire(PowerState state) {
		return !state.overheated && state.ammo > 0f;
	}

	// ---- Tick -----------------------------------------------------------------

	public static void tickServer(MinecraftServer server) {
		for (ServerPlayer player : server.getPlayerList().getPlayers()) {
			tickPlayer(player);
		}
	}

	private static void tickPlayer(ServerPlayer player) {
		PowerState state = get(player);

		if (state.dryFireCooldown > 0) state.dryFireCooldown--;
		if (state.evadeCooldown > 0) state.evadeCooldown--;

		regenerateAmmo(state);
		regenerateEnergy(state);

		WeaponFiring.tick(player, state);
		LaunchAbility.tick(player, state);
		LevitateAbility.tick(player, state);
		EvadeAbility.tick(player, state);
		ShieldAbility.tick(player);

		sync(player, state);
	}

	private static void regenerateAmmo(PowerState state) {
		if (state.ammoRegenDelay > 0) {
			state.ammoRegenDelay--;
			return;
		}
		if (state.ammo < PowerConfig.MAX_AMMO) {
			float rate = state.overheated ? PowerConfig.OVERHEAT_REGEN_PER_TICK : PowerConfig.AMMO_REGEN_PER_TICK;
			state.ammo = Math.min(PowerConfig.MAX_AMMO, state.ammo + rate);
		}
		if (state.overheated && state.ammo >= PowerConfig.MAX_AMMO) {
			state.overheated = false;
		}
	}

	private static void regenerateEnergy(PowerState state) {
		if (state.energyRegenDelay > 0) {
			state.energyRegenDelay--;
			return;
		}
		if (state.energy < PowerConfig.MAX_ENERGY) {
			state.energy = Math.min(PowerConfig.MAX_ENERGY, state.energy + PowerConfig.ENERGY_REGEN_PER_TICK);
		}
	}

	private static void sync(ServerPlayer player, PowerState state) {
		// Quantize to half-points so the bar animates smoothly without a packet for every float wobble.
		int ammoQ = Math.round(state.ammo * 2f);
		int energyQ = Math.round(state.energy * 2f);
		if (!state.needsSync(ammoQ, energyQ) || !ServerPlayNetworking.canSend(player, ModPayloads.PowerSync.TYPE)) {
			return;
		}
		ServerPlayNetworking.send(player, new ModPayloads.PowerSync(
				state.ammo, state.energy, state.overheated, state.heldIds.size()));
		state.markSynced(ammoQ, energyQ);
	}
}
