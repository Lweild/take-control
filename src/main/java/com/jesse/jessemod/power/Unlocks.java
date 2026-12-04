package com.jesse.jessemod.power;

import com.jesse.jessemod.ability.LaunchAbility;
import com.jesse.jessemod.ability.SeizeAbility;
import com.jesse.jessemod.ability.ShieldAbility;
import com.jesse.jessemod.item.ServiceWeaponItem;
import com.jesse.jessemod.registry.ModComponents;
import com.jesse.jessemod.skill.SkillTree;
import net.minecraft.ChatFormatting;
import net.minecraft.network.chat.Component;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.entity.player.Inventory;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.ItemStack;

import java.util.EnumSet;
import java.util.Set;

/**
 * Which {@link Unlock}s a player has, read from their skill tree ({@link SkillTree}). The tree is
 * synced to the player's own client, so the same {@link #has} check works on both sides (client
 * highlights and server checks agree). A new player has none of them: the starting kit is Grip +
 * basic Launch.
 * <p>
 * Creative players have everything, the same way creative ignores energy costs.
 */
public final class Unlocks {
	private Unlocks() {}

	// ---- Queries (both sides) ---------------------------------------------------

	/** Everything the player has unlocked right now. */
	public static Set<Unlock> get(Player player) {
		Set<Unlock> set = EnumSet.noneOf(Unlock.class);
		for (Unlock u : Unlock.values()) {
			if (has(player, u)) set.add(u);
		}
		return set;
	}

	public static boolean has(Player player, Unlock unlock) {
		return unlock == null || SkillTree.level(player, unlock.node) >= unlock.level;
	}

	public static boolean hasForm(Player player, WeaponForm form) {
		return has(player, Unlock.forForm(form));
	}

	/** How many Launch objects this player may hold at once (never more than the config allows). */
	public static int maxHeld(Player player) {
		return Math.min(has(player, Unlock.LAUNCH_HOLD_3) ? 3 : 1, PowerConfig.LAUNCH_MAX_HELD);
	}

	/**
	 * True (and an action-bar "Locked: ..." message) if the player can't use {@code unlock} yet.
	 * Use it as an early return, like {@code ShieldAbility.refuseIfShielded}.
	 */
	public static boolean refuseIfLocked(Player player, Unlock unlock) {
		if (has(player, unlock)) return false;
		player.sendOverlayMessage(Component.translatable("message.jessemod.locked", unlock.displayName())
				.withStyle(ChatFormatting.RED));
		return true;
	}

	// ---- Losing an unlock (server only) ----------------------------------------------

	/**
	 * Called once for each unlock the player just lost (a skill reset, or an operator command; it's
	 * already gone, so {@link #has} is false unless the player is in creative). Decides what happens
	 * to a power that is in use right now: it stops, with a full refund.
	 */
	public static void onRevoked(ServerPlayer player, Unlock unlock) {
		if (player.isCreative()) return; // creative keeps everything anyway
		PowerState state = PowerManager.get(player);
		switch (unlock) {
			case SHIELD -> {
				if (ShieldAbility.isShielded(player)) ShieldAbility.lowerWithFullRefund(player);
			}
			case LAUNCH_HOLD_3 -> {
				if (state.heldIds.size() > maxHeld(player)) LaunchAbility.cancel(player); // flies back, energy refunded
			}
			case LAUNCH_PROJECTILES, LAUNCH_BODIES, LAUNCH_INVENTORY -> LaunchAbility.cancel(player);
			case FORM_SHATTER, FORM_SPIN, FORM_PIERCE, FORM_CHARGE -> {
				state.triggerHeld = false; // drop a half-charged shot (nothing was spent yet)
				Inventory inventory = player.getInventory();
				for (int i = 0; i < inventory.getContainerSize(); i++) {
					ItemStack stack = inventory.getItem(i);
					if (ServiceWeaponItem.isWeapon(stack) && Unlock.forForm(ServiceWeaponItem.getForm(stack)) == unlock) {
						stack.set(ModComponents.WEAPON_FORM, WeaponForm.GRIP);
					}
				}
			}
			case EVADE -> {
				if (state.dashRemaining > 0) {
					state.dashRemaining = 0;
					state.dashStopPending = true;
					PowerManager.refundEnergy(player, state, SkillTree.evadeCost(player));
				}
			}
			case PARRY -> {
				if (state.parryTicks > 0) {
					state.parryTicks = 0;
					PowerManager.refundEnergy(player, state, SkillTree.evadeCost(player) * (state.parryLanded ? 1f : 0.5f));
				}
			}
			case SEIZE -> PowerManager.refundEnergy(player, state, PowerConfig.SEIZE_COST * SeizeAbility.dismissAllies(player));
			case LEVITATE -> state.levitation = LevitationPhase.NONE; // free, so nothing to refund; the client drops it too
		}
	}
}
