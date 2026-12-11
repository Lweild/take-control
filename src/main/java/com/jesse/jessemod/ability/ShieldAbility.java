package com.jesse.jessemod.ability;

import com.jesse.jessemod.mixin.LivingEntityAccessor;
import com.jesse.jessemod.power.PowerConfig;
import com.jesse.jessemod.power.PowerManager;
import com.jesse.jessemod.power.PowerState;
import com.jesse.jessemod.power.Unlock;
import com.jesse.jessemod.power.Unlocks;
import com.jesse.jessemod.registry.ModAttachments;
import com.jesse.jessemod.skill.SkillTree;
import io.netty.buffer.ByteBuf;
import net.minecraft.ChatFormatting;
import net.minecraft.core.particles.BlockParticleOption;
import net.minecraft.network.chat.Component;
import net.minecraft.core.particles.ParticleTypes;
import net.minecraft.network.codec.ByteBufCodecs;
import net.minecraft.network.codec.StreamCodec;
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
 *   <li>Raising it costs {@link PowerConfig#SHIELD_COST} energy and gives the durability of the
 *       player's Shield skill level ({@link SkillTree#shieldDurability}; shown on the XP bar).</li>
 *   <li>Each hit takes its full damage off the durability, before armour. A hit bigger than
 *       what's left breaks the shield, and none of it carries over to you.</li>
 *   <li>Pressing the key again lowers it and refunds energy for the durability left.</li>
 *   <li>It's a purely defensive stance: while it's up you can't use items (eat, aim or fire the
 *       weapon, place blocks...), Launch, Seize or melee, but you can still move, levitate, evade,
 *       mine and open doors. Launch objects you already hold stay up until it drops.</li>
 *   <li>Sneak + Shield raises a light shield instead: the same cost for {@link #LIGHT_FRACTION} of the
 *       durability, none of the restrictions, and no refund when you lower it. Sneak + Shield again
 *       while a light shield is up refills it, for the full cost again.</li>
 * </ul>
 * The durability lives in the synced {@link ModAttachments#SHIELD} attachment, so it is the
 * one source of truth for the server's checks, every client's bubble and the owner's HUD.
 */
public final class ShieldAbility {
	private ShieldAbility() {}

	/** Share of the Shield's durability a light shield (Sneak + Shield) gets. */
	public static final float LIGHT_FRACTION = 0.2f;

	/**
	 * A raised shield: durability {@code left} out of the {@code max} it was raised with. A
	 * {@code light} one (Sneak + Shield) doesn't stop you doing anything and gives nothing back when lowered.
	 */
	public record Charge(float left, float max, boolean light) {
		public static final StreamCodec<ByteBuf, Charge> STREAM_CODEC = StreamCodec.composite(
				ByteBufCodecs.FLOAT, Charge::left,
				ByteBufCodecs.FLOAT, Charge::max,
				ByteBufCodecs.BOOL, Charge::light,
				Charge::new);
	}

	/** Durability left, or 0 with no shield. Works on both sides (the attachment is synced). */
	public static float durability(Player player) {
		Charge charge = player.getAttached(ModAttachments.SHIELD);
		return charge == null ? 0f : charge.left();
	}

	/** Durability the current shield was raised with, or 0 with no shield (both sides). */
	public static float maxDurability(Player player) {
		Charge charge = player.getAttached(ModAttachments.SHIELD);
		return charge == null ? 0f : charge.max();
	}

	/** Share of the durability left, 0..1 (0 with no shield). For the HUD bar and the bubble. */
	public static float fraction(Player player) {
		float max = maxDurability(player);
		return max > 0f ? Math.clamp(durability(player) / max, 0f, 1f) : 0f;
	}

	/** Any shield up, light or not (it soaks up damage). */
	public static boolean isShielded(Player player) {
		return player != null && durability(player) > 0f;
	}

	/** Is the shield up a light one (Sneak + Shield)? Both sides. */
	public static boolean isLight(Player player) {
		Charge charge = player == null ? null : player.getAttached(ModAttachments.SHIELD);
		return charge != null && charge.light();
	}

	/** A full shield is up: the defensive stance, no attacking or using items. (A light shield restricts nothing.) */
	public static boolean restricts(Player player) {
		return isShielded(player) && !isLight(player);
	}

	/**
	 * Under a full shield you can't attack: no items, weapon, Launch, Seize or melee. If one is up,
	 * tells the player why (on the client this shows locally) and returns true: the action must stop.
	 */
	public static boolean refuseIfShielded(Player player) {
		if (!restricts(player)) return false;
		player.sendOverlayMessage(Component.translatable("message.jessemod.shield_up").withStyle(ChatFormatting.AQUA));
		return true;
	}

	/**
	 * Shield key: raise the shield (a light one with {@code light}: Sneak held), or lower it if it's
	 * already up (a full one refunds energy for the durability left, a light one nothing). Sneak + Shield
	 * on a light shield refills it instead.
	 */
	public static void toggle(ServerPlayer player, boolean light) {
		if (player.isSpectator() || !player.isAlive()) return;
		PowerState state = PowerManager.get(player);
		float left = durability(player);
		if (left > 0f) {
			if (light && isLight(player)) refillLight(player, state, left);
			else lower(player, state, left, false);
			return;
		}
		// Lowering is always allowed (it may have been locked while up); raising needs the unlock.
		if (Unlocks.refuseIfLocked(player, Unlock.SHIELD)) return;
		float durability = SkillTree.shieldDurability(player) * (light ? LIGHT_FRACTION : 1f);
		if (durability <= 0f || !PowerManager.trySpendEnergy(player, state, PowerConfig.SHIELD_COST)) return;
		player.setAttached(ModAttachments.SHIELD, new Charge(durability, durability, light));
		if (!light) {
			// No finishing that bite or bow draw under the shield, and a held trigger is dropped.
			player.stopUsingItem();
			state.triggerHeld = false;
		}
		raiseEffects(player);
	}

	/**
	 * Sneak + Shield with a light shield up: back to full light durability for the full cost again.
	 * Nothing happens (and nothing is spent) if it's already full, Shield got locked, or energy is short.
	 */
	private static void refillLight(ServerPlayer player, PowerState state, float left) {
		float durability = SkillTree.shieldDurability(player) * LIGHT_FRACTION;
		if (left >= durability || Unlocks.refuseIfLocked(player, Unlock.SHIELD)) return;
		if (!PowerManager.trySpendEnergy(player, state, PowerConfig.SHIELD_COST)) return;
		player.setAttached(ModAttachments.SHIELD, new Charge(durability, durability, true));
		raiseEffects(player);
	}

	private static void raiseEffects(ServerPlayer player) {
		ServerLevel level = player.level();
		Vec3 c = player.getBoundingBox().getCenter();
		level.sendParticles(ParticleTypes.ELECTRIC_SPARK, c.x, c.y, c.z, 30, 0.7, 0.7, 0.7, 0.15);
		level.playSound(null, c.x, c.y, c.z, SoundEvents.BEACON_ACTIVATE, SoundSource.PLAYERS, 0.8f, 1.8f);
	}

	/** Takes the shield down as if it were at full durability (full energy back, light or not), e.g. when Shield gets locked. */
	public static void lowerWithFullRefund(ServerPlayer player) {
		if (isShielded(player)) lower(player, PowerManager.get(player), maxDurability(player), true);
	}

	/**
	 * The Shield skill went down a level while the shield is up: it can't hold more than the new
	 * level gives. (Losing the skill entirely lowers it with a full refund instead; see Unlocks.)
	 */
	public static void clampToMax(ServerPlayer player) {
		Charge charge = player.getAttached(ModAttachments.SHIELD);
		float max = SkillTree.shieldDurability(player);
		if (charge != null && charge.light()) max *= LIGHT_FRACTION;
		if (charge == null || max <= 0f || charge.max() <= max) return;
		player.setAttached(ModAttachments.SHIELD, new Charge(Math.min(charge.left(), max), max, charge.light()));
	}

	/** Lowered on purpose: refund the share of the cost that the durability left is worth (nothing for a light shield). */
	private static void lower(ServerPlayer player, PowerState state, float left, boolean evenLight) {
		float max = maxDurability(player);
		boolean light = isLight(player);
		player.removeAttached(ModAttachments.SHIELD);
		if (!player.isCreative() && max > 0f && (!light || evenLight)) {
			PowerManager.refundEnergy(player, state, PowerConfig.SHIELD_COST * Math.min(1f, left / max));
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
			player.setAttached(ModAttachments.SHIELD, new Charge(left - absorbed, maxDurability(player), isLight(player)));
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

	/** Per tick: the shield can't survive spectator mode, and nothing is used while a full one is up. */
	public static void tick(ServerPlayer player) {
		if (!isShielded(player)) return;
		if (player.isSpectator()) {
			player.removeAttached(ModAttachments.SHIELD);
			return;
		}
		if (player.isUsingItem() && !isLight(player)) player.stopUsingItem();
	}

	/** On death the bubble goes with you (the respawned player starts without one anyway). */
	public static void onDeath(LivingEntity entity) {
		if (entity instanceof ServerPlayer player && isShielded(player)) {
			player.removeAttached(ModAttachments.SHIELD);
		}
	}
}
