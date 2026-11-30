package com.jesse.jessemod.mixin;

import net.minecraft.world.entity.LivingEntity;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.gen.Accessor;

/** The damage of the last hit taken, which vanilla's hurt cooldown compares new hits against (the Shield keeps it up to date). */
@Mixin(LivingEntity.class)
public interface LivingEntityAccessor {
	@Accessor("lastHurt")
	float jessemod$getLastHurt();

	@Accessor("lastHurt")
	void jessemod$setLastHurt(float lastHurt);
}
