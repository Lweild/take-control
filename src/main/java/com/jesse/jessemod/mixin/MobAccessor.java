package com.jesse.jessemod.mixin;

import net.minecraft.world.entity.Mob;
import net.minecraft.world.entity.ai.goal.GoalSelector;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.gen.Accessor;

/** Exposes a mob's protected goal selectors so Seize can rewrite its AI. */
@Mixin(Mob.class)
public interface MobAccessor {
	@Accessor("goalSelector")
	GoalSelector jessemod$getGoalSelector();

	@Accessor("targetSelector")
	GoalSelector jessemod$getTargetSelector();
}
