package com.jesse.jessemod.client.mixin;

import com.jesse.jessemod.client.ClientFormWheel;
import net.minecraft.client.MouseHandler;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Shadow;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

/**
 * While the form wheel is open, mouse movement steers the wheel instead of the camera:
 * the movement vanilla accumulated this frame is handed to the wheel and the turn is skipped.
 */
@Mixin(MouseHandler.class)
public abstract class MouseHandlerMixin {
	@Shadow
	private double accumulatedDX;
	@Shadow
	private double accumulatedDY;

	@Inject(method = "turnPlayer", at = @At("HEAD"), cancellable = true)
	private void jessemod$steerFormWheel(double movementTime, CallbackInfo ci) {
		if (!ClientFormWheel.isOpen()) return;
		ClientFormWheel.onMouseMoved(accumulatedDX, accumulatedDY);
		accumulatedDX = 0;
		accumulatedDY = 0;
		ci.cancel();
	}
}
