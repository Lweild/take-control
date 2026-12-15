package com.jesse.jessemod.soulbound;

import com.jesse.jessemod.item.ServiceWeaponItem;
import com.jesse.jessemod.power.Unlocks;
import com.jesse.jessemod.power.WeaponForm;
import com.jesse.jessemod.registry.ModAttachments;
import com.jesse.jessemod.registry.ModComponents;
import com.jesse.jessemod.registry.ModItems;
import net.minecraft.ChatFormatting;
import net.minecraft.core.particles.ParticleTypes;
import net.minecraft.network.chat.Component;
import net.minecraft.server.MinecraftServer;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.sounds.SoundSource;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.item.ItemEntity;
import net.minecraft.world.entity.player.Inventory;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.gamerules.GameRules;

import java.util.ArrayList;
import java.util.Collections;
import java.util.List;
import java.util.Set;
import java.util.WeakHashMap;

/**
 * The Service Weapon is soulbound:
 * <ul>
 *   <li><b>Binding.</b> An unbound weapon binds to the first player who has it in their inventory
 *       (the {@link Binding} component). Each binding bumps that player's
 *       {@link WeaponBond#generation()}, so a player has exactly one real weapon: the newest.
 *       Their older copies dissolve as soon as they're in the owner's inventory or lying in the
 *       world while the owner is online. That's what makes recall safe from duplication.</li>
 *   <li><b>Death.</b> The weapon is set aside before vanilla drops the inventory and handed back on
 *       respawn ({@code PlayerDropEquipmentMixin}, {@link #tick}); with {@code keepInventory} on, vanilla keeps it anyway.</li>
 *   <li><b>Dropped.</b> As an item entity it never despawns, can't be destroyed (lava, fire,
 *       explosions, cactus), only its owner can pick it up, and if it falls into the void it
 *       returns to its owner.</li>
 *   <li><b>Other players</b> can hold it but can't fire it or change its form.</li>
 *   <li><b>Recall</b> (its own key): if the weapon isn't in your inventory, a new one appears in its
 *       last form and the lost one dissolves wherever it is.</li>
 * </ul>
 */
public final class Soulbound {
	private Soulbound() {}

	/** Bound weapons lying in the world, checked every tick (void, stale copies). */
	private static final Set<ItemEntity> DROPPED = Collections.newSetFromMap(new WeakHashMap<>());
	/** A falling weapon is caught this far below the bottom of the world (vanilla removes it at 64). */
	private static final int VOID_MARGIN = 8;

	// ---- Queries (both sides) -----------------------------------------------------

	public static Binding binding(ItemStack stack) {
		return stack.get(ModComponents.BINDING);
	}

	/** Unbound weapons and your own can be used; someone else's can't. */
	public static boolean canUse(Player player, ItemStack stack) {
		Binding binding = binding(stack);
		return binding == null || binding.owner().equals(player.getUUID());
	}

	/** True (and an action-bar message) if {@code stack} is bound to someone else. */
	public static boolean refuseIfNotOwner(Player player, ItemStack stack) {
		if (canUse(player, stack)) return false;
		player.sendOverlayMessage(Component.translatable("message.jessemod.weapon_not_yours", binding(stack).ownerName())
				.withStyle(ChatFormatting.LIGHT_PURPLE));
		return true;
	}

	// ---- Server ---------------------------------------------------------------------

	public static WeaponBond bond(Player player) {
		WeaponBond bond = player.getAttached(ModAttachments.WEAPON_BOND);
		return bond != null ? bond : WeaponBond.NONE;
	}

	/**
	 * Is {@code stack} this player's real weapon? A generation above the bond's counts too: that
	 * only happens if the player's data was reset, and then the weapon they still hold is the real one.
	 */
	public static boolean isCurrent(Player player, ItemStack stack) {
		Binding binding = binding(stack);
		return binding != null && binding.owner().equals(player.getUUID()) && binding.generation() >= bond(player).generation();
	}

