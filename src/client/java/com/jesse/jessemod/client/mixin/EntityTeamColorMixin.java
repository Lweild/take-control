package com.jesse.jessemod.client.mixin;

import com.jesse.jessemod.client.ClientAbilityController;
import net.minecraft.world.entity.Entity;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;

/** Glow outline colour comes from the team colour: Launch targets orange-red, seized mobs blue. */
@Mixin(Entity.class)
public abstract class EntityTeamColorMixin {
	@Inject(method = "getTeamColor", at = @At("HEAD"), cancellable = true)
	private void jessemod$glowColor(CallbackInfoReturnable<Integer> cir) {
		int color = ClientAbilityController.glowColor((Entity) (Object) this);
		if (color != -1) {
			cir.setReturnValue(color);
		}
	}
}
