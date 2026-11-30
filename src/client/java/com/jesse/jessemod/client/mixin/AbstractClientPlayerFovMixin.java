package com.jesse.jessemod.client.mixin;

import com.jesse.jessemod.item.ServiceWeaponItem;
import com.jesse.jessemod.power.PowerConfig;
import net.minecraft.client.player.AbstractClientPlayer;
import net.minecraft.util.Mth;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;

/** Aiming the Service Weapon (right-click held) zooms in, the same hook the bow uses. */
@Mixin(AbstractClientPlayer.class)
public abstract class AbstractClientPlayerFovMixin {
	@Inject(method = "getFieldOfViewModifier", at = @At("RETURN"), cancellable = true)
	private void jessemod$aimZoom(boolean firstPerson, float fovEffectScale, CallbackInfoReturnable<Float> cir) {
		AbstractClientPlayer self = (AbstractClientPlayer) (Object) this;
		if (self.isUsingItem() && ServiceWeaponItem.isWeapon(self.getUseItem())) {
			// Respect the "FOV Effects" accessibility slider.
			cir.setReturnValue(cir.getReturnValue() * Mth.lerp(fovEffectScale, 1f, PowerConfig.AIM_FOV_MULTIPLIER));
		}
	}
}
