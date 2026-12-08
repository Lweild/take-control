package com.jesse.jessemod.ability;

import com.jesse.jessemod.mixin.ServerGamePacketListenerImplAccessor;
import com.jesse.jessemod.power.LevitationPhase;
import com.jesse.jessemod.power.PowerManager;
import com.jesse.jessemod.power.PowerState;
import com.jesse.jessemod.power.Unlock;
import com.jesse.jessemod.power.Unlocks;
import net.minecraft.core.particles.ParticleTypes;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.tags.DamageTypeTags;
import net.minecraft.world.damagesource.DamageSource;
import net.minecraft.world.entity.LivingEntity;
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
 * <p>
 * Ground Slam (the SLAM phase) is resolved by {@link GroundSlamAbility}.
 */
public final class LevitateAbility {
	private LevitateAbility() {}

	public static boolean canLevitate(ServerPlayer player) {
		return player.isAlive() && !player.isSpectator() && !player.getAbilities().flying
				&& !player.isFallFlying() && !player.isPassenger() && !player.isInWater() && !player.isInLava();
	}

	/**
	 * Fabric's ALLOW_DAMAGE: no fall damage while levitating or diving, nor just after. Resetting
	 * the fall distance once a tick isn't enough on its own: a fast slam's move packets can bunch
	 * up in one tick, and the landing one checks fall damage before our tick runs.
	 */
	public static boolean allowDamage(LivingEntity entity, DamageSource source, float amount) {
		if (!(entity instanceof ServerPlayer player) || !source.is(DamageTypeTags.IS_FALL)) return true;
		PowerState state = PowerManager.get(player);
		return !state.levitation.active() && player.tickCount - state.levitationEndTick > FALL_GRACE_TICKS;
	}

	private static final int FALL_GRACE_TICKS = 10;

	/** Ends levitation (any phase) on the server. */
	public static void end(ServerPlayer player, PowerState state) {
		state.levitation = LevitationPhase.NONE;
		state.levitationEndTick = player.tickCount;
		player.resetFallDistance();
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
		if (phase == LevitationPhase.SLAM) {
			// Refused (no energy, shield up...): the client still drops, but nothing happens on landing.
			if (GroundSlamAbility.start(player, state)) state.levitation = LevitationPhase.SLAM;
			return;
		}
		if (previous == LevitationPhase.SLAM && phase == LevitationPhase.NONE) {
			// The client landed before this tick noticed it (or the dive was caught on a vine...).
			GroundSlamAbility.finish(player, state);
			return;
		}

		if (phase == LevitationPhase.NONE) {
			end(player, state);
			return;
		}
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

		if (state.levitation == LevitationPhase.SLAM && (player.onGround() || !canLevitate(player))) {
			GroundSlamAbility.finish(player, state);
			return;
		}

		// Safety net in case the client's "landed" packet is lost.
		state.groundedTicks = player.onGround() ? state.groundedTicks + 1 : 0;
		if (state.groundedTicks > 3 || !canLevitate(player)) {
			end(player, state);
			return;
		}

		if (player.tickCount % 3 == 0 && state.levitation != LevitationPhase.DESCEND
				&& state.levitation != LevitationPhase.SLAM) {
			player.level().sendParticles(ParticleTypes.END_ROD, player.getX(), player.getY() + 0.05, player.getZ(),
					1, 0.2, 0.02, 0.2, 0.005);
		}
	}

	private static void play(ServerPlayer player, net.minecraft.sounds.SoundEvent sound, float volume, float pitch) {
		player.level().playSound(null, player.getX(), player.getY(), player.getZ(), sound, SoundSource.PLAYERS, volume, pitch);
	}
}
