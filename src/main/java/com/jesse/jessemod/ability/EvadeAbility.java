package com.jesse.jessemod.ability;

import com.jesse.jessemod.network.ModPayloads;
import com.jesse.jessemod.power.PowerConfig;
import com.jesse.jessemod.power.PowerManager;
import com.jesse.jessemod.power.PowerState;
import com.jesse.jessemod.power.Unlock;
import com.jesse.jessemod.power.Unlocks;
import com.jesse.jessemod.registry.ModAttachments;
import com.jesse.jessemod.skill.SkillTree;
import net.fabricmc.fabric.api.networking.v1.ServerPlayNetworking;
import net.minecraft.core.particles.ParticleTypes;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.sounds.SoundSource;
import net.minecraft.util.Mth;
import com.jesse.jessemod.mixin.LivingEntityAccessor;
import net.minecraft.tags.DamageTypeTags;
import net.minecraft.world.damagesource.DamageSource;
import net.minecraft.world.damagesource.DamageTypes;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.projectile.ProjectileDeflection;
import net.minecraft.util.RandomSource;
import net.minecraft.world.entity.projectile.Projectile;
import net.minecraft.world.level.Level;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.Vec3;

import java.util.List;

/**
 * Evade: a fast dash in the direction of the movement keys (or forward). A tap goes
 * {@link PowerConfig#EVADE_TAP_DISTANCE} blocks; holding the key keeps it going at the same speed, up to
 * the player's Evade distance (4 / 7 / 10 blocks by skill level, +1 a mastery point). Same cost either way.
 * Works on the ground, mid-air, while levitating and while holding Launch objects.
 * Walls stop it early.
 * <p>
 * The dash covers its distance in equal steps (velocity re-applied every tick),
 * then sends one "stop" so it ends crisply instead of sliding on with air drag.
 * <p>
 * Sneak + Evade is a <b>parry</b> instead: no dash, but for a short window any hit from a
 * mob or player is blocked (the attacker is knocked back) and projectiles are sent back the
 * way they came. It costs half an Evade up front and the other half only if it blocks something.
 * <p>
 * The Evade mastery skill makes both cheaper and gives back some ammo each time (see {@link SkillTree}).
 */
public final class EvadeAbility {
	private EvadeAbility() {}

	public static void tryEvade(ServerPlayer player, float dirX, float dirZ, boolean parry) {
		PowerState state = PowerManager.get(player);
		if (state.evadeCooldown > 0 || isDashing(state) || state.parryTicks > 0 || player.isSpectator()) return;
		if (Unlocks.refuseIfLocked(player, parry ? Unlock.PARRY : Unlock.EVADE)) return;
		if (parry) {
			tryParry(player, state);
			return;
		}
		if (player.isPassenger()) return;

		Vec3 dir = new Vec3(dirX, 0, dirZ);
		if (!Double.isFinite(dir.x) || !Double.isFinite(dir.z) || dir.lengthSqr() < 1.0E-4) {
			// Default: forward along where the player is facing.
			float yawRad = player.getYRot() * Mth.DEG_TO_RAD;
			dir = new Vec3(-Mth.sin(yawRad), 0, Mth.cos(yawRad));
		}
		dir = dir.normalize();

		if (!PowerManager.trySpendEnergy(player, state, SkillTree.evadeCost(player))) return;
		giveAmmoBack(player, state);

		double distance = SkillTree.evadeDistance(player);
		state.dashRemaining = Math.min(PowerConfig.EVADE_TAP_DISTANCE, distance);
		state.dashExtra = distance - state.dashRemaining;
		state.dashHeld = true;
		state.dashStopPending = false;
		state.dashStepFrom = null;
		state.dashX = dir.x;
		state.dashZ = dir.z;
		state.evadeCooldown = PowerConfig.EVADE_COOLDOWN;

		player.level().sendParticles(ParticleTypes.CLOUD, player.getX(), player.getY() + 0.9, player.getZ(),
				10, 0.25, 0.4, 0.25, 0.02);
		player.level().playSound(null, player.getX(), player.getY(), player.getZ(),
				SoundEvents.BREEZE_JUMP, SoundSource.PLAYERS, 0.8f, 1.4f);
		applyDash(player, state);
	}

