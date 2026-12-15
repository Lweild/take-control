package com.jesse.jessemod.mixin;

import com.jesse.jessemod.power.LevitationHooks;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.phys.Vec3;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Unique;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;

/**
 * While levitating, the local player has no gravity; the client controller
 * eases vertical speed toward a hover/rise/sink target instead (the same way
 * vanilla's Levitation effect replaces gravity).
 * <p>
 * Hovering, a hit doesn't move it up or down: the velocity the server sends with the knockback
 * (and an explosion's push) lands before the player's move, and the client's hover physics only
 * runs after it, so the height is held here, at the start of the move, for the first
 * {@link #HOVER_HOLD_TICKS} moves after the hit (its hurt animation and knockback arrive together, or a
 * tick apart). Only then: an Evade step-up (sent the same way) later in the hit's {@code hurtTime}
 * must still lift us onto the ledge. Sideways knockback is left alone.
 */
@Mixin(LivingEntity.class)
public abstract class LivingEntityGravityMixin {
	@Inject(method = "getEffectiveGravity", at = @At("HEAD"), cancellable = true)
	private void jessemod$noGravityWhileLevitating(CallbackInfoReturnable<Double> cir) {
		if (LevitationHooks.isLocalLevitating((LivingEntity) (Object) this)) {
			cir.setReturnValue(0.0);
		}
	}

	@Inject(method = "travel", at = @At("HEAD"))
	private void jessemod$holdHoverHeightWhenHit(Vec3 input, CallbackInfo ci) {
		LivingEntity self = (LivingEntity) (Object) this;
		double hoverY = LevitationHooks.localHoverY;
		// hurtTime is set to hurtDuration by the hit and counts down in baseTick, before this move.
		boolean justHit = self.hurtTime > 0 && self.hurtDuration - self.hurtTime <= HOVER_HOLD_TICKS;
		if (Double.isNaN(hoverY) || !justHit || !LevitationHooks.isLocalLevitating(self)) return;
		Vec3 v = self.getDeltaMovement();
		self.setDeltaMovement(v.x, Math.clamp(hoverY - self.getY(), -HOVER_HOLD_MAX_SPEED, HOVER_HOLD_MAX_SPEED), v.z);
	}

	/** Most the hold moves a tick, if a hit lands while the hover is still settling (the hover's own pull is 0.2). */
	@Unique
	private static final double HOVER_HOLD_MAX_SPEED = 0.2;
	/**
	 * Moves after a hit that the height is held for. A step-up that lands in them is lost, but the
	 * server re-sends it until it sees us rise ({@code EvadeAbility.stepUp}), so the dash still gets over.
	 */
	@Unique
	private static final int HOVER_HOLD_TICKS = 2;
}
