package com.jesse.jessemod.item;

import com.jesse.jessemod.power.PowerManager;
import com.jesse.jessemod.power.Unlock;
import com.jesse.jessemod.power.Unlocks;
import com.jesse.jessemod.power.WeaponForm;
import com.jesse.jessemod.registry.ModComponents;
import net.minecraft.world.entity.EquipmentSlot;
import net.minecraft.world.entity.Entity;
import net.minecraft.server.level.ServerLevel;
import com.jesse.jessemod.soulbound.Soulbound;
import com.jesse.jessemod.soulbound.Binding;
import com.jesse.jessemod.skill.SkillTree;
import net.minecraft.ChatFormatting;
import net.minecraft.network.chat.Component;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.sounds.SoundSource;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.InteractionResult;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.ItemUseAnimation;
import net.minecraft.world.item.TooltipFlag;
import net.minecraft.world.item.component.TooltipDisplay;
import net.minecraft.world.level.Level;

import java.util.function.Consumer;

/**
 * The shape-shifting sidearm. Left-click fires (see {@link WeaponFiring});
 * right-click aims: zoom in and tighten the spread while held.
 * The current {@link WeaponForm} is stored on the stack.
 */
public class ServiceWeaponItem extends Item {
	private static final int AIM_DURATION = 72000;
	/** Charge form: first round ready after this many ticks, then one more every {@link #CHARGE_ROUND_INTERVAL}. */
	private static final int CHARGE_FIRST_ROUND = 8;
	private static final int CHARGE_ROUND_INTERVAL = 12;
	private static final int CHARGE_MAX_ROUNDS = 3;
	/** Server-side slack for release timing (see WeaponFiring.releaseCharged). */
	public static final int CHARGE_TOLERANCE_TICKS = 1;

	/** Recovery after a charged shot before a new charge starts building (client HUD mirrors this). */
	public static int recoveryTicks(WeaponForm form) {
		return switch (form) {
			case PIERCE -> 10;
			case CHARGE -> 12;
			default -> 0;
		};
	}

	/**
	 * Shots the server will allow right now (see PowerManager.trySpendAmmo): none while overheated;
	 * normally ammo > 0 permits a shot even below its cost, but once overheating is gone (Weapon
	 * cooling maxed) every shot needs its full cost.
	 */
	public static int shotsAvailable(Player player, WeaponForm form, float ammo, boolean overheated) {
		if (overheated || ammo <= 0f) return 0;
		float cost = SkillTree.ammoCost(player, form);
		int shots = SkillTree.overheats(player)
				? (int) Math.ceil(ammo / cost - 1.0E-4)
				: (int) Math.floor(ammo / cost + 1.0E-3);
		return Math.min(shotsPerFullAmmo(player, form), shots);
	}

	public ServiceWeaponItem(Properties properties) {
		super(properties);
	}

	public static WeaponForm getForm(ItemStack stack) {
		return stack.getOrDefault(ModComponents.WEAPON_FORM, WeaponForm.GRIP);
	}

	public static boolean isWeapon(ItemStack stack) {
		return stack.getItem() instanceof ServiceWeaponItem;
	}

	/** First whole tick on which the given one-based Charge round is ready. */
	public static int chargeRoundTicks(Player player, int round) {
		int baseTicks = CHARGE_FIRST_ROUND + (round - 1) * CHARGE_ROUND_INTERVAL;
		return (int) Math.ceil(baseTicks / SkillTree.chargeSpeedMultiplier(SkillTree.weaponMasteryRank(player)));
	}

	/** How many Charge rounds a hold of {@code ticksHeld} has built up. */
	public static int chargeRounds(Player player, int ticksHeld) {
		for (int round = CHARGE_MAX_ROUNDS; round > 0; round--) {
			if (ticksHeld >= chargeRoundTicks(player, round)) return round;
		}
		return 0;
	}

	/**
	 * Shots a full magazine gives in this form (the HUD ring shows one segment per shot): Grip 13,
	 * Shatter 5, Spin 32, Pierce 2, Charge 3 with the base 100 ammo. The last shot is allowed even
	 * if it costs more than what's left, hence the round-up; without overheating it isn't, so the
	 * count rounds down.
	 */
	public static int shotsPerFullAmmo(Player player, WeaponForm form) {
		float shots = SkillTree.maxAmmo(player) / SkillTree.ammoCost(player, form);
		return Math.max(1, SkillTree.overheats(player)
				? (int) Math.ceil(shots - 1.0E-4)
				: (int) Math.floor(shots + 1.0E-3));
	}

	/** How many charge stages the HUD shows: Pierce has one (none with its ultimate), Charge one per round. */
	public static int chargeStages(Player player, WeaponForm form) {
		if (SkillTree.fireMode(player, form) != WeaponForm.FireMode.CHARGED) return 0;
		return switch (form) {
			case PIERCE -> 1;
			case CHARGE -> CHARGE_MAX_ROUNDS;
			default -> 0;
		};
	}

