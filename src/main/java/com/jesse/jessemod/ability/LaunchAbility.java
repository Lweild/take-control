package com.jesse.jessemod.ability;

import com.jesse.jessemod.entity.LaunchedBlockEntity;
import com.jesse.jessemod.power.Hitscan;
import com.jesse.jessemod.power.PowerConfig;
import com.jesse.jessemod.power.PowerManager;
import com.jesse.jessemod.power.PowerState;
import com.jesse.jessemod.power.Unlock;
import com.jesse.jessemod.power.Unlocks;
import com.jesse.jessemod.registry.ModDamageTypes;
import com.jesse.jessemod.registry.ModEntities;
import com.jesse.jessemod.registry.ModTags;
import com.jesse.jessemod.skill.SkillTree;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.core.particles.ParticleTypes;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.sounds.SoundSource;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.Mob;
import net.minecraft.world.entity.boss.enderdragon.EnderDragon;
import net.minecraft.world.entity.boss.wither.WitherBoss;
import net.minecraft.world.entity.item.PrimedTnt;
import net.minecraft.world.entity.player.Inventory;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.entity.projectile.Projectile;
import net.minecraft.world.entity.projectile.arrow.AbstractArrow;
import net.minecraft.world.item.BlockItem;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.entity.EntityTypes;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.item.Items;
import net.minecraft.tags.ItemTags;
import net.minecraft.world.level.BlockGetter;
import net.minecraft.world.level.ClipContext;
import net.minecraft.world.level.EmptyBlockGetter;
import net.minecraft.world.level.block.LiquidBlock;
import net.minecraft.world.level.block.RenderShape;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.material.PushReaction;
import net.minecraft.world.phys.BlockHitResult;
import net.minecraft.world.phys.HitResult;
import net.minecraft.world.phys.Vec3;
import com.jesse.jessemod.item.ServiceWeaponItem;
import net.minecraft.ChatFormatting;
import net.minecraft.network.chat.Component;

import java.util.ArrayList;
import java.util.LinkedHashSet;
import java.util.List;

/**
 * Launch: rip blocks out of the world, catch projectiles (arrows, fireballs...), pick up the body
 * of a badly hurt mob (it dies on pickup), or take blocks from your hotbar; hold up to three at
 * once, and throw them all together. Costs, damage and what's unlocked come from the skill tree.
 * <ul>
 *   <li>Launch key with empty hands: pick up the highlighted projectile / mob / block (in that priority).</li>
 *   <li>Sneak + Launch (or Sneak + right-click while holding): take a block from the offhand / hotbar.</li>
 *   <li>Right-click while holding: pick up another one (max 3).</li>
 *   <li>Launch key while holding: throw everything. Objects are dealt out to the
 *       aimed-at targets in turn: one target takes all, three targets one each.</li>
 *   <li>Cancel key: blocks fly home and are placed back; bodies dissolve.</li>
 *   <li>TNT (caught lit, or a TNT block from the world or the inventory) explodes where a throw ends,
 *       with one Charge round's blast and no block damage; cancelled, it's put back unlit.</li>
 * </ul>
 */
public final class LaunchAbility {
	private LaunchAbility() {}

	/** Shared by the client highlight and the server check so they always agree. */
	public static boolean isLaunchable(BlockGetter level, BlockPos pos, BlockState state) {
		if (state.isAir() || state.getBlock() instanceof LiquidBlock || state.hasBlockEntity()) return false;
		if (state.getRenderShape() != RenderShape.MODEL) return false;
		if (state.getCollisionShape(level, pos).isEmpty()) return false;
		PushReaction push = state.getPistonPushReaction();
		if (push == PushReaction.DESTROY) return false; // doors, beds, plants: would break their other half
		float hardness = state.getDestroySpeed(level, pos);
		return hardness >= 0f && hardness <= PowerConfig.LAUNCH_MAX_HARDNESS;
	}

	/** Has at least one side open to air, so it reads as "loose debris" rather than buried rock. */
	public static boolean isExposed(BlockGetter level, BlockPos pos) {
		for (Direction dir : Direction.values()) {
			BlockPos side = pos.relative(dir);
			if (level.getBlockState(side).getCollisionShape(level, side).isEmpty()) return true;
		}
		return false;
	}

