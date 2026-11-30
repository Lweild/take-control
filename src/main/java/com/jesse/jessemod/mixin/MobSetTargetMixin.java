package com.jesse.jessemod.mixin;

import com.jesse.jessemod.ability.SeizeAbility;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.Mob;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

/**
 * Last line of defence for Seize: whatever AI path tries it (retaliation after
 * friendly fire, vanilla goals re-added by other mods...), a seized mob can never
 * target its owner or a fellow ally.
 */
@Mixin(Mob.class)
public abstract class MobSetTargetMixin {
	@Inject(method = "setTarget", at = @At("HEAD"), cancellable = true)
	private void jessemod$keepSeizedLoyal(LivingEntity target, CallbackInfo ci) {
		if (target != null && SeizeAbility.areFriendly((Mob) (Object) this, target)) {
			ci.cancel();
		}
	}
}
