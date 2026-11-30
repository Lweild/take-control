package com.jesse.jessemod.mixin;

import com.jesse.jessemod.power.LevitationHooks;
import net.minecraft.world.entity.LivingEntity;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;

/**
 * While levitating, the local player has no gravity; the client controller
 * eases vertical speed toward a hover/rise/sink target instead (the same way
 * vanilla's Levitation effect replaces gravity).
 */
@Mixin(LivingEntity.class)
public abstract class LivingEntityGravityMixin {
	@Inject(method = "getEffectiveGravity", at = @At("HEAD"), cancellable = true)
	private void jessemod$noGravityWhileLevitating(CallbackInfoReturnable<Double> cir) {
		if (LevitationHooks.isLocalLevitating((LivingEntity) (Object) this)) {
			cir.setReturnValue(0.0);
		}
	}
}