	/** Evade mastery: each dash or parry refills part of the magazine (an overheat still has to finish). */
	private static void giveAmmoBack(ServerPlayer player, PowerState state) {
		float ammo = SkillTree.evadeAmmoBack(player);
		if (ammo > 0f) PowerManager.refundAmmo(player, state, ammo);
	}

	// ---- Parry ------------------------------------------------------------------

	private static void tryParry(ServerPlayer player, PowerState state) {
		if (!PowerManager.trySpendEnergy(player, state, SkillTree.evadeCost(player) * 0.5f)) return;
		giveAmmoBack(player, state);
		state.parryTicks = PowerConfig.PARRY_WINDOW_TICKS;
		state.parryLanded = false;
		syncParry(player, state);
		state.evadeCooldown = PowerConfig.EVADE_COOLDOWN;
		ServerLevel level = player.level();
		level.sendParticles(ParticleTypes.ENCHANTED_HIT, player.getX(), player.getY() + 1.0, player.getZ(),
				16, 0.6, 0.5, 0.6, 0.1);
		level.playSound(null, player.getX(), player.getY(), player.getZ(),
				SoundEvents.TRIDENT_RETURN, SoundSource.PLAYERS, 0.9f, 1.6f);
	}

	/** Only attackers this close get shoved (melee); ranged hits are blocked without a shove. */
	private static final double MELEE_SHOVE_RANGE = 4.5;

	public static boolean isParrying(ServerPlayer player) {
		return PowerManager.get(player).parryTicks > 0;
	}

	/** Changing dimensions can replace the local player (and its tick clock) mid-window. */
	public static void resyncActiveParry(ServerPlayer player) {
		PowerState state = player.getAttached(ModAttachments.POWER_STATE);
		if (state != null && state.parryTicks > 0) syncParry(player, state);
	}

	/** The owner animates the countdown between events, with no per-tick packets. */
	public static void syncParry(ServerPlayer player, PowerState state) {
		if (ServerPlayNetworking.canSend(player, ModPayloads.ParryWindow.TYPE)) {
			ServerPlayNetworking.send(player, new ModPayloads.ParryWindow(state.parryTicks, state.parryLanded));
		}
	}

	/**
	 * Fabric's ALLOW_DAMAGE: while parrying, cancel any hit that has a mob or player behind it
	 * (melee, magic, explosions they caused) and deal its damage back to that attacker.
	 * Environmental damage (fall, fire, void...) still lands. Projectiles mostly never get here:
	 * {@link #parryProjectile} sends them back, and vanilla makes the parrying player their owner.
	 */
	public static boolean allowDamage(LivingEntity entity, DamageSource source, float amount) {
		if (!(entity instanceof ServerPlayer player) || !isParrying(player)) return true;
		// A living attacker (a projectile's source is its shooter). Falling anvils / dripstone name
		// the falling block as their cause: that's environmental, it still lands.
		Entity attacker = source.getEntity();
		if (!(attacker instanceof LivingEntity) || attacker == player) return true;
		// Thorns is a reflex of what *you* hit, not an attack on you.
		if (source.is(DamageTypes.THORNS)) return true;
		// Vanilla drops this hit anyway (hurt cooldown): nothing was blocked, so don't charge for it.
		if (player.invulnerableTime > 10 && !source.is(DamageTypeTags.BYPASSES_COOLDOWN)
				&& amount <= ((LivingEntityAccessor) player).jessemod$getLastHurt()) {
			return true;
		}
		Entity direct = source.getDirectEntity();
		boolean melee = direct == attacker && !source.is(DamageTypeTags.IS_PROJECTILE)
				&& !source.is(DamageTypeTags.IS_EXPLOSION) && attacker.distanceToSqr(player) <= MELEE_SHOVE_RANGE * MELEE_SHOVE_RANGE;
		if (melee && direct instanceof LivingEntity hitter) {
			// Melee: shove the attacker away from you.
			Vec3 away = new Vec3(hitter.getX() - player.getX(), 0, hitter.getZ() - player.getZ());
			if (away.lengthSqr() < 1.0E-4) away = player.getLookAngle().multiply(1, 0, 1);
			hitter.setDeltaMovement(hitter.getDeltaMovement().add(away.normalize().scale(1.2)).add(0, 0.35, 0));
			hitter.hurtMarked = true;
		}
		// The blocked hit goes back to whoever dealt it, as thorns damage: this method lets thorns
		// through, so two players parrying each other can't bounce a hit back and forth forever.
		if (attacker.isAlive()) {
			attacker.hurtServer(player.level(), player.damageSources().thorns(player), amount);
		}
		parryLanded(player);
		return false;
	}

