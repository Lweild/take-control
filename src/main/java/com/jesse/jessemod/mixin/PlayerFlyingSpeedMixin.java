package com.jesse.jessemod.mixin;

import com.jesse.jessemod.power.LevitationHooks;
import com.jesse.jessemod.power.PowerConfig;
import net.minecraft.world.entity.player.Player;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;

/** Slightly better air control while levitating, so hovering isn't a slow drift. */
@Mixin(Player.class)
public abstract class PlayerFlyingSpeedMixin {
	@Inject(method = "getFlyingSpeed", at = @At("HEAD"), cancellable = true)
	private void jessemod$levitationAirControl(CallbackInfoReturnable<Float> cir) {
		Player self = (Player) (Object) this;
		if (LevitationHooks.isLocalLevitating(self)) {
			// A Ground Slam dive replays its planned path exactly: movement keys must not nudge it off
			// (a nudge onto a ledge's lip landed the slam there, short of the ring).
			if (LevitationHooks.localPlayerSlamming) {
				cir.setReturnValue(0f);
				return;
			}
			cir.setReturnValue(self.isSprinting() ? PowerConfig.LEVITATE_AIR_SPEED_SPRINT : PowerConfig.LEVITATE_AIR_SPEED);
		}
	}
}