	/** Can {@code player} pick up this mob's body? Shared by client highlight and server check. */
	public static boolean isPickableMob(Player player, Entity entity) {
		if (!Unlocks.has(player, Unlock.LAUNCH_BODIES)) return false;
		if (!(entity instanceof Mob mob) || !mob.isAlive() || mob instanceof WitherBoss || mob instanceof EnderDragon) return false;
		if (SeizeAbility.isAllyOf(mob, player) || !Hitscan.canHit(player, mob)) return false;
		return mob.getHealth() <= mob.getMaxHealth() * SkillTree.launchPickupHealthFraction(player);
	}

	// ---- Projectiles (shared by the client highlight and the server check) -----------

	/**
	 * Anything in the {@code jessemod:launchable_projectiles} tag can be caught, flying or
	 * (arrows, tridents) stuck: arrows, tridents, fireballs, wither skulls, wind charges, snowballs,
	 * potions... and lit TNT (a {@link PrimedTnt}, not a projectile: its fuse stops while it's held).
	 * Not ender pearls (someone's ride).
	 */
	public static boolean isPickableProjectile(Entity entity) {
		return (entity instanceof Projectile || entity instanceof PrimedTnt) && entity.isAlive()
				&& BuiltInRegistries.ENTITY_TYPE.wrapAsHolder(entity.getType()).is(ModTags.LAUNCHABLE_PROJECTILES);
	}

	/** Where a catchable thing is checked from: a projectile's position (a stuck arrow's tip), lit TNT's middle. */
	private static Vec3 catchPoint(Entity entity) {
		return entity instanceof Projectile ? entity.position() : entity.getBoundingBox().getCenter();
	}

	/**
	 * Can the player see the projectile? Stuck arrows have their tip inside a block, so a plain
	 * line-of-sight check fails; accept a ray that stops right at the arrow, on the arrow's side
	 * of the face it hit.
	 */
	public static boolean canSeeProjectile(Player player, Entity projectile) {
		Vec3 eye = player.getEyePosition();
		Vec3 at = catchPoint(projectile);
		BlockHitResult hit = player.level().clip(new ClipContext(eye, at, ClipContext.Block.COLLIDER, ClipContext.Fluid.NONE, player));
		if (hit.getType() == HitResult.Type.MISS) return true;
		if (hit.getLocation().distanceToSqr(at) >= 0.75 * 0.75) return false;
		// Stuck in the face we hit (its position is just outside that face), not lying behind a
		// thin block like a door, pane or slab.
		return at.subtract(hit.getLocation()).dot(hit.getDirection().getUnitVec3()) > -0.02;
	}

	/**
	 * The projectile Launch would catch, or null. Projectiles win over mobs and blocks: any visible
	 * one in grab range that is near the crosshair (within {@link PowerConfig#LAUNCH_ARROW_CONE_DEG})
	 * or close to you (within {@link PowerConfig#LAUNCH_ARROW_NEARBY}); closest to the crosshair first.
	 */
	public static Entity findProjectile(Player player) {
		if (!Unlocks.has(player, Unlock.LAUNCH_PROJECTILES)) return null; // locked: the block/mob behind it is picked instead
		Vec3 eye = player.getEyePosition();
		Vec3 look = player.getViewVector(1f);
		double cosCone = Math.cos(Math.toRadians(PowerConfig.LAUNCH_ARROW_CONE_DEG));
		Entity best = null;
		double bestScore = Double.MAX_VALUE;
		for (Entity projectile : player.level().getEntities(player,
				player.getBoundingBox().inflate(PowerConfig.LAUNCH_GRAB_RANGE), LaunchAbility::isPickableProjectile)) {
			Vec3 to = catchPoint(projectile).subtract(eye);
			double dist = to.length();
			if (dist > PowerConfig.LAUNCH_GRAB_RANGE || dist < 1.0E-3) continue;
			double cos = to.dot(look) / dist;
			if (cos < cosCone && dist > PowerConfig.LAUNCH_ARROW_NEARBY) continue;
			if (!canSeeProjectile(player, projectile)) continue;
			// Angle off the crosshair first; distance only breaks near-ties.
			double score = (1.0 - cos) * 100.0 + dist * 0.01;
			if (score < bestScore) {
				bestScore = score;
				best = projectile;
			}
		}
		return best;
	}

	// ---- Inventory blocks (Sneak + Launch) --------------------------------------