	/** Binds {@code stack} to {@code player} as their newest (and so only) weapon. */
	public static void bind(ServerPlayer player, ItemStack stack) {
		WeaponBond bond = bond(player);
		int generation = bond.generation() + 1;
		player.setAttached(ModAttachments.WEAPON_BOND, bond.withGeneration(generation));
		stack.set(ModComponents.BINDING, new Binding(player.getUUID(), player.getName().getString(), generation));
	}

	/** Every tick for each weapon in a player's inventory ({@code ServiceWeaponItem.inventoryTick}). */
	public static void inventoryTick(ItemStack stack, ServerLevel level, Entity entity) {
		if (!(entity instanceof ServerPlayer player) || player.isSpectator()) return;
		Binding binding = binding(stack);
		if (binding == null) {
			bind(player, stack);
			player.sendOverlayMessage(Component.translatable("message.jessemod.weapon_bound").withStyle(ChatFormatting.LIGHT_PURPLE));
			level.playSound(null, player.getX(), player.getY(), player.getZ(), SoundEvents.SOUL_ESCAPE.value(), SoundSource.PLAYERS, 1f, 1.2f);
			return;
		}
		if (!binding.owner().equals(player.getUUID())) return; // someone else's: theirs to keep
		int current = bond(player).generation();
		if (binding.generation() < current) {
			stack.setCount(0); // an older copy: the newer weapon is the real one
			player.sendOverlayMessage(Component.translatable("message.jessemod.weapon_dissolved").withStyle(ChatFormatting.GRAY));
			level.sendParticles(ParticleTypes.SOUL, player.getX(), player.getY() + 1.0, player.getZ(), 8, 0.3, 0.4, 0.3, 0.02);
		} else if (binding.generation() > current) {
			player.setAttached(ModAttachments.WEAPON_BOND, bond(player).withGeneration(binding.generation()));
		}
	}

	/** Remember the form, so a recalled weapon comes back in it. */
	public static void rememberForm(ServerPlayer player, WeaponForm form) {
		player.setAttached(ModAttachments.WEAPON_BOND, bond(player).withLastForm(form));
	}

	// ---- Death ------------------------------------------------------------------------

	/** Before vanilla drops a dead player's inventory: set their weapon aside (see {@link #giveBackKept}). */
	public static void keepOnDeath(ServerPlayer player, ServerLevel level) {
		if (level.getGameRules().get(GameRules.KEEP_INVENTORY)) return; // vanilla keeps everything anyway
		Inventory inventory = player.getInventory();
		List<ItemStack> kept = new ArrayList<>(bond(player).kept());
		int before = kept.size();
		for (int i = 0; i < inventory.getContainerSize(); i++) {
			ItemStack stack = inventory.getItem(i);
			if (ServiceWeaponItem.isWeapon(stack) && isCurrent(player, stack)) {
				kept.add(inventory.removeItemNoUpdate(i));
			}
		}
		if (kept.size() != before) {
			player.setAttached(ModAttachments.WEAPON_BOND, bond(player).withKept(kept));
		}
	}

	/**
	 * Hand back what death set aside, once the player is alive again. Called from {@link #tick}
	 * rather than a respawn event: done from Fabric's {@code AFTER_RESPAWN} the weapon never came
	 * back (the gametest caught it), and this also covers logging out on the death screen.
	 */
	private static void giveBackKept(ServerPlayer player) {
		WeaponBond bond = bond(player);
		if (bond.kept().isEmpty()) return;
		player.setAttached(ModAttachments.WEAPON_BOND, bond.withKept(List.of()));
		for (ItemStack stack : bond.kept()) give(player, stack.copy());
		player.sendOverlayMessage(Component.translatable("message.jessemod.weapon_returned").withStyle(ChatFormatting.LIGHT_PURPLE));
	}

	// ---- Dropped in the world -----------------------------------------------------------

