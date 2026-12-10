package com.jesse.jessemod.power;

import com.jesse.jessemod.ability.SeizeAbility;
import com.jesse.jessemod.entity.ChargeRoundEntity;
import com.jesse.jessemod.entity.LaunchedBlockEntity;
import net.minecraft.core.BlockPos;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.util.Mth;
import net.minecraft.util.RandomSource;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.decoration.ArmorStand;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.level.ClipContext;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.BlockHitResult;
import net.minecraft.world.phys.HitResult;
import net.minecraft.world.phys.Vec3;

import java.util.ArrayList;
import java.util.Comparator;
import java.util.List;
import java.util.Optional;

/** Instant ray-traced shots ("hitscan") used by Grip, Shatter, Spin and Pierce. */
public final class Hitscan {
	private Hitscan() {}

	/** {@code headshot}: the shot first touched this (living) target at head height. */
	public record EntityHit(Entity entity, Vec3 point, double distance, boolean headshot) {}

	public record Result(Vec3 end, List<EntityHit> hits) {}

	/**
	 * Trace a shot.
	 *
	 * @param maxEntities  how many entities the shot may pass through (1 = stops at the first)
	 * @param pierceBlocks how many blocks the shot may pass through before stopping
	 */
	public static Result trace(ServerLevel level, Player shooter, Vec3 from, Vec3 dir, double range,
							   int maxEntities, int pierceBlocks) {
		Vec3 start = from;
		Vec3 end = from.add(dir.scale(range));
		int blocksLeft = pierceBlocks;

		// Walk the ray through up to `pierceBlocks` blocks.
		while (true) {
			BlockHitResult bhr = level.clip(new ClipContext(start, end, ClipContext.Block.COLLIDER, ClipContext.Fluid.NONE, shooter));
			if (bhr.getType() == HitResult.Type.MISS) {
				break;
			}
			BlockPos pos = bhr.getBlockPos();
			BlockState state = level.getBlockState(pos);
			float hardness = state.getDestroySpeed(level, pos);
			if (blocksLeft <= 0 || hardness < 0 || hardness > 10f) {
				end = bhr.getLocation();
				break;
			}
			blocksLeft--;
			// Find where the ray leaves this block by tracing its box backwards.
			Vec3 enter = bhr.getLocation();
			Vec3 exit = new AABB(pos).clip(enter.add(dir.scale(2.0)), enter).orElse(enter.add(dir.scale(0.5)));
			start = exit.add(dir.scale(0.01));
			if (start.distanceToSqr(from) >= range * range) {
				break;
			}
		}

		Vec3 finalEnd = end;
		List<EntityHit> hits = new ArrayList<>();
		AABB sweep = new AABB(from, finalEnd).inflate(1.0);
		for (Entity e : level.getEntities(shooter, sweep, e -> canHit(shooter, e))) {
			AABB box = e.getBoundingBox().inflate(e.getPickRadius() + 0.1);
			Optional<Vec3> clip = box.contains(from) ? Optional.of(from) : box.clip(from, finalEnd);
			clip.ifPresent(point -> hits.add(new EntityHit(e, point, point.distanceTo(from), isHeadshot(e, point))));
		}
		hits.sort(Comparator.comparingDouble(EntityHit::distance));
		List<EntityHit> limited = hits.size() > maxEntities ? new ArrayList<>(hits.subList(0, maxEntities)) : hits;

		// A non-piercing shot visually stops at the first entity it hits.
		Vec3 visualEnd = (maxEntities == 1 && !limited.isEmpty()) ? limited.getFirst().point() : finalEnd;
		return new Result(visualEnd, limited);
	}

	/**
	 * Did a shot whose first contact with {@code target} is {@code point} hit its head? The head zone
	 * is everything from a little below the eyes to the top of the hitbox. Using the first contact
	 * means a shot from below that enters the legs and exits the head is a body shot, as it should be.
	 */
	public static boolean isHeadshot(Entity target, Vec3 point) {
		if (!(target instanceof LivingEntity)) return false;
		return point.y >= headZoneBottom(target);
	}

	/** Bottom of the head zone, in world Y. */
	public static double headZoneBottom(Entity target) {
		double depth = Math.max(0.2, target.getBbHeight() * PowerConfig.HEAD_ZONE_FRACTION);
		return Math.max(target.getBoundingBox().minY, target.getEyeY() - depth);
	}

	/** Can an aimed hit from {@code shooter} hurt {@code e}? Your own seized mobs included: you can hit them, just not by accident (see {@link #isTargetable}). */
	public static boolean canHit(Entity shooter, Entity e) {
		if (e == shooter || !e.isAlive() || e.isSpectator() || !e.isPickable()) return false;
		if (e instanceof LaunchedBlockEntity || e instanceof ChargeRoundEntity) return false;
		if (shooter.isPassengerOfSameVehicle(e)) return false;
		if (e instanceof Player target && shooter instanceof Player attacker && !attacker.canHarmPlayer(target)) return false;
		return e instanceof LivingEntity || e.isAttackable();
	}

	/**
	 * Can this entity be the glowing "lock-on" target for Launch / Charge homing, or catch Launch's
	 * pass-through damage? Never your own seized mobs.
	 */
	public static boolean isTargetable(Entity viewer, Entity e) {
		return e instanceof LivingEntity && !(e instanceof ArmorStand) && canHit(viewer, e) && !SeizeAbility.isAllyOf(e, viewer);
	}

	/** Deal weapon damage, bypassing the usual 10-tick hurt cooldown so rapid fire isn't swallowed. */
	public static void damage(ServerLevel level, Player shooter, Entity target, float amount, Vec3 dir, double knockback) {
		target.invulnerableTime = 0;
		boolean hurt = target.hurtServer(level, com.jesse.jessemod.registry.ModDamageTypes.weapon(level, shooter), amount);
		if (hurt && knockback > 0) {
			Vec3 push = new Vec3(dir.x, 0, dir.z).normalize().scale(knockback);
			target.push(push.x, knockback * 0.25, push.z);
			target.hurtMarked = true;
		}
	}

	/** Randomly deflect a direction inside a cone of the given half-width (radians-ish). */
	public static Vec3 spread(Vec3 dir, double spread, RandomSource random) {
		if (spread <= 0) return dir;
		return dir.add(random.triangle(0, spread), random.triangle(0, spread), random.triangle(0, spread)).normalize();
	}

	/** Where shots visually leave the gun: a bit forward, right and down from the eyes. */
	public static Vec3 muzzle(Player player) {
		Vec3 look = player.getViewVector(1f);
		float yawRad = player.getYRot() * Mth.DEG_TO_RAD;
		Vec3 right = new Vec3(-Mth.cos(yawRad), 0, -Mth.sin(yawRad));
		return player.getEyePosition().add(look.scale(0.6)).add(right.scale(0.28)).add(0, -0.18, 0);
	}

	/** Squared distance from {@code p} to the segment {@code a}-{@code b}. */
	public static double distanceSqrToSegment(Vec3 p, Vec3 a, Vec3 b) {
		Vec3 ab = b.subtract(a);
		double lenSqr = ab.lengthSqr();
		double t = lenSqr < 1.0E-9 ? 0.0 : Mth.clamp(p.subtract(a).dot(ab) / lenSqr, 0.0, 1.0);
		return p.distanceToSqr(a.add(ab.scale(t)));
	}
}