	/** Deflection for a projectile hitting a parrying player: straight back at full speed. */
	public static ProjectileDeflection parryProjectile(ServerPlayer player) {
		return new ParryDeflection(player);
	}

	/**
	 * Sends the projectile straight back. Vanilla restores its old owner right after deflecting,
	 * so {@code ProjectileDeflectMixin} then makes {@link #player} the owner: the returned shot
	 * is the parrying player's, hurting (and crediting kills against) whoever it hits.
	 */
	public record ParryDeflection(ServerPlayer player) implements ProjectileDeflection {
		@Override
		public void deflect(Projectile projectile, Entity deflector, RandomSource random) {
			projectile.setDeltaMovement(projectile.getDeltaMovement().scale(-1.0));
			projectile.hurtMarked = true;
			parryLanded(player);
		}
	}

	/**
	 * A hit was blocked: pay the parry's second half (once per parry, so a successful parry
	 * costs the same as a dash; if you're short, it takes what's left), plus feedback.
	 */
	private static void parryLanded(ServerPlayer player) {
		PowerState state = PowerManager.get(player);
		if (!state.parryLanded) {
			state.parryLanded = true;
			syncParry(player, state);
			if (!player.isCreative()) {
				state.energy = Math.max(0f, state.energy - SkillTree.evadeCost(player) * 0.5f);
				state.energyRegenDelay = PowerConfig.ENERGY_REGEN_DELAY;
			}
		}
		ServerLevel level = player.level();
		level.sendParticles(ParticleTypes.CRIT, player.getX(), player.getY() + 1.0, player.getZ(), 12, 0.4, 0.4, 0.4, 0.3);
		level.playSound(null, player.getX(), player.getY(), player.getZ(),
				SoundEvents.SHIELD_BLOCK.value(), SoundSource.PLAYERS, 1.0f, 1.3f);
	}

	private static boolean isDashing(PowerState state) {
		return state.dashRemaining > 0 || state.dashStopPending;
	}

	/** The client let go of the Evade key: the dash finishes its tap distance (or where it has got to) and stops. */
	public static void release(ServerPlayer player) {
		PowerManager.get(player).dashHeld = false;
	}

	public static void tick(ServerPlayer player, PowerState state) {
		if (state.parryTicks > 0) state.parryTicks--;
		if (isDashing(state)) {
			extendDash(state);
			applyDash(player, state);
		}
	}

	/**
	 * Key still held: top the dash up to a full step for this tick (out of what's left of the
	 * player's Evade distance), so it carries on at the same speed instead of stopping.
	 */
	private static void extendDash(PowerState state) {
		if (!state.dashHeld || state.dashExtra <= 0 || state.dashRemaining >= PowerConfig.EVADE_SPEED) return;
		double add = Math.min(PowerConfig.EVADE_SPEED - state.dashRemaining, state.dashExtra);
		state.dashRemaining += add;
		state.dashExtra -= add;
		state.dashStopPending = false;
	}

