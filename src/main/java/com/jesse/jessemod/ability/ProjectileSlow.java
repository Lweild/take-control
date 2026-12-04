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
 * Defensive skill: projectiles flying at the player slow down by {@link SkillTree#projectileSlow}
 * once they come within {@link #RADIUS} blocks. Each projectile is slowed once, by whoever it
 * reaches first. Arrows keep their damage: vanilla scales arrow damage with speed, so their base
 * damage goes up by as much as their speed went down.
 */
public final class ProjectileSlow {
	private ProjectileSlow() {}

	private static final double RADIUS = 8.0;
	/** A projectile "flies at you" if its line passes this close to the middle of your body. */
	private static final double AIM_TOLERANCE = 1.6;

	/** Projectiles already slowed (server thread only; weak so removed entities are forgotten). */
	private static final Set<Projectile> SLOWED = Collections.newSetFromMap(new WeakHashMap<>());

	public static void tick(ServerPlayer player) {
		float slow = SkillTree.projectileSlow(player);
		if (slow <= 0f || player.isSpectator() || !player.isAlive()) return;
		Vec3 center = player.getBoundingBox().getCenter();
		for (Projectile projectile : player.level().getEntitiesOfClass(Projectile.class,
				player.getBoundingBox().inflate(RADIUS), p -> isIncoming(player, p, center))) {
			slow(player, projectile, 1f - slow);
		}
	}

	private static boolean isIncoming(ServerPlayer player, Projectile projectile, Vec3 center) {
		if (!projectile.isAlive() || SLOWED.contains(projectile)) return false;
		Entity owner = projectile.getOwner();
		if (owner == player || (owner != null && SeizeAbility.isAllyOf(owner, player))) return false;
		Vec3 vel = projectile.getDeltaMovement();
		double speed = vel.length();
		if (speed < 0.05) return false; // lying still (a stuck arrow) or nearly so
		Vec3 dir = vel.scale(1.0 / speed);
		Vec3 toPlayer = center.subtract(projectile.position());
		double along = toPlayer.dot(dir);
		if (along <= 0.0) return false; // flying away
		// Closest the projectile's straight line gets to the player's middle.
		return toPlayer.subtract(dir.scale(along)).lengthSqr() <= AIM_TOLERANCE * AIM_TOLERANCE;
	}

	private static void slow(ServerPlayer player, Projectile projectile, float keep) {
		SLOWED.add(projectile);
		projectile.setDeltaMovement(projectile.getDeltaMovement().scale(keep));
		if (projectile instanceof AbstractHurtingProjectile hurting) {
			// Fireballs and friends accelerate on their own; slow that too or they'd speed right back up.
			hurting.accelerationPower *= keep;
		}
		if (projectile instanceof AbstractArrow arrow && keep > 0f) {
			arrow.setBaseDamage(((AbstractArrowAccessor) arrow).jessemod$getBaseDamage() / keep);
		}
		// Send the new velocity to clients now, not at the next position sync.
		projectile.hurtMarked = true;
		player.level().sendParticles(ParticleTypes.REVERSE_PORTAL, projectile.getX(), projectile.getY(), projectile.getZ(),
				6, 0.1, 0.1, 0.1, 0.02);
	}
}
