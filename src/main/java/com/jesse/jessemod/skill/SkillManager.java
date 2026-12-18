package com.jesse.jessemod.skill;

import com.jesse.jessemod.JesseMod;
import com.jesse.jessemod.ability.SeizeAbility;
import com.jesse.jessemod.ability.ShieldAbility;
import com.jesse.jessemod.power.PowerManager;
import com.jesse.jessemod.power.PowerState;
import com.jesse.jessemod.power.Unlock;
import com.jesse.jessemod.power.Unlocks;
import com.jesse.jessemod.registry.ModAttachments;
import net.minecraft.ChatFormatting;
import net.minecraft.core.Holder;
import net.minecraft.network.chat.Component;
import net.minecraft.network.protocol.game.ClientboundSetExperiencePacket;
import net.minecraft.resources.Identifier;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.sounds.SoundSource;
import net.minecraft.world.damagesource.DamageSource;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.ai.attributes.Attribute;
import net.minecraft.world.entity.ai.attributes.AttributeInstance;
import net.minecraft.world.entity.ai.attributes.AttributeModifier;
import net.minecraft.world.entity.ai.attributes.Attributes;
import net.minecraft.world.entity.monster.Enemy;

import java.util.Set;

/**
 * Server side of the skill tree: spending and resetting points, operator changes, and the effects
 * that live outside the power code (attribute bonuses, food on hostile kills). Every change goes
 * through {@link #set}, which also stops any power the player just lost (with a refund).
 * <p>
 * Ability points are bought with XP ({@link #buyPoint}) or given by {@code /jessemod skills points}. Once
 * the tree is maxed, mastery points come from XP ({@link #buyMasteryPoint}) or hostile kills ({@link #onDeath}).
 */
public final class SkillManager {
	private SkillManager() {}

	/** The speed bonus modifier (public: the client FOV mixin divides it back out). */
	public static final Identifier SPEED_MODIFIER = JesseMod.id("skill_speed");
	private static final Identifier HEALTH_MODIFIER = JesseMod.id("skill_health");

	// ---- Changes ------------------------------------------------------------------

	/** Replace the player's tree; the attachment syncs it to their client. */
	public static void set(ServerPlayer player, SkillData next) {
		Set<Unlock> had = Unlocks.get(player);
		player.setAttached(ModAttachments.SKILLS, next.isEmpty() ? null : next);
		for (Unlock unlock : had) {
			if (!Unlocks.has(player, unlock)) Unlocks.onRevoked(player, unlock);
		}
		// Lower maximums take effect right away (a smaller ammo / energy pool, a weaker shield).
		PowerState state = PowerManager.get(player);
		state.ammo = Math.min(state.ammo, SkillTree.maxAmmo(player));
		state.energy = Math.min(state.energy, SkillTree.maxEnergy(player));
		if (!SkillTree.overheats(player)) state.overheated = false;
		ShieldAbility.clampToMax(player);
		updateAttributes(player);
	}

	/** The player spends one point on {@code node} (from the skill tree screen). */
	public static void tryUpgrade(ServerPlayer player, SkillNode node) {
		SkillData data = SkillTree.data(player);
		if (!data.canUpgrade(node)) {
			String reason = data.isMaxed(node) ? "message.jessemod.skill_maxed"
					: !data.prerequisitesMet(node) ? "message.jessemod.skill_requires"
					: "message.jessemod.skill_no_points";
			player.sendOverlayMessage(Component.translatable(reason, node.displayName(),
					node.parent() != null ? node.parent().displayName() : Component.empty()).withStyle(ChatFormatting.RED));
			return;
		}
		set(player, data.upgrade(node));
		player.level().playSound(null, player.getX(), player.getY(), player.getZ(),
				SoundEvents.PLAYER_LEVELUP, SoundSource.PLAYERS, 0.6f, 1.4f);
	}

