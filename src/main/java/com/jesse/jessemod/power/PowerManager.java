package com.jesse.jessemod.power;

import com.jesse.jessemod.ability.EvadeAbility;
import com.jesse.jessemod.ability.LaunchAbility;
import com.jesse.jessemod.ability.LevitateAbility;
import com.jesse.jessemod.ability.ProjectileSlow;
import com.jesse.jessemod.ability.ShieldAbility;
import com.jesse.jessemod.item.WeaponFiring;
import com.jesse.jessemod.network.ModPayloads;
import com.jesse.jessemod.registry.ModAttachments;
import com.jesse.jessemod.skill.SkillManager;
import com.jesse.jessemod.skill.SkillTree;
import net.fabricmc.fabric.api.networking.v1.ServerPlayNetworking;
import net.minecraft.server.MinecraftServer;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.sounds.SoundSource;

/** Owns ammo/energy bookkeeping and drives every per-tick ability update. */
public final class PowerManager {
	private PowerManager() {}

	public static PowerState get(ServerPlayer player) {
		// Read first: the creating lambda captures the player, a new object on every call (many a tick).
		PowerState state = player.getAttached(ModAttachments.POWER_STATE);
		if (state != null) return state;
		return player.getAttachedOrCreate(ModAttachments.POWER_STATE,
				() -> new PowerState(SkillTree.maxAmmo(player), SkillTree.maxEnergy(player)));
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

	/** Give energy back (a cancelled or stopped power), up to the player's max. */
	public static void refundEnergy(ServerPlayer player, PowerState state, float amount) {
		state.energy = Math.min(SkillTree.maxEnergy(player), state.energy + amount);
	}

	// ---- Ammo -----------------------------------------------------------------

	/**
	 * Spend ammo for one shot. The last shot is always allowed even if it costs
	 * more than what's left; hitting zero overheats the weapon, which then must
	 * refill to full before it can fire again.
	 * <p>
	 * Once the Weapon cooling skill is maxed there's no overheating: a shot just needs enough
	 * ammo for its full cost, and an empty magazine refills at the normal rate.
	 */
	public static boolean trySpendAmmo(ServerPlayer player, PowerState state, float cost) {
		boolean overheats = SkillTree.overheats(player);
		if (state.overheated || state.ammo <= 0f || (!overheats && state.ammo < cost - 0.01f)) {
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
			if (state.ammo <= 0f && overheats) {
				state.overheated = true;
				player.level().playSound(null, player.getX(), player.getY(), player.getZ(),
						SoundEvents.FIRE_EXTINGUISH, SoundSource.PLAYERS, 0.6f, 1.6f);
			}
		}
		state.ammoRegenDelay = state.overheated ? PowerConfig.OVERHEAT_REGEN_DELAY : PowerConfig.AMMO_REGEN_DELAY;
		return true;
	}

	/** Give ammo back (Grip's ultimate, Evade's ammo refund), up to the player's max. Doesn't end an overheat. */
	public static void refundAmmo(ServerPlayer player, PowerState state, float amount) {
		state.ammo = Math.min(SkillTree.maxAmmo(player), state.ammo + amount);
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

		regenerateAmmo(player, state);
		regenerateEnergy(player, state);
		SkillManager.updateAttributes(player);

		WeaponFiring.tick(player, state);
		LaunchAbility.tick(player, state);
		LevitateAbility.tick(player, state);
		EvadeAbility.tick(player, state);
		ShieldAbility.tick(player);
		ProjectileSlow.tick(player);

		sync(player, state);
	}

	private static void regenerateAmmo(ServerPlayer player, PowerState state) {
		float max = SkillTree.maxAmmo(player);
		if (state.ammo > max) state.ammo = max; // the max went down (skill reset)
		if (state.overheated && !SkillTree.overheats(player)) state.overheated = false;
		if (state.ammoRegenDelay > 0) {
			state.ammoRegenDelay--;
			return;
		}
		if (state.ammo < max) {
			float rate = state.overheated ? PowerConfig.OVERHEAT_REGEN_PER_TICK : PowerConfig.AMMO_REGEN_PER_TICK;
			state.ammo = Math.min(max, state.ammo + rate * SkillTree.ammoRegenMultiplier(player));
		}
		if (state.overheated && state.ammo >= max) {
			state.overheated = false;
		}
	}

	private static void regenerateEnergy(ServerPlayer player, PowerState state) {
		float max = SkillTree.maxEnergy(player);
		if (state.energy > max) state.energy = max;
		if (state.energyRegenDelay > 0) {
			state.energyRegenDelay--;
			return;
		}
		if (state.energy < max) {
			state.energy = Math.min(max, state.energy + SkillTree.energyRegenPerTick(player));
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
