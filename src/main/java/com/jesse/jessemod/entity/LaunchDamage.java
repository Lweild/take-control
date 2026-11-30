package com.jesse.jessemod.entity;

import com.jesse.jessemod.power.PowerConfig;
import com.jesse.jessemod.registry.ModTags;
import net.minecraft.core.BlockPos;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.level.BlockGetter;
import net.minecraft.world.level.block.state.BlockState;

/**
 * How hard a launched object hits. Dense things (the {@code jessemod:dense_launchables}
 * block / entity tags: obsidian, anvils, iron golems, ravagers, endermen, wardens...)
 * hit far harder than ordinary debris or bodies.
 */
public final class LaunchDamage {
	private LaunchDamage() {}

	public static boolean isDense(BlockState state) {
		return state.is(ModTags.DENSE_BLOCKS);
	}

	public static boolean isDense(EntityType<?> type) {
		return BuiltInRegistries.ENTITY_TYPE.wrapAsHolder(type).is(ModTags.DENSE_MOBS);
	}

	public static float forBlock(BlockGetter level, BlockPos pos, BlockState state) {
		if (isDense(state)) return PowerConfig.LAUNCH_DENSE_DAMAGE;
		float hardness = Math.max(0f, state.getDestroySpeed(level, pos));
		return PowerConfig.LAUNCH_BASE_DAMAGE + Math.min(hardness, PowerConfig.LAUNCH_HARDNESS_DAMAGE_CAP);
	}

	public static float forMob(EntityType<?> type) {
		return isDense(type) ? PowerConfig.LAUNCH_DENSE_DAMAGE : PowerConfig.LAUNCH_MOB_DAMAGE;
	}
}