	/** A block item whose block could be launched (same rules as blocks in the world). */
	public static boolean isLaunchableItem(ItemStack stack) {
		return !stack.isEmpty() && stack.getItem() instanceof BlockItem blockItem
				&& isLaunchable(EmptyBlockGetter.INSTANCE, BlockPos.ZERO, blockItem.getBlock().defaultBlockState());
	}

	/** An arrow item (arrow, spectral, tipped): launchable from the inventory once projectiles can be caught. */
	public static boolean isLaunchableArrow(Player player, ItemStack stack) {
		return !stack.isEmpty() && stack.is(ItemTags.ARROWS) && Unlocks.has(player, Unlock.LAUNCH_PROJECTILES);
	}

	/** What Sneak + Launch can take from a slot: a launchable block, or an arrow. */
	private static boolean isLaunchableFromInventory(Player player, ItemStack stack) {
		return isLaunchableItem(stack) || isLaunchableArrow(player, stack);
	}

	/**
	 * Which inventory slot Sneak + Launch takes a block or an arrow from, or -1 if none:
	 * <ol>
	 *   <li>the offhand;</li>
	 *   <li>the hotbar to the right of the Service Weapon, nearest first;</li>
	 *   <li>then the hotbar to its left, nearest first.</li>
	 * </ol>
	 * The rest of the inventory is never used. Without the weapon on the hotbar, the selected
	 * slot is the starting point (and is itself checked first).
	 */
	public static int findInventoryBlockSlot(Player player) {
		Inventory inventory = player.getInventory();
		if (isLaunchableFromInventory(player, inventory.getItem(Inventory.SLOT_OFFHAND))) return Inventory.SLOT_OFFHAND;
		int hotbar = Inventory.getSelectionSize();
		int anchor = weaponHotbarSlot(player);
		if (isLaunchableFromInventory(player, inventory.getItem(anchor))) return anchor; // only when the weapon isn't there
		for (int i = anchor + 1; i < hotbar; i++) {
			if (isLaunchableFromInventory(player, inventory.getItem(i))) return i;
		}
		for (int i = anchor - 1; i >= 0; i--) {
			if (isLaunchableFromInventory(player, inventory.getItem(i))) return i;
		}
		return -1;
	}

	/** Hotbar slot of the Service Weapon: the selected one if it's in hand, else the first on the hotbar, else the selected slot. */
	private static int weaponHotbarSlot(Player player) {
		Inventory inventory = player.getInventory();
		int selected = inventory.getSelectedSlot();
		if (inventory.getItem(selected).getItem() instanceof ServiceWeaponItem) return selected;
		for (int i = 0; i < Inventory.getSelectionSize(); i++) {
			if (inventory.getItem(i).getItem() instanceof ServiceWeaponItem) return i;
		}
		return selected;
	}

	// ---- Grab -----------------------------------------------------------------

	/** Grab from the world: a projectile or mob body if {@code entityId} is set, else the block at {@code pos}. */
	public static void grab(ServerPlayer player, BlockPos pos, int entityId) {
		if (ShieldAbility.refuseIfShielded(player)) return;
		PowerState state = PowerManager.get(player);
		List<LaunchedBlockEntity> held = getHeld(player, state);
		if (player.isSpectator() || refuseIfFull(player, held)) return;
		int slot = freeSlot(held);
		if (entityId >= 0) {
			Entity entity = player.level().getEntity(entityId);
			if (entity instanceof Projectile || entity instanceof PrimedTnt) {
				grabProjectile(player, state, entity, slot);
			} else {
				grabMob(player, state, entityId, slot);
			}
		} else {
			grabBlock(player, state, pos, slot);
		}
	}

