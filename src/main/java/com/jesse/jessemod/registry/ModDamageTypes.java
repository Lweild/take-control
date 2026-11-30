package com.jesse.jessemod.registry;

import com.jesse.jessemod.JesseMod;
import net.minecraft.core.Holder;
import net.minecraft.core.registries.Registries;
import net.minecraft.resources.ResourceKey;
import net.minecraft.world.damagesource.DamageSource;
import net.minecraft.world.damagesource.DamageType;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.level.Level;

import java.util.Optional;

/**
 * Custom damage types (defined in data/jessemod/damage_type/*.json) so deaths get
 * their own messages. Falls back to vanilla sources if the data pack is missing.
 */
public final class ModDamageTypes {
	private ModDamageTypes() {}

	public static final ResourceKey<DamageType> SERVICE_WEAPON = ResourceKey.create(Registries.DAMAGE_TYPE, JesseMod.id("service_weapon"));
	public static final ResourceKey<DamageType> LAUNCH = ResourceKey.create(Registries.DAMAGE_TYPE, JesseMod.id("launch"));

	public static DamageSource weapon(Level level, Player shooter) {
		return lookup(level, SERVICE_WEAPON)
				.map(type -> new DamageSource(type, shooter))
				.orElseGet(() -> level.damageSources().playerAttack(shooter));
	}

	public static DamageSource launch(Level level, Entity projectile, Entity owner) {
		return lookup(level, LAUNCH)
				.map(type -> new DamageSource(type, projectile, owner))
				.orElseGet(() -> level.damageSources().thrown(projectile, owner));
	}

	private static Optional<? extends Holder<DamageType>> lookup(Level level, ResourceKey<DamageType> key) {
		return level.registryAccess().lookupOrThrow(Registries.DAMAGE_TYPE).get(key);
	}
}
