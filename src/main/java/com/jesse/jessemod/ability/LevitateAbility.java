package com.jesse.jessemod.ability;

import com.jesse.jessemod.mixin.ServerGamePacketListenerImplAccessor;
import com.jesse.jessemod.power.LevitationPhase;
import com.jesse.jessemod.power.PowerManager;
import com.jesse.jessemod.power.PowerState;
import com.jesse.jessemod.power.Unlock;
import com.jesse.jessemod.power.Unlocks;
import net.minecraft.core.particles.ParticleTypes;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.sounds.SoundSource;

/**
 * Levitate (free, no energy): double-press jump in mid-air, keep holding to rise
 * (up to 10 blocks), release to hover (up to 10 s), press jump to drop early.
 * Afterwards you drift down slowly and take no fall damage.
 * <p>
 * The phase machine runs on the client, because it depends on how long jump is
 * held and player movement is client-side anyway (see {@code ClientLevitation}).
 * The server mirrors the phase so it can cancel fall damage and the
 * "flying is not enabled" kick, and play sounds for everyone nearby.
 *
 * TODO (later): ground slam (attack while levitating to slam down).
 */
public final class LevitateAbility {
	private LevitateAbility() {}

	public static boolean canLevitate(ServerPlayer player) {
		return player.isAlive() && !player.isSpectator() && !player.getAbilities().flying
				&& !player.isFallFlying() && !player.isPassenger() && !player.isInWater();
	}

	public static void onClientPhase(ServerPlayer player, int phaseId) {
		PowerState state = PowerManager.get(player);
		LevitationPhase phase = LevitationPhase.byId(phaseId);
		LevitationPhase previous = state.levitation;
		if (phase == previous) return;
		if (previous == LevitationPhase.NONE && !canLevitate(player)) return;
		// The client runs levitation physics itself, so this can't stop it rising: it only withholds
		// what the server grants (no fall-damage cancel, no anti-fly-kick exemption).
		if (previous == LevitationPhase.NONE && Unlocks.refuseIfLocked(player, Unlock.LEVITATE)) return;

		state.levitation = phase;
		state.groundedTicks = 0;
		player.resetFallDistance();
		switch (phase) {
			case RISING -> play(player, SoundEvents.BEACON_ACTIVATE, 0.5f, 1.8f);
			case DESCEND -> play(player, SoundEvents.BEACON_DEACTIVATE, 0.4f, 1.8f);
			default -> {}
		}
	}

	public static void tick(ServerPlayer player, PowerState state) {
		if (!state.levitation.active()) return;

		// No fall damage until we touch the ground, and no anti-fly kick on servers.
		player.resetFallDistance();
		((ServerGamePacketListenerImplAccessor) player.connection).jessemod$setAboveGroundTickCount(0);

		// Safety net in case the client's "landed" packet is lost.
		state.groundedTicks = player.onGround() ? state.groundedTicks + 1 : 0;
		if (state.groundedTicks > 3 || !canLevitate(player)) {
			state.levitation = LevitationPhase.NONE;
			return;
		}

		if (player.tickCount % 3 == 0 && state.levitation != LevitationPhase.DESCEND) {
			player.level().sendParticles(ParticleTypes.END_ROD, player.getX(), player.getY() + 0.05, player.getZ(),
					1, 0.2, 0.02, 0.2, 0.005);
		}
	}

	private static void play(ServerPlayer player, net.minecraft.sounds.SoundEvent sound, float volume, float pitch) {
		player.level().playSound(null, player.getX(), player.getY(), player.getZ(), sound, SoundSource.PLAYERS, volume, pitch);
	}
}