	private static void grabProjectile(ServerPlayer player, PowerState state, Entity projectile, int slot) {
		ServerLevel level = player.level();
		if (!isPickableProjectile(projectile)) return;
		if (Unlocks.refuseIfLocked(player, Unlock.LAUNCH_PROJECTILES)) return;
		if (player.getEyePosition().distanceTo(catchPoint(projectile)) > PowerConfig.LAUNCH_GRAB_RANGE + 2.0) return;
		if (!canSeeProjectile(player, projectile)) return;
		if (!PowerManager.trySpendEnergy(player, state, SkillTree.launchCost(player))) return;

		LaunchedBlockEntity object;
		if (projectile instanceof PrimedTnt tnt) {
			// The lit TNT itself goes away, so its fuse can't run out while it's held.
			object = LaunchedBlockEntity.createTnt(level, tnt, player, slot);
		} else {
			// Cancelling drops an arrow (or a trident: the exact item, enchantments and all) as an item,
			// but only if it could have been picked up anyway (no duping skeleton arrows, Drowned
			// tridents or creative / Infinity shots). Other projectiles just fizzle out.
			ItemStack pickup = projectile instanceof AbstractArrow arrow && arrow.pickup == AbstractArrow.Pickup.ALLOWED
					? arrow.getPickupItemStackOrigin().copyWithCount(1) : ItemStack.EMPTY;
			object = LaunchedBlockEntity.createProjectile(level, projectile, player, slot, pickup);
		}
		// Removing it also ends a Loyalty trident's flight home: the held object is now the only copy.
		projectile.discard();
		level.addFreshEntity(object);
		state.heldIds.add(object.getId());
		level.playSound(null, object.getX(), object.getY(), object.getZ(), SoundEvents.ILLUSIONER_MIRROR_MOVE, SoundSource.PLAYERS, 0.8f, 1.8f);
	}

	/** Sneak + Launch: take one block from the offhand / hotbar (see {@link #findInventoryBlockSlot}). */
	public static void grabFromInventory(ServerPlayer player) {
		if (Unlocks.refuseIfLocked(player, Unlock.LAUNCH_INVENTORY) || ShieldAbility.refuseIfShielded(player)) return;
		PowerState state = PowerManager.get(player);
		List<LaunchedBlockEntity> held = getHeld(player, state);
		if (player.isSpectator() || refuseIfFull(player, held)) return;
		int invSlot = findInventoryBlockSlot(player);
		if (invSlot < 0) {
			player.sendOverlayMessage(Component.translatable("message.jessemod.launch_no_blocks").withStyle(ChatFormatting.RED));
			return;
		}
		if (!PowerManager.trySpendEnergy(player, state, SkillTree.launchCost(player))) return;

		ItemStack stack = player.getInventory().getItem(invSlot);
		boolean arrow = isLaunchableArrow(player, stack);
		EntityType<?> arrowType = stack.is(Items.SPECTRAL_ARROW) ? EntityTypes.SPECTRAL_ARROW : EntityTypes.ARROW;
		BlockState blockState = arrow ? null : ((BlockItem) stack.getItem()).getBlock().defaultBlockState();
		// Creative doesn't use up items (like placing); then there's nothing to give back either.
		ItemStack taken = player.hasInfiniteMaterials() ? ItemStack.EMPTY : stack.split(1);
		LaunchedBlockEntity object = arrow
				? LaunchedBlockEntity.createArrowFromInventory(player.level(), arrowType, player, freeSlot(held), taken)
				: LaunchedBlockEntity.createFromInventory(player.level(), blockState, player, freeSlot(held), taken);
		player.level().addFreshEntity(object);
		state.heldIds.add(object.getId());
		player.level().playSound(null, player.getX(), player.getY(), player.getZ(),
				SoundEvents.ILLUSIONER_MIRROR_MOVE, SoundSource.PLAYERS, 0.8f, 1.2f);
	}

	private static void grabBlock(ServerPlayer player, PowerState state, BlockPos pos, int slot) {
		ServerLevel level = player.level();
		if (player.getEyePosition().distanceTo(Vec3.atCenterOf(pos)) > PowerConfig.LAUNCH_GRAB_RANGE + 2.0) return;
		if (!level.isLoaded(pos)) return;
		BlockState blockState = level.getBlockState(pos);
		if (!isLaunchable(level, pos, blockState)) return;
		if (!player.mayBuild() || !level.mayInteract(player, pos)) return;
		if (!PowerManager.trySpendEnergy(player, state, SkillTree.launchCost(player))) return;

		// destroyBlock plays the vanilla break particles/sound; no drops, the block becomes the projectile.
		level.destroyBlock(pos, false, player);
		LaunchedBlockEntity entity = LaunchedBlockEntity.create(level, pos, blockState, player, slot);
		level.addFreshEntity(entity);
		state.heldIds.add(entity.getId());
		level.playSound(null, pos, SoundEvents.ILLUSIONER_MIRROR_MOVE, SoundSource.PLAYERS, 0.8f, 1.4f);
	}

