package com.jesse.jessemod.mixin;

import com.jesse.jessemod.ability.EvadeAbility;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.EntityReference;
import net.minecraft.world.entity.projectile.Projectile;
import net.minecraft.world.entity.projectile.ProjectileDeflection;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;

/**
 * A parried projectile becomes the parrying player's. Vanilla's {@code deflect} sets the owner it
 * was given (the old one, for a hit entity's deflection) after running the deflection, so this
 * has to come after it.
 */
@Mixin(Projectile.class)
public abstract class ProjectileDeflectMixin {
	@Inject(method = "deflect", at = @At("RETURN"))
	private void jessemod$parriedShotIsThePlayers(ProjectileDeflection deflection, Entity deflector,
			EntityReference<Entity> owner, boolean byAttack, CallbackInfoReturnable<Boolean> cir) {
		Projectile self = (Projectile) (Object) this;
		if (deflection instanceof EvadeAbility.ParryDeflection parry && !self.level().isClientSide()) {
			self.setOwner(parry.player());
		}
	}
}
