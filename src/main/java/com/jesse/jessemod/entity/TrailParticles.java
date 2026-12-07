package com.jesse.jessemod.entity;

import net.minecraft.core.particles.ParticleOptions;

/**
 * Lets common entity code spawn client particles that live as long as it says and can be removed
 * early. Vanilla's {@code Level.addParticle} gives no handle and its own short lifetime, so a long
 * trail would fade behind the round before it lands. The client sets {@link #spawner} at init; on
 * a dedicated server it stays null and nothing is spawned.
 */
public final class TrailParticles {
	@FunctionalInterface
	public interface Spawner {
		/** Spawns a still particle living {@code lifetime} ticks; returns what removes it, or null if none was made. */
		Runnable spawn(ParticleOptions particle, double x, double y, double z, int lifetime);
	}

	public static Spawner spawner;

	private TrailParticles() {}
}
