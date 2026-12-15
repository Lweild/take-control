package com.jesse.jessemod.ability;

import com.jesse.jessemod.power.Hitscan;
import com.jesse.jessemod.power.LevitationPhase;
import com.jesse.jessemod.power.PowerConfig;
import com.jesse.jessemod.power.PowerManager;
import com.jesse.jessemod.power.PowerState;
import com.jesse.jessemod.power.Unlock;
import com.jesse.jessemod.power.Unlocks;
import com.jesse.jessemod.power.WeaponForm;
import com.jesse.jessemod.skill.SkillTree;
import net.minecraft.core.BlockPos;
import net.minecraft.core.particles.BlockParticleOption;
import net.minecraft.core.particles.ParticleTypes;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.sounds.SoundSource;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.level.ServerExplosion;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.Vec3;

/**
 * Ground Slam: while levitating, press the Ground Slam key to dive at the ground under the
 * crosshair (straight down if none is in reach below); landing hits
 * every enemy within {@link SkillTree#slamRadius} blocks for a Charge round's blast damage (the
 * player is immune to damage through the dive and just after: {@link LevitateAbility#allowDamage}).
 * <p>
 * Like the rest of Levitate, the dive itself is client physics ({@code ClientLevitation}, phase
 * {@link LevitationPhase#SLAM}); the server checks the unlock, shield and energy when the phase
 * arrives, and resolves the impact when the player lands.
 */
public final class GroundSlamAbility {
	private GroundSlamAbility() {}

	/** The client says it started diving. False if refused (the phase then stays what it was). */
	public static boolean start(ServerPlayer player, PowerState state) {
		if (!state.levitation.active() || state.levitation == LevitationPhase.SLAM) return false;
		if (Unlocks.refuseIfLocked(player, Unlock.LEVITATE) || ShieldAbility.refuseIfShielded(player)) return false;
		if (!PowerManager.trySpendEnergy(player, state, PowerConfig.SLAM_COST)) return false;
		play(player, SoundEvents.MACE_SMASH_AIR, 0.8f, 0.8f);
		state.slamDeadlineTick = player.tickCount + maxDiveTicks(player);
		return true;
	}

	/**
	 * The longest a dive started here can take: the farthest aimed path (reach, then the ground
	 * search under it, as {@code ClientLevitation.planSlam} simulates it), then a straight drop
	 * from this height to the bottom of the world, plus {@link PowerConfig#SLAM_LAG_TICKS}. The
	 * server's SLAM (and with it the immunity) can't outlast it, whatever the client sends.
	 */
	public static int maxDiveTicks(ServerPlayer player) {
		double speed = -PowerConfig.SLAM_SPEED;
		double drop = Math.max(0.0, player.getY() - player.level().getMinY());
		return (int) Math.ceil((SkillTree.slamAimRange(player) + PowerConfig.SLAM_GROUND_SEARCH) / speed)
				+ (int) Math.ceil(drop / speed) + PowerConfig.SLAM_LAG_TICKS;
	}

	/**
	 * Centre damage: the same as one Charge round's blast, scaled by everything that scales Charge
	 * damage (Weapon Damage skill, Charge's mastery, the config's blast damage).
	 */
	public static float centerDamage(ServerPlayer player) {
		return PowerConfig.CHARGE_BLAST_DAMAGE * SkillTree.weaponDamageMultiplier(player, WeaponForm.CHARGE);
	}

	/**
	 * The dive ended. A real landing (ground, or into water/lava) blasts; anything else (caught on a
	 * vine, died, a lost packet) just ends it, rather than going off in mid-air.
	 */
	public static void finish(ServerPlayer player, PowerState state) {
		if (player.isAlive() && (isStandingOnSomething(player) || player.isInWater() || player.isInLava())) impact(player, state);
		LevitateAbility.end(player, state);
	}

	/**
	 * Something solid right under the feet, by the server's own collision check. Not
	 * {@code onGround()}: mid-dive the server's flag can read true for a tick with nothing below
	 * (the gametest caught a long dive going off 3 blocks up, short of its ring).
	 */
	public static boolean isStandingOnSomething(ServerPlayer player) {
		return !player.level().noCollision(player, player.getBoundingBox().move(0, -0.05, 0));
	}

	/** The dive reached the ground: hit everything around the landing spot. */
	private static void impact(ServerPlayer player, PowerState state) {
		ServerLevel level = player.level();
		Vec3 at = player.position();
		state.lastSlamAt = at;
		float damage = centerDamage(player);
		double radius = SkillTree.slamRadius(player);

		Vec3 core = at.add(0, 0.5, 0);
		for (LivingEntity target : level.getEntitiesOfClass(LivingEntity.class, player.getBoundingBox().inflate(radius),
				e -> Hitscan.canHit(player, e) && !SeizeAbility.isAllyOf(e, player))) { // area damage spares your seized mobs
			// A sphere: sideways from the feet as before, up/down to the nearest part of its body.
			Vec3 offset = target.position().subtract(at);
			AABB body = target.getBoundingBox();
			double dy = Math.max(0.0, Math.max(body.minY - at.y, at.y - body.maxY));
			double dist = Math.sqrt(offset.x * offset.x + offset.z * offset.z + dy * dy);
			if (dist > radius) continue;
			// Not through floors and walls: a mob in the room below isn't hit.
			if (ServerExplosion.getSeenPercent(core, target) <= 0f) continue;
			// Full damage at the centre, a quarter at the edge, like a Charge blast.
			float amount = (float) (damage * (1.0 - 0.75 * dist / radius));
			target.invulnerableTime = 0;
			if (target.hurtServer(level, player.damageSources().playerAttack(player), amount)) {
				Vec3 push = dist < 0.01 ? Vec3.ZERO : new Vec3(offset.x / dist, 0, offset.z / dist).scale(PowerConfig.SLAM_KNOCKBACK);
				target.push(push.x, 0.45, push.z);
				target.hurtMarked = true;
			}
		}

		// A ring of debris from the block landed on, a shockwave puff and a heavy thud.
		BlockState ground = level.getBlockState(BlockPos.containing(at.x, at.y - 0.2, at.z));
		if (!ground.isAir()) {
			level.sendParticles(new BlockParticleOption(ParticleTypes.BLOCK, ground), at.x, at.y + 0.1, at.z,
					60, radius * 0.4, 0.1, radius * 0.4, 0.2);
		}
		level.sendParticles(ParticleTypes.EXPLOSION, at.x, at.y + 0.3, at.z, 1, 0, 0, 0, 0);
		level.sendParticles(ParticleTypes.END_ROD, at.x, at.y + 0.2, at.z, 30, radius * 0.35, 0.05, radius * 0.35, 0.08);
		play(player, SoundEvents.MACE_SMASH_GROUND_HEAVY, 1.2f, 0.9f);
		play(player, SoundEvents.GENERIC_EXPLODE.value(), 0.5f, 1.4f);

	}

	private static void play(ServerPlayer player, net.minecraft.sounds.SoundEvent sound, float volume, float pitch) {
		player.level().playSound(null, player.getX(), player.getY(), player.getZ(), sound, SoundSource.PLAYERS, volume, pitch);
	}
}
