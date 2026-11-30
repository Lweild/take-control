package com.jesse.jessemod.mixin;

import com.jesse.jessemod.ability.ShieldAbility;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.InteractionResult;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.state.BlockBehaviour;
import net.minecraft.world.phys.BlockHitResult;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;

/**
 * Under the Shield, a block treats your held item as an empty hand: doors, chests and levers
 * still work, but filling a cauldron or putting a disc in a jukebox doesn't. Vanilla then falls
 * back to the item's own {@code useOn}, which {@code ItemStackShieldMixin} refuses.
 */
@Mixin(BlockBehaviour.BlockStateBase.class)
public abstract class BlockStateUseItemMixin {
	@Inject(method = "useItemOn", at = @At("HEAD"), cancellable = true)
	private void jessemod$emptyHandUnderShield(ItemStack stack, Level level, Player player, InteractionHand hand,
											   BlockHitResult hit, CallbackInfoReturnable<InteractionResult> cir) {
		if (!stack.isEmpty() && ShieldAbility.isShielded(player)) cir.setReturnValue(InteractionResult.TRY_WITH_EMPTY_HAND);
	}
}
