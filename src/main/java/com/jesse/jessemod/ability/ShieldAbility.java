package com.jesse.jessemod.ability;

import com.jesse.jessemod.mixin.LivingEntityAccessor;
import com.jesse.jessemod.power.PowerConfig;
import com.jesse.jessemod.power.PowerManager;
import com.jesse.jessemod.power.PowerState;
import com.jesse.jessemod.power.Unlock;
import com.jesse.jessemod.power.Unlocks;
import com.jesse.jessemod.registry.ModAttachments;
import net.minecraft.ChatFormatting;
import net.minecraft.core.particles.BlockParticleOption;
import net.minecraft.network.chat.Component;
import net.minecraft.core.particles.ParticleTypes;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.sounds.SoundSource;
import net.minecraft.tags.DamageTypeTags;
import net.minecraft.world.damagesource.DamageSource;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.phys.Vec3;

/**
 * Shield: a bubble around the player that soaks up every kind of damage from every
 * direction (only {@code /kill} and the void get through) until its durability runs out.
 * <ul>
 *   <li>Raising it costs {@link PowerConfig#SHIELD_COST} energy and gives
 *       {@link PowerConfig#SHIELD_DURABILITY} durability (shown on the XP bar).</li>
 *   <li>Each hit takes its full damage off the durability, before armour. A hit bigger than
 *       what's left breaks the shield, and none of it carries over to you.</li>
 *   <li>Pressing the key again lowers it and refunds energy for the durability left.</li>
 *   <li>It's a purely defensive stance: while it's up you can't use items (eat, aim or fire the
 *       weapon, place blocks...), Launch, Seize or melee, but you can still move, levitate, evade,
 *       mine and open doors. Launch objects you already hold stay up until it drops.</li>
 * </ul>
 * The durability lives in the synced {@link ModAttachments#SHIELD} attachment, so it is the
 * one source of truth for the server's checks, every client's bubble and the owner's HUD.
 */
public final class ShieldAbility {
	private ShieldAbility() {}

	/** Durability left, or 0 with no shield. Works on both sides (the attachment is synced). */
	public static float durability(Player player) {
		Float left = player.getAttached(ModAttachments.SHIELD);
		return left == null ? 0f : left;
	}

	public static boolean isShielded(Player player) {
		return player != null && durability(player) > 0f;
	}

	/**
	 * Under the shield you can't attack: no items, weapon, Launch, Seize or melee. If the shield is up,
	 * tells the player why (on the client this shows locally) and returns true: the action must stop.
	 */
	public static boolean refuseIfShielded(Player player) {
		if (!isShielded(player)) return false;
		player.sendOverlayMessage(Component.translatable("message.jessemod.shield_up").withStyle(ChatFormatting.AQUA));
		return true;
	}

	/** Shield key: raise the shield, or lower it (with a refund) if it's already up. */
	public static void toggle(ServerPlayer player) {
		if (player.isSpectator() || !player.isAlive()) return;
		PowerState state = PowerManager.get(player);
		float left = durability(player);
		if (left > 0f) {
			lower(player, state, left);
			return;
		}
		// Lowering is always allowed (it may have been locked while up); raising needs the unlock.
		if (Unlocks.refuseIfLocked(player, Unlock.SHIELD)) return;
		if (!PowerManager.trySpendEnergy(player, state, PowerConfig.SHIELD_COST)) return;
		player.setAttached(ModAttachments.SHIELD, PowerConfig.SHIELD_DURABILITY);
		// No finishing that bite or bow draw under the shield, and a held trigger is dropped.
		player.stopUsingItem();
		state.triggerHeld = false;

		ServerLevel level = player.level();
		Vec3 c = player.getBoundingBox().getCenter();
		level.sendParticles(ParticleTypes.ELECTRIC_SPARK, c.x, c.y, c.z, 30, 0.7, 0.7, 0.7, 0.15);
		level.playSound(null, c.x, c.y, c.z, SoundEvents.BEACON_ACTIVATE, SoundSource.PLAYERS, 0.8f, 1.8f);
	}

	/** Lowered on purpose: refund the share of the cost that the durability left is worth. */
	/** Takes the shield down as if it were at full durability (full energy back), e.g. when Shield gets locked. */
	public static void lowerWithFullRefund(ServerPlayer player) {
		if (isShielded(player)) lower(player, PowerManager.get(player), PowerConfig.SHIELD_DURABILITY);
	}