	/** Trade {@link SkillTree#XP_PER_POINT} XP points for one ability point (skill tree screen). */
	public static void buyPoint(ServerPlayer player) {
		SkillData data = SkillTree.data(player);
		if (data.spent() + data.points() >= SkillNode.TOTAL_LEVELS) {
			player.sendOverlayMessage(Component.translatable("message.jessemod.skill_points_full").withStyle(ChatFormatting.RED));
			return;
		}
		int have = SkillTree.totalXp(player);
		if (have < SkillTree.XP_PER_POINT) {
			player.sendOverlayMessage(Component.translatable("message.jessemod.skill_points_need_xp",
					SkillTree.XP_PER_POINT, have).withStyle(ChatFormatting.RED));
			return;
		}
		spendXp(player, SkillTree.XP_PER_POINT);
		set(player, data.withPoints(data.points() + 1));
		player.level().playSound(null, player.getX(), player.getY(), player.getZ(),
				SoundEvents.EXPERIENCE_ORB_PICKUP, SoundSource.PLAYERS, 0.8f, 0.7f);
	}

	/** Spend one point or fill this node, capped by the current balance. */
	public static void tryUpgradeMastery(ServerPlayer player, SkillNode node, boolean bulk) {
		SkillData data = SkillTree.data(player);
		if (!data.canUpgradeMastery(node, SkillTree.masteryOpen(player))) {
			String reason = SkillTree.masteryCap(node) <= 0 ? "message.jessemod.mastery_none"
					: !SkillTree.masteryOpen(player) ? "message.jessemod.mastery_locked"
					: data.isMasteryMaxed(node) ? "message.jessemod.mastery_maxed"
					: "message.jessemod.mastery_no_points";
			player.sendOverlayMessage(Component.translatable(reason, node.displayName()).withStyle(ChatFormatting.RED));
			return;
		}
		set(player, data.upgradeMastery(node, bulk));
		player.level().playSound(null, player.getX(), player.getY(), player.getZ(),
				SoundEvents.PLAYER_LEVELUP, SoundSource.PLAYERS, 0.6f, 1.8f);
	}

	/** Refund one point or the entire node in one attachment update. */
	public static void refundMastery(ServerPlayer player, SkillNode node, boolean bulk) {
		SkillData data = SkillTree.data(player);
		if (data.mastery(node) <= 0) return;
		set(player, data.refundMastery(node, bulk));
		player.level().playSound(null, player.getX(), player.getY(), player.getZ(),
				SoundEvents.EXPERIENCE_ORB_PICKUP, SoundSource.PLAYERS, 0.6f, 0.5f);
	}

	/** Trade {@link SkillTree#MASTERY_XP_PER_POINT} XP points for one mastery point (skill tree screen). */
	public static void buyMasteryPoint(ServerPlayer player) {
		SkillData data = SkillTree.data(player);
		if (!SkillTree.masteryOpen(player)) {
			player.sendOverlayMessage(Component.translatable("message.jessemod.mastery_locked").withStyle(ChatFormatting.RED));
			return;
		}
		if (data.masteryPointsFull()) {
			player.sendOverlayMessage(Component.translatable("message.jessemod.mastery_points_full").withStyle(ChatFormatting.RED));
			return;
		}
		int have = SkillTree.totalXp(player);
		if (have < SkillTree.MASTERY_XP_PER_POINT) {
			player.sendOverlayMessage(Component.translatable("message.jessemod.mastery_points_need_xp",
					SkillTree.MASTERY_XP_PER_POINT, have).withStyle(ChatFormatting.RED));
			return;
		}
		spendXp(player, SkillTree.MASTERY_XP_PER_POINT);
		set(player, data.withMasteryPoints(data.masteryPoints() + 1));
		player.level().playSound(null, player.getX(), player.getY(), player.getZ(),
				SoundEvents.EXPERIENCE_ORB_PICKUP, SoundSource.PLAYERS, 0.8f, 0.9f);
	}

