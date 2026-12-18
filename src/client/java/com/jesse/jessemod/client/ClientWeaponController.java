package com.jesse.jessemod.client;

import com.jesse.jessemod.ability.ShieldAbility;
import com.jesse.jessemod.item.ServiceWeaponItem;
import com.jesse.jessemod.network.ModPayloads;
import com.jesse.jessemod.power.Unlock;
import com.jesse.jessemod.power.Unlocks;
import com.jesse.jessemod.skill.SkillTree;
import com.jesse.jessemod.soulbound.Soulbound;
import com.jesse.jessemod.power.WeaponForm;
import net.fabricmc.fabric.api.client.networking.v1.ClientPlayNetworking;
import net.minecraft.client.Minecraft;
import net.minecraft.client.player.LocalPlayer;
import net.minecraft.world.item.ItemStack;

/**
 * Turns the attack button into a trigger while the Service Weapon is in the main
 * hand: sends press/release to the server and tracks charge time for the HUD.
 * Vanilla melee/mining is suppressed by {@code MinecraftAttackMixin}.
 * <p>
 * Charge time mirrors the server's rules exactly (see {@code WeaponFiring}): a form
 * switch ends the hold, and charged forms only build charge once the previous
 * shot's recovery is over, so the HUD never shows a charge the server won't honour.
 */
public final class ClientWeaponController {
	private ClientWeaponController() {}

	private static int pendingClicks;
	private static boolean triggerHeld;
	/** Ticks of *charge* built (charged forms) or ticks held (others). */
	private static int triggerTicks;
	private static WeaponForm pressForm = WeaponForm.GRIP;
	/** Client mirror of the server's post-shot recovery for Pierce/Charge. */
	private static int recovery;

	/** Attack clicks captured before vanilla could consume them (it discards them while aiming). */
	public static void onAttackClicks(int clicks) {
		pendingClicks += clicks;
	}

	public static boolean isTriggerHeld() {
		return triggerHeld;
	}

	public static int triggerTicks() {
		return triggerTicks;
	}

	/** The form the current hold started in (the HUD only shows charge for that form). */
	public static WeaponForm pressForm() {
		return pressForm;
	}

	public static void tick(Minecraft mc, LocalPlayer player) {
		if (recovery > 0) recovery--;
		ItemStack main = player.getMainHandItem();
		// No firing while picking a form on the wheel, or under the Shield.
		boolean shielded = ShieldAbility.restricts(player);
		boolean armed = ServiceWeaponItem.isWeapon(main) && !ClientFormWheel.isOpen()
				&& mc.gui.screen() == null && !player.isSpectator() && player.isAlive() && !shielded;
		// Soulbound: someone else's weapon doesn't fire for you (the server refuses too).
		if (armed && !Soulbound.canUse(player, main)) {
			if (pendingClicks > 0) Soulbound.refuseIfNotOwner(player, main);
			armed = false;
		}
		// A form this player hasn't unlocked (stack from someone else, /give...) doesn't fire.
		if (armed && !Unlocks.hasForm(player, ServiceWeaponItem.getForm(main))) {
			if (pendingClicks > 0) Unlocks.refuseIfLocked(player, Unlock.forForm(ServiceWeaponItem.getForm(main)));
			armed = false;
		}
		WeaponForm form = armed ? ServiceWeaponItem.getForm(main) : pressForm;
		boolean buttonDown = mc.options.keyAttack.isDown();

		if (triggerHeld) {
			// A form switch ends the hold (the server drops it too); a fresh press starts below.
			if (!armed || !buttonDown || form != pressForm) {
				// The server drops a shot interrupted by a form switch or the shield: predict no recovery.
				release(player, form != pressForm || shielded);
			} else if (SkillTree.fireMode(player, pressForm) != WeaponForm.FireMode.CHARGED || recovery == 0) {
				triggerTicks++;
			}
		}
		if (shielded && pendingClicks > 0 && ServiceWeaponItem.isWeapon(main)) ShieldAbility.refuseIfShielded(player);
		if (!triggerHeld && armed && (pendingClicks > 0 || buttonDown)) {
			triggerHeld = true;
			triggerTicks = 0;
			pressForm = form;
			ClientPlayNetworking.send(new ModPayloads.Trigger(true));
			// A click shorter than a tick still fires: press and release go out together.
			if (!buttonDown) release(player, false);
		}
		pendingClicks = 0;
	}

	private static void release(LocalPlayer player, boolean formChanged) {
		triggerHeld = false;
		ClientPlayNetworking.send(new ModPayloads.Trigger(false));
		// Predict the server's recovery when this release actually fires a charged shot.
		if (!formChanged && SkillTree.fireMode(player, pressForm) == WeaponForm.FireMode.CHARGED && recovery == 0
				&& wouldFire(player, pressForm, triggerTicks)) {
			recovery = ServiceWeaponItem.recoveryTicks(pressForm);
		}
	}

	private static boolean wouldFire(LocalPlayer player, WeaponForm form, int ticks) {
		if (ServiceWeaponItem.shotsAvailable(player, form, ClientPowerState.ammo, ClientPowerState.overheated) == 0) return false;
		return form == WeaponForm.PIERCE ? ticks >= form.cooldown
				: ServiceWeaponItem.chargeRounds(player, ticks) > 0;
	}

	public static void reset() {
		pendingClicks = 0;
		triggerHeld = false;
		triggerTicks = 0;
		recovery = 0;
	}
}
