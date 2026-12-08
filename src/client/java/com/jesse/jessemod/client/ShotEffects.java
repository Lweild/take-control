package com.jesse.jessemod.client;

import com.jesse.jessemod.item.WeaponFiring;
import com.jesse.jessemod.network.ModPayloads;
import net.minecraft.client.multiplayer.ClientLevel;
import net.minecraft.util.RandomSource;
import net.minecraft.world.phys.Vec3;

/**
 * Draws hitscan shots the server reports ({@link ModPayloads.Shot}): the same particles the server
 * used to send one packet at a time, spawned here from a single packet. Particles farther than
 * vanilla's 32 blocks from the camera are skipped by the particle engine, as before.
 */
public final class ShotEffects {
	private ShotEffects() {}

	/** The first trail particle sits this far from the muzzle, clear of the gun model. */
	private static final double TRAIL_START = 0.4;
	/** Spread of the impact particles around the end point (Gaussian, per axis). */
	private static final double IMPACT_SPREAD = 0.05;

	public static void draw(ClientLevel level, ModPayloads.Shot shot) {
		WeaponFiring.ShotLook look = WeaponFiring.shotLook(shot.form());
		if (level == null || look == null) return;
		Vec3 muzzle = shot.muzzle();
		RandomSource random = level.getRandom();
		for (Vec3 end : shot.ends()) {
			Vec3 delta = end.subtract(muzzle);
			double len = delta.length();
			if (len >= 1.0E-3) {
				Vec3 unit = delta.scale(1.0 / len);
				for (double d = TRAIL_START; d < len; d += look.step()) {
					level.addParticle(look.trail(), false, false,
							muzzle.x + unit.x * d, muzzle.y + unit.y * d, muzzle.z + unit.z * d, 0, 0, 0);
				}
			}
			// Like a vanilla particle packet with a count: Gaussian offsets and velocities.
			for (int i = 0; i < look.impactCount(); i++) {
				level.addParticle(look.impact(), false, false,
						end.x + random.nextGaussian() * IMPACT_SPREAD,
						end.y + random.nextGaussian() * IMPACT_SPREAD,
						end.z + random.nextGaussian() * IMPACT_SPREAD,
						random.nextGaussian() * look.impactSpeed(),
						random.nextGaussian() * look.impactSpeed(),
						random.nextGaussian() * look.impactSpeed());
			}
		}
	}
}
