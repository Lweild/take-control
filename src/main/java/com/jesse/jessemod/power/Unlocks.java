package com.jesse.jessemod.power;

import com.jesse.jessemod.ability.LaunchAbility;
import com.jesse.jessemod.ability.SeizeAbility;
import com.jesse.jessemod.ability.ShieldAbility;
import com.jesse.jessemod.item.ServiceWeaponItem;
import com.jesse.jessemod.registry.ModAttachments;
import com.jesse.jessemod.registry.ModComponents;
import com.mojang.serialization.Codec;
import io.netty.buffer.ByteBuf;
import net.minecraft.ChatFormatting;
import net.minecraft.network.chat.Component;
import net.minecraft.network.codec.ByteBufCodecs;
import net.minecraft.network.codec.StreamCodec;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.entity.player.Inventory;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.ItemStack;

import java.util.ArrayList;
import java.util.Collection;
import java.util.Collections;
import java.util.EnumSet;
import java.util.List;
import java.util.Objects;
import java.util.Set;

/**
 * Which {@link Unlock}s a player has. Stored in the {@link ModAttachments#UNLOCKS} attachment:
 * saved with the player, kept on death, and synced to that player's own client, so the same
 * {@link #has} check works on both sides (client highlights and server checks agree).
 * Absent = nothing unlocked yet (the starting kit: Grip + basic Launch).
 * <p>
 * Creative players have everything, the same way creative ignores energy costs.
 */
public final class Unlocks {
	private Unlocks() {}

	/** Saved form: a list of ids, so reordering the enum never scrambles saves; unknown ids are dropped. */
	public static final Codec<Set<Unlock>> CODEC = Codec.STRING.listOf().xmap(
			ids -> immutable(ids.stream().map(Unlock::byId).filter(Objects::nonNull).toList()),
			set -> set.stream().map(Unlock::getSerializedName).toList());

	/** Network form: a bitmask of ordinals (client and server run the same mod version). */
	public static final StreamCodec<ByteBuf, Set<Unlock>> STREAM_CODEC = ByteBufCodecs.VAR_INT.map(bits -> {
		List<Unlock> list = new ArrayList<>();
		for (Unlock u : Unlock.values()) {
			if ((bits & (1 << u.ordinal())) != 0) list.add(u);
		}
		return immutable(list);
	}, set -> {
		int bits = 0;
		for (Unlock u : set) bits |= 1 << u.ordinal();
		return bits;
	});

	// ---- Queries (both sides) ---------------------------------------------------

	public static Set<Unlock> get(Player player) {
		Set<Unlock> set = player.getAttached(ModAttachments.UNLOCKS);
		return set != null ? set : Set.of();
	}

	public static boolean has(Player player, Unlock unlock) {
		return unlock == null || player.isCreative() || get(player).contains(unlock);
	}

	public static boolean hasForm(Player player, WeaponForm form) {
		return has(player, Unlock.forForm(form));
	}

	/** How many Launch objects this player may hold at once (never more than the config allows). */
	public static int maxHeld(Player player) {
		int unlocked = has(player, Unlock.LAUNCH_HOLD_3) && has(player, Unlock.LAUNCH_HOLD_2) ? 3
				: has(player, Unlock.LAUNCH_HOLD_2) ? 2 : 1;
		return Math.min(unlocked, PowerConfig.LAUNCH_MAX_HELD);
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

	// ---- Changes (server only; the attachment syncs itself) ------------------------

	/** Adds {@code unlocks}; returns how many were new. */
	public static int grant(ServerPlayer player, Collection<Unlock> unlocks) {
		Set<Unlock> before = get(player);
		List<Unlock> after = new ArrayList<>(before);
		for (Unlock u : unlocks) {
			if (!after.contains(u)) after.add(u);
		}
		player.setAttached(ModAttachments.UNLOCKS, immutable(after));
		return after.size() - before.size();
	}

	/** Removes {@code unlocks}, then tears down anything that relied on them; returns how many were removed. */
	public static int revoke(ServerPlayer player, Collection<Unlock> unlocks) {
		Set<Unlock> before = get(player);
		List<Unlock> after = new ArrayList<>(before);
		List<Unlock> removed = new ArrayList<>();
		for (Unlock u : unlocks) {
			if (after.remove(u)) removed.add(u);
		}
		if (removed.isEmpty()) return 0;
		player.setAttached(ModAttachments.UNLOCKS, after.isEmpty() ? null : immutable(after));
		for (Unlock u : removed) onRevoked(player, u);
		return removed.size();
	}

	/**
	 * Called once for each unlock just taken away (it's already gone, so {@link #has} is false
	 * unless the player is in creative). Decides what happens to a power that is in use right now.
	 */
	private static void onRevoked(ServerPlayer player, Unlock unlock) {
		// Shouldn't happen in normal play; if it does, the power just goes away, with a full refund.
		if (player.isCreative()) return; // creative keeps everything anyway
		PowerState state = PowerManager.get(player);
		switch (unlock) {
			case SHIELD -> {
				if (ShieldAbility.isShielded(player)) ShieldAbility.lowerWithFullRefund(player);
			}
			case LAUNCH_HOLD_2, LAUNCH_HOLD_3 -> {
				if (state.heldIds.size() > maxHeld(player)) LaunchAbility.cancel(player); // flies back, energy refunded
			}
			case LAUNCH_ARROWS, LAUNCH_BODIES, LAUNCH_INVENTORY -> LaunchAbility.cancel(player);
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
					refund(state, PowerConfig.EVADE_COST);
				}
			}
			case PARRY -> {
				if (state.parryTicks > 0) {
					state.parryTicks = 0;
					refund(state, PowerConfig.EVADE_COST * (state.parryLanded ? 1f : 0.5f));
				}
			}
			case SEIZE -> refund(state, PowerConfig.SEIZE_COST * SeizeAbility.dismissAllies(player));
			case LEVITATE -> state.levitation = LevitationPhase.NONE; // free, so nothing to refund; the client drops it too
		}
	}

	private static void refund(PowerState state, float energy) {
		state.energy = Math.min(PowerConfig.MAX_ENERGY, state.energy + energy);
	}

	private static Set<Unlock> immutable(Collection<Unlock> unlocks) {
		return unlocks.isEmpty() ? Set.of() : Collections.unmodifiableSet(EnumSet.copyOf(unlocks));
	}
}
