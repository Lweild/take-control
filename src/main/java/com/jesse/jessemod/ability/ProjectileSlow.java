package com.jesse.jessemod.ability;

import com.jesse.jessemod.mixin.AbstractArrowAccessor;
import com.jesse.jessemod.skill.SkillTree;
import net.minecraft.core.particles.ParticleTypes;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.projectile.Projectile;
import net.minecraft.world.entity.projectile.arrow.AbstractArrow;
import net.minecraft.world.entity.projectile.hurtingprojectile.AbstractHurtingProjectile;
import net.minecraft.world.phys.Vec3;

import java.util.Collections;
import java.util.Set;
import java.util.WeakHashMap;

/**
 * Defensive skill: any projectile that comes within {@link #RADIUS} blocks of the middle of the
 * player's body slows down by {@link SkillTree#projectileSlow}, whichever way it is flying (at the
 * player, past them or away). Each projectile is slowed once, by whoever it reaches first. Arrows
 * flying at the player keep their damage: vanilla scales arrow damage with speed, so their base
 * damage goes up by as much as their speed went down. Arrows only passing through the field don't
 * get that: the boost is permanent and gravity speeds a slowed arrow back up, so one aimed at
 * something else would land with many times its normal damage. They just hit softer.
 *
 * <p>Runs at the end of the server tick, after projectiles have moved, so it tests the stretch a
 * projectile covered this tick (old position to current one) against the sphere: a fast shot
 * passing alongside can't hop over the field between two ticks.
 */
public final class ProjectileSlow {
	private ProjectileSlow() {}

	/** Field radius, from the centre of the player's bounding box. */
	static final double RADIUS = 10.0;
	/**
	 * Farthest a projectile is assumed to fly in one tick (a full bow / crossbow shot is ~3). Widens
	 * the entity search so a shot that crossed the field this tick is still found; a longer step is
	 * treated as a teleport (or a never-ticked projectile whose old position isn't set yet) and only
	 * its current position counts.
	 */
	private static final double MAX_TRAVEL = 8.0;
	/** An arrow "flies at you" (and keeps its damage) if its line passes this close to the middle of your body. */
	private static final double AIM_TOLERANCE = 1.6;

	/** Projectiles already slowed (server thread only; weak so removed entities are forgotten). */
	private static final Set<Projectile> SLOWED = Collections.newSetFromMap(new WeakHashMap<>());

	public static void tick(ServerPlayer player) {
		float slow = SkillTree.projectileSlow(player);
		if (slow <= 0f || player.isSpectator() || !player.isAlive()) return;
		Vec3 center = player.getBoundingBox().getCenter();
		for (Projectile projectile : player.level().getEntitiesOfClass(Projectile.class,
				player.getBoundingBox().inflate(RADIUS + MAX_TRAVEL), p -> isInField(player, p, center))) {
			slow(player, projectile, 1f - slow, center);
		}
	}

	private static boolean isInField(ServerPlayer player, Projectile projectile, Vec3 center) {
		if (!projectile.isAlive() || SLOWED.contains(projectile)) return false;
		Entity owner = projectile.getOwner();
		if (owner == player || (owner != null && SeizeAbility.isAllyOf(owner, player))) return false;
		if (projectile.getDeltaMovement().length() < 0.05) return false; // lying still (a stuck arrow) or nearly so
		Vec3 now = projectile.position();
		Vec3 before = projectile.oldPosition();
		if (projectile.tickCount == 0 || before.distanceToSqr(now) > MAX_TRAVEL * MAX_TRAVEL) before = now;
		return distanceSqrToSegment(center, before, now) <= RADIUS * RADIUS;
	}

	/** Squared distance from {@code point} to the segment {@code a}-{@code b}. */
	static double distanceSqrToSegment(Vec3 point, Vec3 a, Vec3 b) {
		Vec3 ab = b.subtract(a);
		double lengthSqr = ab.lengthSqr();
		if (lengthSqr < 1.0E-9) return point.distanceToSqr(a);
		double t = Math.clamp(point.subtract(a).dot(ab) / lengthSqr, 0.0, 1.0);
		return point.distanceToSqr(a.add(ab.scale(t)));
	}

	/** Whether the projectile's straight line ahead passes within {@link #AIM_TOLERANCE} of {@code center}. */
	private static boolean isAimedAt(Projectile projectile, Vec3 center) {
		Vec3 vel = projectile.getDeltaMovement();
		double speed = vel.length();
		if (speed < 1.0E-6) return false;
		Vec3 dir = vel.scale(1.0 / speed);
		Vec3 toCenter = center.subtract(projectile.position());
		double along = toCenter.dot(dir);
		if (along <= 0.0) return false; // flying away
		return toCenter.subtract(dir.scale(along)).lengthSqr() <= AIM_TOLERANCE * AIM_TOLERANCE;
	}

	private static void slow(ServerPlayer player, Projectile projectile, float keep, Vec3 center) {
		// Only arrows flying at the player keep their damage (see the class comment).
		boolean compensate = projectile instanceof AbstractArrow && keep > 0f && isAimedAt(projectile, center);
		SLOWED.add(projectile);
		projectile.setDeltaMovement(projectile.getDeltaMovement().scale(keep));
		if (projectile instanceof AbstractHurtingProjectile hurting) {
			// Fireballs and friends accelerate on their own; slow that too or they'd speed right back up.
			hurting.accelerationPower *= keep;
		}
		if (compensate && projectile instanceof AbstractArrow arrow) {
			arrow.setBaseDamage(((AbstractArrowAccessor) arrow).jessemod$getBaseDamage() / keep);
		}
		// Send the new velocity to clients now, not at the next position sync.
		projectile.hurtMarked = true;
		player.level().sendParticles(ParticleTypes.REVERSE_PORTAL, projectile.getX(), projectile.getY(), projectile.getZ(),
				6, 0.1, 0.1, 0.1, 0.02);
	}
}
