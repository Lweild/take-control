package com.jesse.jessemod.mixin;

import com.jesse.jessemod.ability.LaunchAbility;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.server.players.PlayerList;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

/**
 * Logout: settle the player's Launch objects before vanilla saves them (remove() saves first thing),
 * so a block taken from the inventory is back in the saved inventory.
 */
@Mixin(PlayerList.class)
public abstract class PlayerListMixin {
	@Inject(method = "remove", at = @At("HEAD"))
	private void jessemod$settleLaunchObjects(ServerPlayer player, CallbackInfo ci) {
		LaunchAbility.settleAll(player, player.level());
	}
}
