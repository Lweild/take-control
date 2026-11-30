package com.jesse.jessemod.mixin;

import com.jesse.jessemod.ability.ShieldAbility;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.InteractionResult;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.context.UseOnContext;
import net.minecraft.world.level.Level;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;

/**
 * No item use under the Shield: eating, drinking, bows, the Service Weapon's aim, placing blocks,
 * buckets, name tags... Runs on both sides, so the client doesn't even predict the use.
 * (Opening doors and chests isn't using an item: see {@code BlockStateUseItemMixin}.)
 */
@Mixin(ItemStack.class)
public abstract class ItemStackShieldMixin {
	@Inject(method = "use", at = @At("HEAD"), cancellable = true)
	private void jessemod$noUseUnderShield(Level level, Player player, InteractionHand hand, CallbackInfoReturnable<InteractionResult> cir) {
		if (ShieldAbility.refuseIfShielded(player)) cir.setReturnValue(InteractionResult.FAIL);
	}

	@Inject(method = "useOn", at = @At("HEAD"), cancellable = true)
	private void jessemod$noUseOnUnderShield(UseOnContext context, CallbackInfoReturnable<InteractionResult> cir) {
		if (context.getPlayer() != null && ShieldAbility.refuseIfShielded(context.getPlayer())) {
			cir.setReturnValue(InteractionResult.FAIL);
		}
	}

	@Inject(method = "interactLivingEntity", at = @At("HEAD"), cancellable = true)
	private void jessemod$noUseOnMobUnderShield(Player player, LivingEntity target, InteractionHand hand,
												 CallbackInfoReturnable<InteractionResult> cir) {
		if (ShieldAbility.refuseIfShielded(player)) cir.setReturnValue(InteractionResult.FAIL);
	}
}