	/** 0..1 fill of charge stage {@code stage} after holding the trigger for {@code ticksHeld}. */
	public static float chargeStageFill(Player player, WeaponForm form, int stage, float ticksHeld) {
		float start;
		float length;
		if (form == WeaponForm.PIERCE) {
			start = 0;
			length = form.cooldown;
		} else if (form == WeaponForm.CHARGE) {
			start = stage == 0 ? 0 : chargeRoundTicks(player, stage);
			length = chargeRoundTicks(player, stage + 1) - start;
		} else {
			return 0f;
		}
		return Math.max(0f, Math.min(1f, (ticksHeld - start) / length));
	}

	// ---- Item behaviour: right-click = aim -----------------------------------

	@Override
	public InteractionResult use(Level level, Player player, InteractionHand hand) {
		if (hand != InteractionHand.MAIN_HAND) return InteractionResult.PASS;
		player.startUsingItem(hand);
		return InteractionResult.CONSUME;
	}

	@Override
	public int getUseDuration(ItemStack stack, LivingEntity entity) {
		return AIM_DURATION;
	}

	@Override
	public ItemUseAnimation getUseAnimation(ItemStack stack) {
		return ItemUseAnimation.NONE;
	}

	@Override
	public Component getName(ItemStack stack) {
		return Component.translatable(this.getDescriptionId()).append(" (").append(getForm(stack).displayName()).append(")");
	}

	@Override
	public void appendHoverText(ItemStack stack, TooltipContext context, TooltipDisplay display,
								Consumer<Component> tooltip, TooltipFlag flag) {
		WeaponForm form = getForm(stack);
		tooltip.accept(Component.translatable("item.jessemod.service_weapon.form", form.displayName()).withStyle(ChatFormatting.GOLD));
		tooltip.accept(Component.translatable("item.jessemod.service_weapon.desc." + form.getSerializedName()).withStyle(ChatFormatting.GRAY));
		tooltip.accept(Component.translatable("item.jessemod.service_weapon.hint").withStyle(ChatFormatting.DARK_GRAY));
		Binding binding = Soulbound.binding(stack);
		tooltip.accept(binding != null
				? Component.translatable("item.jessemod.service_weapon.bound", binding.ownerName()).withStyle(ChatFormatting.LIGHT_PURPLE)
				: Component.translatable("item.jessemod.service_weapon.unbound").withStyle(ChatFormatting.LIGHT_PURPLE));
	}

	/** Soulbound: binds to whoever holds it first; an older copy of your weapon dissolves. */
	@Override
	public void inventoryTick(ItemStack stack, ServerLevel level, Entity entity, EquipmentSlot slot) {
		Soulbound.inventoryTick(stack, level, entity);
	}

	// ---- Form switching (from the keybind packet) ------------------------------

	/** Tap of the Switch Form key: cycle to the next (or previous) unlocked form. */
	public static void switchForm(ServerPlayer player, boolean backwards) {
		ItemStack stack = heldWeapon(player);
		if (stack == null) return;
		WeaponForm current = getForm(stack);
		WeaponForm next = nextUnlockedForm(player, current, backwards);
		if (next == current) return; // no other form unlocked: nothing happens
		applyForm(player, stack, next);
	}

	/**
	 * The next form along the cycle that {@code player} has unlocked (Grip always is), or
	 * {@code current} if there's no other. Shared so a client can preview the same cycle.
	 */
	public static WeaponForm nextUnlockedForm(Player player, WeaponForm current, boolean backwards) {
		WeaponForm form = current;
		for (int i = 0; i < WeaponForm.values().length - 1; i++) {
			form = backwards ? form.previous() : form.next();
			if (Unlocks.hasForm(player, form)) return form;
		}
		return current;
	}

	/** Form wheel: jump straight to {@code ordinal}. */
	public static void selectForm(ServerPlayer player, int ordinal) {
		WeaponForm[] forms = WeaponForm.values();
		if (ordinal < 0 || ordinal >= forms.length) return;
		ItemStack stack = heldWeapon(player);
		if (stack == null || getForm(stack) == forms[ordinal]) return;
		if (Unlocks.refuseIfLocked(player, Unlock.forForm(forms[ordinal]))) return;
		applyForm(player, stack, forms[ordinal]);
	}

	private static ItemStack heldWeapon(ServerPlayer player) {
		ItemStack stack = isWeapon(player.getMainHandItem()) ? player.getMainHandItem()
				: isWeapon(player.getOffhandItem()) ? player.getOffhandItem() : null;
		if (stack != null) return Soulbound.refuseIfNotOwner(player, stack) ? null : stack;
		player.sendOverlayMessage(Component.translatable("message.jessemod.no_weapon").withStyle(ChatFormatting.RED));
		return null;
	}

	private static void applyForm(ServerPlayer player, ItemStack stack, WeaponForm next) {
		PowerManager.get(player).triggerHeld = false; // a half-charged shot doesn't carry over
		stack.set(ModComponents.WEAPON_FORM, next);
		Soulbound.rememberForm(player, next);
		player.level().playSound(null, player.getX(), player.getY(), player.getZ(),
				SoundEvents.ARMOR_EQUIP_IRON.value(), SoundSource.PLAYERS, 0.8f, 1.4f);
		player.sendOverlayMessage(Component.translatable("message.jessemod.form_switched", next.displayName())
				.withColor(next.color & 0xFFFFFF));
	}
}