	private static void lower(ServerPlayer player, PowerState state, float left) {
		player.removeAttached(ModAttachments.SHIELD);
		if (!player.isCreative() && PowerConfig.SHIELD_DURABILITY > 0f) {
			float refund = PowerConfig.SHIELD_COST * Math.min(1f, left / PowerConfig.SHIELD_DURABILITY);
			state.energy = Math.min(PowerConfig.MAX_ENERGY, state.energy + refund);
		}
		Vec3 c = player.getBoundingBox().getCenter();
		player.level().playSound(null, c.x, c.y, c.z, SoundEvents.BEACON_DEACTIVATE, SoundSource.PLAYERS, 0.8f, 1.7f);
	}

	/** Durability ran out: the bubble shatters (no refund). */
	private static void shatter(ServerPlayer player) {
		player.removeAttached(ModAttachments.SHIELD);
		ServerLevel level = player.level();
		Vec3 c = player.getBoundingBox().getCenter();
		level.sendParticles(new BlockParticleOption(ParticleTypes.BLOCK, Blocks.STAINED_GLASS.lightBlue().defaultBlockState()),
				c.x, c.y, c.z, 60, 0.8, 0.8, 0.8, 0.2);
		level.playSound(null, c.x, c.y, c.z, SoundEvents.GLASS_BREAK, SoundSource.PLAYERS, 1.0f, 0.8f);
		level.playSound(null, c.x, c.y, c.z, SoundEvents.SHIELD_BREAK.value(), SoundSource.PLAYERS, 0.8f, 1.2f);
	}

	/**
	 * Fabric's ALLOW_DAMAGE (registered after the parry, so a parry blocks first and costs the
	 * shield nothing): with the shield up, the hit goes into its durability instead of the player.
	 * <p>
	 * Cancelling the damage skips vanilla's hurt cooldown, so we run it ourselves: otherwise lava
	 * or a cactus would drain the shield every tick instead of twice a second.
	 */
	public static boolean allowDamage(LivingEntity entity, DamageSource source, float amount) {
		if (!(entity instanceof ServerPlayer player)) return true;
		float left = durability(player);
		if (left <= 0f || source.is(DamageTypeTags.BYPASSES_INVULNERABILITY)) return true; // /kill, the void

		LivingEntityAccessor hurt = (LivingEntityAccessor) player;
		float absorbed;
		if (player.invulnerableTime > 10 && !source.is(DamageTypeTags.BYPASSES_COOLDOWN)) {
			// Inside the cooldown only the part above the last hit counts (exactly like vanilla).
			float last = hurt.jessemod$getLastHurt();
			if (amount <= last) return true; // vanilla drops this hit itself; the shield isn't touched
			absorbed = amount - last;
			hurt.jessemod$setLastHurt(amount);
		} else {
			absorbed = amount;
			hurt.jessemod$setLastHurt(amount);
			player.invulnerableTime = 20;
		}

		if (absorbed >= left) {
			shatter(player); // the whole hit is absorbed, nothing carries over
		} else {
			player.setAttached(ModAttachments.SHIELD, left - absorbed);
			hitFeedback(player, source);
		}
		return false;
	}

	/** Sparks where the hit landed on the bubble (toward its source), plus a crystal "tink". */
	private static void hitFeedback(ServerPlayer player, DamageSource source) {
		ServerLevel level = player.level();
		Vec3 c = player.getBoundingBox().getCenter();
		Vec3 at = c;
		Vec3 from = source.getSourcePosition();
		if (from != null && from.distanceToSqr(c) > 1.0E-4) {
			at = c.add(from.subtract(c).normalize().scale(PowerConfig.SHIELD_RADIUS));
		}
		level.sendParticles(ParticleTypes.ELECTRIC_SPARK, at.x, at.y, at.z, 10, 0.2, 0.2, 0.2, 0.25);
		level.playSound(null, at.x, at.y, at.z, SoundEvents.AMETHYST_BLOCK_HIT, SoundSource.PLAYERS, 1.2f, 1.5f);
	}

	/** Per tick: the shield can't survive spectator mode, and nothing is used while it's up. */
	public static void tick(ServerPlayer player) {
		if (!isShielded(player)) return;
		if (player.isSpectator()) {
			player.removeAttached(ModAttachments.SHIELD);
			return;
		}
		if (player.isUsingItem()) player.stopUsingItem();
	}

	/** On death the bubble goes with you (the respawned player starts without one anyway). */
	public static void onDeath(LivingEntity entity) {
		if (entity instanceof ServerPlayer player && isShielded(player)) {
			player.removeAttached(ModAttachments.SHIELD);
		}
	}
}
