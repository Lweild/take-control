package com.jesse.jessemod.client.mixin;

import com.jesse.jessemod.item.ServiceWeaponItem;
import com.jesse.jessemod.power.PowerConfig;
import com.jesse.jessemod.skill.SkillManager;
import com.llamalad7.mixinextras.injector.ModifyExpressionValue;
import net.minecraft.client.player.AbstractClientPlayer;
import net.minecraft.world.entity.ai.attributes.AttributeInstance;
import net.minecraft.world.entity.ai.attributes.AttributeModifier;
import net.minecraft.world.entity.ai.attributes.Attributes;
import net.minecraft.util.Mth;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;

/**
 * Field of view: aiming the Service Weapon (right-click held) zooms in, the same hook the bow uses,
 * and the skill tree's speed bonus doesn't widen it.
 */
@Mixin(AbstractClientPlayer.class)
public abstract class AbstractClientPlayerFovMixin {
	/**
	 * Vanilla widens the view with the movement speed attribute. The speed skill multiplies the
	 * total (ADD_MULTIPLIED_TOTAL), so dividing by the same factor removes just its share: sprinting,
	 * Speed potions and the like still change the FOV as usual.
	 */
	@ModifyExpressionValue(method = "getFieldOfViewModifier", at = @At(value = "INVOKE",
			target = "Lnet/minecraft/client/player/AbstractClientPlayer;getAttributeValue(Lnet/minecraft/core/Holder;)D"))
	private double jessemod$ignoreSkillSpeed(double speed) {
		AttributeInstance instance = ((AbstractClientPlayer) (Object) this).getAttribute(Attributes.MOVEMENT_SPEED);
		AttributeModifier skill = instance == null ? null : instance.getModifier(SkillManager.SPEED_MODIFIER);
		if (skill == null || skill.operation() != AttributeModifier.Operation.ADD_MULTIPLIED_TOTAL) return speed;
		return speed / (1.0 + skill.amount());
	}

	@Inject(method = "getFieldOfViewModifier", at = @At("RETURN"), cancellable = true)
	private void jessemod$aimZoom(boolean firstPerson, float fovEffectScale, CallbackInfoReturnable<Float> cir) {
		AbstractClientPlayer self = (AbstractClientPlayer) (Object) this;
		if (self.isUsingItem() && ServiceWeaponItem.isWeapon(self.getUseItem())) {
			// Respect the "FOV Effects" accessibility slider.
			cir.setReturnValue(cir.getReturnValue() * Mth.lerp(fovEffectScale, 1f, PowerConfig.AIM_FOV_MULTIPLIER));
		}
	}
}