	private static void grabMob(ServerPlayer player, PowerState state, int mobId, int slot) {
		ServerLevel level = player.level();
		Entity entity = level.getEntity(mobId);
		if (!(entity instanceof Mob mob) || !isPickableMob(player, mob)) return;
		if (player.getEyePosition().distanceTo(mob.getBoundingBox().getCenter()) > PowerConfig.LAUNCH_GRAB_RANGE + 2.0) return;
		if (!player.hasLineOfSight(mob)) return;
		if (!PowerManager.trySpendEnergy(player, state, SkillTree.launchCost(player))) return;

		// Picking it up kills it, credited to the player (normal loot + XP, kill stats).
		// The real mob is then removed and its body becomes the projectile.
		LaunchedBlockEntity body = LaunchedBlockEntity.createBody(level, mob, player, slot);
		mob.setLastHurtByPlayer(player, 100);
		mob.die(ModDamageTypes.launch(level, player, player));
		mob.discard();
		level.addFreshEntity(body);
		state.heldIds.add(body.getId());

		level.sendParticles(ParticleTypes.SOUL, mob.getX(), mob.getY() + mob.getBbHeight() * 0.5, mob.getZ(),
				8, 0.3, 0.4, 0.3, 0.02);
		level.playSound(null, mob.getX(), mob.getY(), mob.getZ(), SoundEvents.ILLUSIONER_MIRROR_MOVE, SoundSource.PLAYERS, 0.8f, 0.8f);
	}

	/**
	 * Already holding as many as this player may? Holding the config maximum is silent (the HUD
	 * shows it); stopping short of it because holding 3 is locked says so.
	 */
	private static boolean refuseIfFull(ServerPlayer player, List<LaunchedBlockEntity> held) {
		if (held.size() >= PowerConfig.LAUNCH_MAX_HELD) return true;
		if (held.size() < Unlocks.maxHeld(player)) return false;
		Unlocks.refuseIfLocked(player, Unlock.LAUNCH_HOLD_3);
		return true;
	}

	/** First of slots 0..2 not used by a held object, so they spread around the view. */
	private static int freeSlot(List<LaunchedBlockEntity> held) {
		for (int slot = 0; slot < PowerConfig.LAUNCH_MAX_HELD; slot++) {
			final int s = slot;
			if (held.stream().noneMatch(e -> e.getSlot() == s)) return slot;
		}
		return 0;
	}

	// ---- Throw ----------------------------------------------------------------

	public static void throwAll(ServerPlayer player, List<Integer> targetIds) {
		// Held objects wait under the shield; they can be thrown once it drops (or cancelled any time).
		if (ShieldAbility.refuseIfShielded(player)) return;
		PowerState state = PowerManager.get(player);
		List<LaunchedBlockEntity> held = getHeld(player, state);
		if (held.isEmpty() || player.isSpectator()) return;

		// Re-validate every requested target; keep the client's order (primary first).
		List<Entity> targets = new ArrayList<>();
		for (int id : new LinkedHashSet<>(targetIds)) {
			Entity e = player.level().getEntity(id);
			if (e != null && Hitscan.isTargetable(player, e) && e.distanceTo(player) <= PowerConfig.LAUNCH_TARGET_RANGE + 4.0) {
				targets.add(e);
			}
		}

		// Pair objects and targets left-to-right on screen so their flight paths don't cross
		// (a block crossing in front of another target would hit that one instead).
		// Enough targets: one each. Fewer: contiguous groups (3 on 2 -> L,L,R). One: all on it.
		if (targets.size() > held.size()) targets = new ArrayList<>(targets.subList(0, held.size()));
		Vec3 eye = player.getEyePosition();
		float yawRad = player.getYRot() * net.minecraft.util.Mth.DEG_TO_RAD;
		Vec3 right = new Vec3(-net.minecraft.util.Mth.cos(yawRad), 0, -net.minecraft.util.Mth.sin(yawRad));
		java.util.Comparator<Entity> leftToRight =
				java.util.Comparator.comparingDouble(e -> -e.position().subtract(eye).dot(right));
		held.sort(leftToRight);
		targets.sort(leftToRight);

		Vec3 crosshair = null; // worked out once, only if a projectile needs it
		float doubleHitChance = SkillTree.launchDoubleHitChance(player);
		for (int i = 0; i < held.size(); i++) {
			LaunchedBlockEntity object = held.get(i);
			Entity target = targets.isEmpty() ? null : targets.get(i * targets.size() / held.size());
			Vec3 dir;
			if (target != null) {
				dir = target.getBoundingBox().getCenter().subtract(object.center());
			} else if (object.isProjectile() || object.explodesOnImpact()) {
				// No glowing target: arrows (and TNT, lit or not) fly in a straight line to exactly where the crosshair is
				// (they're held off to the side, so the plain view direction would miss it).
				if (crosshair == null) crosshair = crosshairPoint(player);
				dir = crosshair.subtract(object.center());
			} else {
				dir = player.getViewVector(1f);
			}
			boolean doubleHit = doubleHitChance > 0f && player.getRandom().nextFloat() < doubleHitChance;
			object.launch(target, dir, doubleHit);
		}
		state.heldIds.clear();
		player.level().playSound(null, player.getX(), player.getY(), player.getZ(),
				SoundEvents.BREEZE_SHOOT, SoundSource.PLAYERS, 1.0f, 0.7f);
	}

