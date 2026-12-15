package com.jesse.jessemod.registry;

import com.jesse.jessemod.JesseMod;
import net.minecraft.core.registries.Registries;
import net.minecraft.tags.TagKey;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.level.block.Block;

/**
 * Data-driven lists (see data/jessemod/tags/...). Add entries there, or in a
 * data pack, to make more blocks or mobs count as "dense" for Launch, or more projectiles catchable.
 */
public final class ModTags {
	private ModTags() {}

	/** Heavy blocks that hit much harder when launched. */
	public static final TagKey<Block> DENSE_BLOCKS = TagKey.create(Registries.BLOCK, JesseMod.id("dense_launchables"));

	/** Heavy creatures whose bodies hit much harder when launched. */
	public static final TagKey<EntityType<?>> DENSE_MOBS = TagKey.create(Registries.ENTITY_TYPE, JesseMod.id("dense_launchables"));

	/**
	 * What Launch can catch out of the air (with the Catch skill): projectiles, plus lit TNT
	 * ({@code minecraft:tnt}, the only non-projectile entry that counts).
	 */
	public static final TagKey<EntityType<?>> LAUNCHABLE_PROJECTILES = TagKey.create(Registries.ENTITY_TYPE, JesseMod.id("launchable_projectiles"));
}
