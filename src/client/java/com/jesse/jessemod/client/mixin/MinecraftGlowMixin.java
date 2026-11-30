package com.jesse.jessemod.client.mixin;

import com.jesse.jessemod.client.ClientAbilityController;
import net.minecraft.client.Minecraft;
import net.minecraft.world.entity.Entity;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;

/**
 * Client-side glow (nothing is changed on the server): the mob(s) held Launch objects will fly at,
 * and every seized mob.
 */
@Mixin(Minecraft.class)
public abstract class MinecraftGlowMixin {
	@Inject(method = "shouldEntityAppearGlowing", at = @At("HEAD"), cancellable = true)
	private void jessemod$glow(Entity entity, CallbackInfoReturnable<Boolean> cir) {
		if (ClientAbilityController.glowColor(entity) != -1) {
			cir.setReturnValue(true);
		}
	}
}