	/** Any item entity entering the world: a bound weapon becomes everlasting and owner-only. */
	public static void onEntityLoad(Entity entity) {
		if (!(entity instanceof ItemEntity item) || !ServiceWeaponItem.isWeapon(item.getItem())) return;
		Binding binding = binding(item.getItem());
		if (binding == null) return;
		item.setUnlimitedLifetime();
		item.setInvulnerable(true); // item entities only take damage through the base invulnerability check
		item.setTarget(binding.owner()); // only the owner can pick it up
		DROPPED.add(item);
	}

	/** End of every server tick: give back kept weapons, dissolve stale copies, catch weapons falling into the void. */
	public static void tick(MinecraftServer server) {
		for (ServerPlayer player : server.getPlayerList().getPlayers()) {
			if (player.isAlive() && !bond(player).kept().isEmpty()) giveBackKept(player);
		}
		if (DROPPED.isEmpty()) return;
		for (ItemEntity item : DROPPED.toArray(new ItemEntity[0])) {
			Binding binding = binding(item.getItem());
			if (item.isRemoved() || binding == null) {
				DROPPED.remove(item);
				continue;
			}
			ServerPlayer owner = server.getPlayerList().getPlayer(binding.owner());
			if (owner != null && binding.generation() < bond(owner).generation()) {
				dissolve(item);
				continue;
			}
			if (item.getY() < item.level().getMinY() - VOID_MARGIN) {
				// With the owner offline it's simply gone; their Recall brings it back.
				ItemStack stack = item.getItem().copy();
				dissolve(item);
				if (owner != null) {
					give(owner, stack);
					owner.sendOverlayMessage(Component.translatable("message.jessemod.weapon_returned").withStyle(ChatFormatting.LIGHT_PURPLE));
				}
			}
		}
	}

	private static void dissolve(ItemEntity item) {
		if (item.level() instanceof ServerLevel level) {
			level.sendParticles(ParticleTypes.SOUL, item.getX(), item.getY() + 0.2, item.getZ(), 8, 0.2, 0.2, 0.2, 0.02);
		}
		item.discard();
		DROPPED.remove(item);
	}

	// ---- Recall --------------------------------------------------------------------------

	/** Recall key: a new weapon if the real one isn't in your inventory; the lost one dissolves. */
	public static void recall(ServerPlayer player) {
		if (player.isSpectator() || !player.isAlive()) return;
		Inventory inventory = player.getInventory();
		for (int i = 0; i < inventory.getContainerSize(); i++) {
			ItemStack stack = inventory.getItem(i);
			if (ServiceWeaponItem.isWeapon(stack) && isCurrent(player, stack)) {
				player.sendOverlayMessage(Component.translatable("message.jessemod.weapon_already_here").withStyle(ChatFormatting.GRAY));
				return;
			}
		}
		WeaponForm form = bond(player).lastForm();
		ItemStack weapon = new ItemStack(ModItems.SERVICE_WEAPON);
		weapon.set(ModComponents.WEAPON_FORM, Unlocks.hasForm(player, form) ? form : WeaponForm.GRIP);
		bind(player, weapon); // bumps the generation: the lost copy is stale from now on
		give(player, weapon);

		ServerLevel level = player.level();
		level.sendParticles(ParticleTypes.REVERSE_PORTAL, player.getX(), player.getY() + 1.0, player.getZ(), 30, 0.4, 0.6, 0.4, 0.05);
		level.playSound(null, player.getX(), player.getY(), player.getZ(), SoundEvents.SOUL_ESCAPE.value(), SoundSource.PLAYERS, 1f, 0.8f);
		player.sendOverlayMessage(Component.translatable("message.jessemod.weapon_recalled").withStyle(ChatFormatting.LIGHT_PURPLE));
	}

	/** Into the main hand if it's empty, else the inventory, else at the player's feet (protected, owner-only). */
	private static void give(ServerPlayer player, ItemStack stack) {
		if (player.getMainHandItem().isEmpty()) {
			player.setItemInHand(net.minecraft.world.InteractionHand.MAIN_HAND, stack);
		} else if (!player.getInventory().add(stack)) {
			ItemEntity dropped = player.drop(stack, false);
			if (dropped != null) dropped.setNoPickUpDelay();
		}
	}
}
