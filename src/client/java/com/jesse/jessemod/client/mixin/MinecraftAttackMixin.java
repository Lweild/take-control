package com.jesse.jessemod.client.mixin;

import com.jesse.jessemod.client.ClientAbilityController;
import com.jesse.jessemod.client.ClientPowerState;
import com.jesse.jessemod.client.ClientWeaponController;
import com.jesse.jessemod.item.ServiceWeaponItem;
import net.minecraft.client.Minecraft;
import net.minecraft.client.player.LocalPlayer;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;

/**
 * With the Service Weapon in the main hand, left-click is the trigger:
 * no punching, no block breaking.
 */
@Mixin(Minecraft.class)
public abstract class MinecraftAttackMixin {
	private static boolean jessemod$armed(Minecraft mc) {
		LocalPlayer player = mc.player;
		return player != null && ServiceWeaponItem.isWeapon(player.getMainHandItem());
	}

	/**
	 * Grab attack clicks first. Vanilla throws them away while an item is being used,
	 * and right-click aiming *is* using the item, so firing while aiming needs this.
	 */
	@Inject(method = "handleKeybinds", at = @At("HEAD"))
	private void jessemod$captureTrigger(CallbackInfo ci) {
		Minecraft mc = (Minecraft) (Object) this;
		if (!jessemod$armed(mc)) return;
		int clicks = 0;
		while (mc.options.keyAttack.consumeClick()) clicks++;
		if (clicks > 0) ClientWeaponController.onAttackClicks(clicks);
	}

	/** While holding Launch objects, right-click adds another one instead of using items/blocks. */
	@Inject(method = "handleKeybinds", at = @At("HEAD"))
	private void jessemod$captureAddObject(CallbackInfo ci) {
		Minecraft mc = (Minecraft) (Object) this;
		if (mc.player == null || !ClientPowerState.isHoldingBlock()) return;
		int clicks = 0;
		while (mc.options.keyUse.consumeClick()) clicks++;
		if (clicks > 0) ClientAbilityController.onAddObjectClicks(clicks);
	}

	@Inject(method = "startUseItem", at = @At("HEAD"), cancellable = true)
	private void jessemod$noUseWhileHolding(CallbackInfo ci) {
		if (((Minecraft) (Object) this).player != null && ClientPowerState.isHoldingBlock()) ci.cancel();
	}

	@Inject(method = "startAttack", at = @At("HEAD"), cancellable = true)
	private void jessemod$noMelee(CallbackInfoReturnable<Boolean> cir) {
		if (jessemod$armed((Minecraft) (Object) this)) cir.setReturnValue(false);
	}

	@Inject(method = "continueAttack", at = @At("HEAD"), cancellable = true)
	private void jessemod$noMining(boolean attackDown, CallbackInfo ci) {
		if (jessemod$armed((Minecraft) (Object) this)) ci.cancel();
	}
}
