package com.jesse.jessemod.mixin;

import com.jesse.jessemod.soulbound.Soulbound;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.entity.player.Player;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

/** Death: take the soulbound weapon out of the inventory before vanilla drops everything. */
@Mixin(Player.class)
public abstract class PlayerDropEquipmentMixin {
	@Inject(method = "dropEquipment", at = @At("HEAD"))
	private void jessemod$keepSoulboundWeapon(ServerLevel level, CallbackInfo ci) {
		if ((Object) this instanceof ServerPlayer player) {
			Soulbound.keepOnDeath(player, level);
		}
	}
}
