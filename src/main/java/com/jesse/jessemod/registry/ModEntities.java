package com.jesse.jessemod.registry;

import com.jesse.jessemod.JesseMod;
import com.jesse.jessemod.entity.ChargeRoundEntity;
import com.jesse.jessemod.entity.LaunchedBlockEntity;
import net.minecraft.core.Registry;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.core.registries.Registries;
import net.minecraft.resources.ResourceKey;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.entity.MobCategory;

public final class ModEntities {
	private ModEntities() {}

	/** A block ripped out of the world by Launch: held in front of the player, then thrown. */
	public static final EntityType<LaunchedBlockEntity> LAUNCHED_BLOCK = register("launched_block",
			EntityType.Builder.<LaunchedBlockEntity>of(LaunchedBlockEntity::new, MobCategory.MISC)
					.sized(0.98f, 0.98f)
					.clientTrackingRange(10)
					// Sync every tick: it follows the player's view closely.
					.updateInterval(1)
					.noSave()
					.noSummon());

	/** Explosive homing round fired by the Charge form. */
	public static final EntityType<ChargeRoundEntity> CHARGE_ROUND = register("charge_round",
			EntityType.Builder.<ChargeRoundEntity>of(ChargeRoundEntity::new, MobCategory.MISC)
					.sized(0.3f, 0.3f)
					.clientTrackingRange(8)
					.updateInterval(1)
					.noSave()
					.noSummon());

	private static <T extends Entity> EntityType<T> register(String name, EntityType.Builder<T> builder) {
		ResourceKey<EntityType<?>> key = ResourceKey.create(Registries.ENTITY_TYPE, JesseMod.id(name));
		return Registry.register(BuiltInRegistries.ENTITY_TYPE, key, builder.build(key));
	}

	public static void init() {}
}
