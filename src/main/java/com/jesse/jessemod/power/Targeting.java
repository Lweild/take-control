package com.jesse.jessemod.power;

import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.entity.projectile.ProjectileUtil;
import net.minecraft.world.level.ClipContext;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.BlockHitResult;
import net.minecraft.world.phys.EntityHitResult;
import net.minecraft.world.phys.HitResult;
import net.minecraft.world.phys.Vec3;

import java.util.ArrayList;
import java.util.Comparator;
import java.util.List;

/**
 * Aim-assist used on both sides: the client uses it to choose which mob glows,
 * the server uses it to pick a homing target for Charge rounds.
 */
public final class Targeting {
	private Targeting() {}

	/**
	 * The living entity whose hitbox the crosshair ray actually touches (stopping at
	 * blocks), or null. Unlike the cone test this works for any part of a big or close
	 * mob, not just its centre.
	 */
	public static LivingEntity findUnderCrosshair(Player player, double range) {
		Vec3 eye = player.getEyePosition();
		Vec3 end = eye.add(player.getViewVector(1f).scale(range));
		BlockHitResult block = player.level().clip(new ClipContext(eye, end, ClipContext.Block.COLLIDER, ClipContext.Fluid.NONE, player));
		if (block.getType() != HitResult.Type.MISS) end = block.getLocation();
		EntityHitResult hit = ProjectileUtil.getEntityHitResult(player, eye, end,
				new AABB(eye, end).inflate(1.0), e -> e instanceof LivingEntity && Hitscan.isTargetable(player, e),
				eye.distanceToSqr(end));
		return hit != null && hit.getEntity() instanceof LivingEntity living ? living : null;
	}

	/**
	 * Targets for a multi-object Launch: the primary aimed-at mob (narrow cone),
	 * then up to {@code max - 1} more from a wider cone, best-aimed first.
	 * Empty if nothing is aimed at.
	 */
	public static List<LivingEntity> findTargets(Player player, double range, double primaryCone, double extraCone, int max) {
		List<LivingEntity> result = new ArrayList<>();
		// The mob actually under the crosshair wins; otherwise the cone could prefer a mob standing
		// behind it (a farther mob sits at a smaller angle when you aim at the nearer one's head).
		LivingEntity aimed = findUnderCrosshair(player, range);
		LivingEntity primary = aimed != null ? aimed : findTarget(player, range, primaryCone);
		if (primary == null) return result;
		result.add(primary);

		int extras = max - 1;
		if (extras <= 0) return result;
		Vec3 eye = player.getEyePosition();
		Vec3 look = player.getViewVector(1f);
		double minCos = Math.cos(Math.toRadians(extraCone));
		// Best-aimed first; the line-of-sight raycast (the costly part) only runs until enough are found.
		List<Candidate> inCone = new ArrayList<>();
		for (LivingEntity e : player.level().getEntitiesOfClass(LivingEntity.class, player.getBoundingBox().inflate(range),
				e -> e != primary && Hitscan.isTargetable(player, e))) {
			Vec3 to = e.getBoundingBox().getCenter().subtract(eye);
			double dist = to.length();
			if (dist > range || dist <= 0.5) continue;
			double cos = to.dot(look) / dist;
			if (cos >= minCos) inCone.add(new Candidate(e, cos));
		}
		inCone.sort(Comparator.comparingDouble(c -> -c.cos()));
		for (Candidate c : inCone) {
			if (result.size() > extras) break;
			if (player.hasLineOfSight(c.entity())) result.add(c.entity());
		}
		return result;
	}

	private record Candidate(LivingEntity entity, double cos) {}

	/**
	 * The living entity closest to the crosshair inside a cone, preferring small
	 * angles over small distances. Requires line of sight.
	 */
	public static LivingEntity findTarget(Player player, double range, double coneDegrees) {
		Vec3 eye = player.getEyePosition();
		Vec3 look = player.getViewVector(1f);
		double minCos = Math.cos(Math.toRadians(coneDegrees));

		LivingEntity best = null;
		double bestScore = Double.MAX_VALUE;
		for (LivingEntity e : player.level().getEntitiesOfClass(LivingEntity.class,
				player.getBoundingBox().inflate(range), e -> Hitscan.isTargetable(player, e))) {
			Vec3 toTarget = e.getBoundingBox().getCenter().subtract(eye);
			double dist = toTarget.length();
			if (dist > range || dist < 0.5) continue;
			double cos = toTarget.scale(1.0 / dist).dot(look);
			if (cos < minCos) continue;
			// Angle dominates; distance only breaks near-ties.
			double score = Math.acos(Math.min(1.0, cos)) + dist * 0.002;
			// Line of sight is a raycast: only check mobs that would beat the best so far.
			if (score >= bestScore || !player.hasLineOfSight(e)) continue;
			bestScore = score;
			best = e;
		}
		return best;
	}
}