	/** Far enough that an arrow aimed at open sky still flies straight along the crosshair. */
	private static final double CROSSHAIR_RANGE = 128.0;

	/** The point under the crosshair: the first mob or block along the view, or far along it. */
	public static Vec3 crosshairPoint(ServerPlayer player) {
		Hitscan.Result trace = Hitscan.trace(player.level(), player, player.getEyePosition(), player.getViewVector(1f),
				CROSSHAIR_RANGE, 1, 0);
		return trace.hits().isEmpty() ? trace.end() : trace.hits().getFirst().point();
	}

	// ---- Cancel ---------------------------------------------------------------

	/**
	 * Blocks fly back and are placed where they came from (inventory blocks fly back into the
	 * inventory, lit TNT flies back and is placed as unlit TNT); bodies dissolve; arrows and
	 * tridents drop, other projectiles fizzle. Energy is refunded.
	 */
	public static void cancel(ServerPlayer player) {
		PowerState state = PowerManager.get(player);
		List<LaunchedBlockEntity> held = getHeld(player, state);
		if (held.isEmpty()) return;
		for (LaunchedBlockEntity object : held) {
			object.cancel();
		}
		PowerManager.refundEnergy(player, state, SkillTree.launchCost(player) * held.size());
		state.heldIds.clear();
		player.level().playSound(null, player.getX(), player.getY(), player.getZ(),
				SoundEvents.ILLUSIONER_MIRROR_MOVE, SoundSource.PLAYERS, 0.7f, 0.9f);
	}

	// ---- Bookkeeping ----------------------------------------------------------

	/** The objects this player is holding (also forgets ones that vanished or were thrown). */
	public static List<LaunchedBlockEntity> getHeld(ServerPlayer player, PowerState state) {
		List<LaunchedBlockEntity> held = new ArrayList<>();
		state.heldIds.removeIf(id -> {
			Entity e = player.level().getEntity(id);
			if (e instanceof LaunchedBlockEntity object && !object.isRemoved() && object.isHeld()
					&& object.getOwnerId() == player.getId()) {
				held.add(object);
				return false;
			}
			return true;
		});
		return held;
	}

	/**
	 * Settle every object {@code player} holds (or that is flying back to them) in {@code level}
	 * right now. Called when the player logs out, the server stops, or they change level:
	 * Launch objects are never saved, so an inventory block waiting to tick home would be lost.
	 * A thrown trident still in flight is settled too (into the inventory); other thrown objects
	 * carry on (thrown TNT still explodes where it lands; held TNT is put back, never exploded).
	 */
	public static void settleAll(ServerPlayer player, ServerLevel level) {
		for (LaunchedBlockEntity object : level.getEntities(ModEntities.LAUNCHED_BLOCK,
				e -> e.getOwnerId() == player.getId() && (!e.isLaunched() || e.isTrident()))) {
			object.settleNow(player);
		}
		PowerManager.get(player).heldIds.clear();
	}

	public static void tick(ServerPlayer player, PowerState state) {
		if (!state.heldIds.isEmpty()) getHeld(player, state); // forget held objects that are gone
	}
}