	private static void spendXp(ServerPlayer player, int cost) {
		player.giveExperiencePoints(-cost);
		// The integrated server handles purchases while paused but skips the player tick that sends XP.
		if (player.level().getServer().isPaused()) {
			player.connection.send(new ClientboundSetExperiencePacket(
					player.experienceProgress, player.totalExperience, player.experienceLevel));
		}
	}

	/**
	 * The screen's Reset button. With the whole tree maxed it resets only mastery (every mastery level
	 * back as mastery points, the tree stays); otherwise every level back as points, mastery included.
	 */
	public static void reset(ServerPlayer player) {
		SkillData data = SkillTree.data(player);
		set(player, data.isTreeMaxed() ? data.resetMastery() : data.reset());
	}

	// ---- Effects ------------------------------------------------------------------

	/**
	 * Keep the speed and max-health bonuses in step with the tree. Runs every tick (it only touches
	 * the attributes when a value changed), so it also covers respawns and game-mode switches.
	 * The modifiers are saved with the player, so the extra health survives a relog.
	 */
	public static void updateAttributes(ServerPlayer player) {
		// Multiplies the total, so the FOV mixin can divide it back out (no FOV stretch from the skill).
		apply(player, Attributes.MOVEMENT_SPEED, SPEED_MODIFIER, SkillTree.speedBonus(player),
				AttributeModifier.Operation.ADD_MULTIPLIED_TOTAL);
		apply(player, Attributes.MAX_HEALTH, HEALTH_MODIFIER, SkillTree.bonusHealth(player),
				AttributeModifier.Operation.ADD_VALUE);
	}

	private static void apply(ServerPlayer player, Holder<Attribute> attribute, Identifier id, double amount,
							  AttributeModifier.Operation operation) {
		AttributeInstance instance = player.getAttribute(attribute);
		if (instance == null) return;
		AttributeModifier current = instance.getModifier(id);
		if (amount == 0.0) {
			if (current != null) instance.removeModifier(id);
			return;
		}
		if (current != null && current.amount() == amount && current.operation() == operation) return;
		instance.removeModifier(id);
		instance.addPermanentModifier(new AttributeModifier(id, amount, operation));
	}

	/** After respawning (not after returning from the End), start with the bonus health filled up. */
	public static void onRespawn(ServerPlayer newPlayer, boolean alive) {
		updateAttributes(newPlayer);
		if (!alive) newPlayer.setHealth(newPlayer.getMaxHealth());
	}

	/**
	 * A hostile mob killed by a player (not one of their own seized mobs): Core mastery restores a
	 * shank of food (and some saturation), and with mastery open it counts toward a mastery point:
	 * one kill per 10 hearts of the victim's max health, at least one ({@link SkillTree#masteryKillTenths}).
	 */
	public static void onDeath(LivingEntity entity, DamageSource source) {
		if (!(entity instanceof Enemy) || !(source.getEntity() instanceof ServerPlayer player)) return;
		if (SeizeAbility.isAllyOf(entity, player)) return;
		if (SkillTree.has(player, SkillNode.CORE_MASTERY)) {
			player.getFoodData().eat(SkillTree.MASTERY_KILL_FOOD, SkillTree.MASTERY_KILL_SATURATION);
		}
		SkillData data = SkillTree.data(player);
		if (!SkillTree.masteryOpen(player) || data.masteryPointsFull()) return;
		SkillData next = data.addMasteryKills(SkillTree.masteryKillTenths(entity));
		player.setAttached(ModAttachments.SKILLS, next); // only the counter or the unspent points change: no need for set()
		int earned = next.masteryPoints() - data.masteryPoints();
		if (earned > 0) {
			player.sendOverlayMessage(Component.translatable("message.jessemod.mastery_point_earned",
					earned).withStyle(ChatFormatting.GOLD));
			player.level().playSound(null, player.getX(), player.getY(), player.getZ(),
					SoundEvents.PLAYER_LEVELUP, SoundSource.PLAYERS, 0.7f, 1.2f);
		}
	}
}