	/**
	 * How far to rise this tick so the dash {@code flat} steps onto a block in its way (a slab, a
	 * ledge it hits just under the top, even mid-air) instead of stopping against it and falling.
	 * 0 when nothing is in the way, or it's a full block (or more) above the feet, or there's no
	 * room on top. Vanilla's own step-up only works on the ground and up to 0.6.
	 */
	public static double stepUp(Entity player, Vec3 flat) {
		Level level = player.level();
		AABB box = player.getBoundingBox();
		Vec3 moved = Entity.collideBoundingBox(player, flat, box, level, List.of());
		if (moved.horizontalDistanceSqr() >= flat.horizontalDistanceSqr() - 1.0E-6) return 0.0;
		double up = Entity.collideBoundingBox(player, new Vec3(0, PowerConfig.EVADE_STEP_UP, 0), box, level, List.of()).y;
		if (up <= 1.0E-3) return 0.0;
		AABB raised = box.move(0, up, 0);
		Vec3 movedUp = Entity.collideBoundingBox(player, flat, raised, level, List.of());
		if (movedUp.horizontalDistanceSqr() <= moved.horizontalDistanceSqr() + 0.01) return 0.0;
		// Settle down onto what's in the way, just past where we hit it (not at the end of the whole
		// step, which may be past a thin wall or off the far side of a narrow ledge): its top's height.
		Vec3 dir = flat.normalize();
		double into = Math.min(Math.sqrt(movedUp.horizontalDistanceSqr()), Math.sqrt(moved.horizontalDistanceSqr()) + 0.05);
		double down = Entity.collideBoundingBox(player, new Vec3(0, -up, 0), raised.move(dir.x * into, 0, dir.z * into), level, List.of()).y;
		double rise = up + down;
		return rise > 1.0E-3 && rise < PowerConfig.EVADE_STEP_UP - 1.0E-3 ? rise : 0.0;
	}

	private static void applyDash(ServerPlayer player, PowerState state) {
		if (state.dashRemaining > 0) {
			double step = Math.min(PowerConfig.EVADE_SPEED, state.dashRemaining);
			state.dashRemaining -= step;
			// Flat dash: no vertical velocity, so an air-dash briefly "hangs" like in the game. A low
			// ledge in the way is stepped onto instead (the client moves up before sideways).
			Vec3 flat = new Vec3(state.dashX * step, 0.0, state.dashZ * step);
			// The server's position lags the client's. Until it shows the client has moved since a
			// step was sent, send that same rise again (a later velocity packet overwrites the
			// earlier one, so it must say the same); once it has moved, don't step again until it
			// shows the client up there, or a client that's already on top gets lifted a second time.
			double rise = 0.0;
			if (state.dashStepFrom != null && player.position().equals(state.dashStepFrom)) {
				rise = state.dashStepY - player.getY();
			} else if (state.dashStepFrom == null || player.getY() >= state.dashStepY - 1.0E-3) {
				rise = stepUp(player, flat);
				state.dashStepFrom = rise > 0.0 ? player.position() : null;
				state.dashStepY = player.getY() + rise;
			}
			player.setDeltaMovement(flat.x, rise, flat.z);
			if (state.dashRemaining <= 0) state.dashStopPending = true;
			player.level().sendParticles(ParticleTypes.POOF, player.getX(), player.getY() + 0.6, player.getZ(),
					2, 0.15, 0.3, 0.15, 0.0);
		} else {
			// Arrived: a little momentum, not a long air-drag slide.
			player.setDeltaMovement(state.dashX * 0.1, 0.0, state.dashZ * 0.1);
			state.dashStopPending = false;
			state.dashHeld = false;
			state.dashExtra = 0;
		}
		// hurtMarked makes the server send this velocity to the client, which owns player movement.
		player.hurtMarked = true;
		player.resetFallDistance();
	}
}
