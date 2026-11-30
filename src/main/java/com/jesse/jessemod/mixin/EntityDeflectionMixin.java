package com.jesse.jessemod.mixin;

import com.jesse.jessemod.ability.EvadeAbility;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.projectile.Projectile;
import net.minecraft.world.entity.projectile.ProjectileDeflection;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;

/**
 * Parry vs projectiles: vanilla asks the hit entity how to deflect a projectile before it
 * deals any damage (breezes use this for wind charges). A parrying player sends it back.
 */
@Mixin(Entity.class)
public abstract class EntityDeflectionMixin {
	@Inject(method = "deflection", at = @At("HEAD"), cancellable = true)
	private void jessemod$parryProjectile(Projectile projectile, CallbackInfoReturnable<ProjectileDeflection> cir) {
		if ((Object) this instanceof ServerPlayer player && EvadeAbility.isParrying(player)) {
			cir.setReturnValue(EvadeAbility.parryProjectile(player));
		}
	}
}
