package com.jesse.jessemod.entity;

import com.jesse.jessemod.power.Hitscan;
import com.jesse.jessemod.power.PowerConfig;
import com.jesse.jessemod.registry.ModDamageTypes;
import com.jesse.jessemod.registry.ModEntities;
import com.jesse.jessemod.skill.SkillTree;
import net.minecraft.core.BlockPos;
import net.minecraft.core.particles.BlockParticleOption;
import net.minecraft.core.particles.ParticleTypes;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.network.syncher.EntityDataAccessor;
import net.minecraft.network.syncher.EntityDataSerializers;
import net.minecraft.network.syncher.SynchedEntityData;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import com.jesse.jessemod.power.PowerManager;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.sounds.SoundSource;
import net.minecraft.util.Mth;
import net.minecraft.world.damagesource.DamageSource;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.entity.EntityTypes;
import net.minecraft.world.entity.Mob;
import net.minecraft.world.entity.item.ItemEntity;
import net.minecraft.world.entity.item.PrimedTnt;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.entity.projectile.ProjectileUtil;
import net.minecraft.world.entity.projectile.arrow.AbstractArrow;
import net.minecraft.world.entity.projectile.arrow.ThrownTrident;
import net.minecraft.world.item.enchantment.EnchantmentHelper;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.level.ClipContext;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.storage.ValueInput;
import net.minecraft.world.level.storage.ValueOutput;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.BlockHitResult;
import net.minecraft.world.phys.EntityHitResult;
import net.minecraft.world.phys.HitResult;
import net.minecraft.world.phys.Vec3;
import net.minecraft.world.phys.shapes.CollisionContext;

/**
 * Something held by Launch ({@link #getKind() kind}): a block torn out of the world, the body
 * of a weakened mob (which died when it was picked up), a caught projectile (arrow, trident,
 * fireball...), a block taken from the owner's inventory, or caught lit TNT (its fuse is gone:
 * it explodes only when it hits something after being thrown).
 * <p>
 * HELD: hovers in one of three slots around the owner's view.<br>
 * LAUNCHED: flies at its target (homing) and shatters on impact. Projectiles and dense objects
 * keep going through their target and hit mobs right behind it too (collateral).<br>
 * RETURNING: launch was cancelled; a world block flies home and re-places itself, an
 * inventory block flies back into the owner's inventory. A cancelled body just dissolves
 * (it's dead), a cancelled arrow or trident drops as an item (if it could be picked up), other
 * projectiles fizzle, lit TNT flies home and is placed as unlit TNT; an unlit TNT block comes back
 * like any other block. Held or cancelled TNT never explodes.<br>
 * A thrown trident drops as its item where it hits (same stack: nothing is lost or duplicated).
 * Thrown TNT ({@link #explodesOnImpact}: caught lit TNT, or an unlit TNT block from the world or the
 * inventory) explodes wherever its flight ends, with one Charge round's blast credited to the owner
 * (no block damage, no fire: {@link ChargeRoundEntity#blast}); that blast replaces the impact hit.
 * <p>
 * Impact damage gets the owner's Launch skill bonuses (see {@link SkillTree#launchDamageMultiplier}).
 * A thrown fireball never explodes or sets fires: it hits like any other projectile.
 * <p>
 * Movement runs on both client and server from the same synced inputs, so the
 * client sees it move with no lag; the server alone decides hits and placement.
 */
public class LaunchedBlockEntity extends Entity {
	public static final byte MODE_HELD = 0;
	public static final byte MODE_LAUNCHED = 1;
	public static final byte MODE_RETURNING = 2;

	public static final byte KIND_BLOCK = 0;
	public static final byte KIND_BODY = 1;
	/** A caught projectile: drawn by its own vanilla renderer (arrow, fireball, snowball...). */
	public static final byte KIND_PROJECTILE = 2;
	public static final byte KIND_INVENTORY_BLOCK = 3;
	/**
	 * Caught lit TNT: a block (the TNT block state, placed back unlit on cancel) drawn as a
	 * blinking TNT entity (its type sits in the mob-type field), that explodes on impact.
	 */
	public static final byte KIND_TNT = 4;

	private static final EntityDataAccessor<BlockState> DATA_BLOCK =
			SynchedEntityData.defineId(LaunchedBlockEntity.class, EntityDataSerializers.BLOCK_STATE);
	private static final EntityDataAccessor<Byte> DATA_KIND =
			SynchedEntityData.defineId(LaunchedBlockEntity.class, EntityDataSerializers.BYTE);
	/** Registry id of the body's mob type or the projectile's entity type, or -1 for a block. */
	private static final EntityDataAccessor<Integer> DATA_MOB_TYPE =
			SynchedEntityData.defineId(LaunchedBlockEntity.class, EntityDataSerializers.INT);
	private static final EntityDataAccessor<Integer> DATA_OWNER =
			SynchedEntityData.defineId(LaunchedBlockEntity.class, EntityDataSerializers.INT);
	private static final EntityDataAccessor<Integer> DATA_TARGET =
			SynchedEntityData.defineId(LaunchedBlockEntity.class, EntityDataSerializers.INT);
	private static final EntityDataAccessor<Byte> DATA_MODE =
			SynchedEntityData.defineId(LaunchedBlockEntity.class, EntityDataSerializers.BYTE);
	private static final EntityDataAccessor<Byte> DATA_SLOT =
			SynchedEntityData.defineId(LaunchedBlockEntity.class, EntityDataSerializers.BYTE);
	private static final EntityDataAccessor<BlockPos> DATA_ORIGIN =
			SynchedEntityData.defineId(LaunchedBlockEntity.class, EntityDataSerializers.BLOCK_POS);
	/** A caught trident is enchanted: the client draws it with the glint (it never sees the item). */
	private static final EntityDataAccessor<Boolean> DATA_FOIL =
			SynchedEntityData.defineId(LaunchedBlockEntity.class, EntityDataSerializers.BOOLEAN);

	private static final double BLOCK_HALF = 0.49;
	private static final double HOMING = 0.35;
	private static final double RETURN_SPEED = 0.9;
	private static final int MAX_RETURN_TICKS = 60;

	/** Held objects are drawn at this size so three of them leave the view clear; thrown ones are full size. */
	public static final float HELD_RENDER_SCALE = 0.55f;
	/** How much of the size change happens per tick when an object is picked up or thrown. */
	private static final float RENDER_SCALE_STEP = 0.15f;

	private int flightTicks;
	private int heldTicks;
	/** Server only: the mastery roll for this throw, shared by its direct hit and any secondary targets. */
	private boolean doubleHit;
	/** Client only: the drawn size, easing toward {@link #HELD_RENDER_SCALE} while held and 1 otherwise. */
	private float renderScale = 1f;
	private float renderScaleO = 1f;
	/**
	 * Server only: what to give back on cancel. The block item taken from the inventory, or an
	 * arrow's pickup item (empty if the arrow couldn't be picked up, for other projectiles, or if
	 * nothing was consumed in creative).
	 */
	private ItemStack returnStack = ItemStack.EMPTY;

	public LaunchedBlockEntity(EntityType<? extends LaunchedBlockEntity> type, Level level) {
		super(type, level);
		this.noPhysics = true;
	}

	public static LaunchedBlockEntity create(Level level, BlockPos pos, BlockState state, Player owner, int slot) {
		LaunchedBlockEntity e = new LaunchedBlockEntity(ModEntities.LAUNCHED_BLOCK, level);
		e.entityData.set(DATA_BLOCK, state);
		e.entityData.set(DATA_OWNER, owner.getId());
		e.entityData.set(DATA_ORIGIN, pos.immutable());
		e.entityData.set(DATA_SLOT, (byte) slot);
		e.setPos(pos.getX() + 0.5, pos.getY(), pos.getZ() + 0.5);
		return e;
	}

	/** The body of {@code mob}, which the caller has already killed. */
	public static LaunchedBlockEntity createBody(Level level, Mob mob, Player owner, int slot) {
		LaunchedBlockEntity e = new LaunchedBlockEntity(ModEntities.LAUNCHED_BLOCK, level);
		e.entityData.set(DATA_KIND, KIND_BODY);
		e.entityData.set(DATA_MOB_TYPE, BuiltInRegistries.ENTITY_TYPE.getId(mob.getType()));
		e.entityData.set(DATA_OWNER, owner.getId());
		e.entityData.set(DATA_ORIGIN, mob.blockPosition());
		e.entityData.set(DATA_SLOT, (byte) slot);
		e.setPos(mob.position());
		e.setYRot(mob.getYRot());
		return e;
	}

	/** A projectile caught out of the world (the caller removes the real one). {@code pickup} is returned on cancel. */
	public static LaunchedBlockEntity createProjectile(Level level, Entity projectile, Player owner, int slot, ItemStack pickup) {
		LaunchedBlockEntity e = new LaunchedBlockEntity(ModEntities.LAUNCHED_BLOCK, level);
		e.entityData.set(DATA_KIND, KIND_PROJECTILE);
		e.entityData.set(DATA_MOB_TYPE, BuiltInRegistries.ENTITY_TYPE.getId(projectile.getType()));
		e.entityData.set(DATA_OWNER, owner.getId());
		e.entityData.set(DATA_ORIGIN, projectile.blockPosition());
		e.entityData.set(DATA_SLOT, (byte) slot);
		e.returnStack = pickup;
		if (projectile instanceof ThrownTrident trident) e.entityData.set(DATA_FOIL, trident.isFoil());
		e.setPos(projectile.position());
		return e;
	}

	/** Lit TNT caught out of the world (the caller removes it, fuse and all). Cancel puts it back as unlit TNT. */
	public static LaunchedBlockEntity createTnt(Level level, PrimedTnt tnt, Player owner, int slot) {
		LaunchedBlockEntity e = new LaunchedBlockEntity(ModEntities.LAUNCHED_BLOCK, level);
		e.entityData.set(DATA_KIND, KIND_TNT);
		// Always plain TNT, whatever block a summoned primed TNT showed: cancel places this block.
		e.entityData.set(DATA_BLOCK, Blocks.TNT.defaultBlockState());
		e.entityData.set(DATA_MOB_TYPE, BuiltInRegistries.ENTITY_TYPE.getId(EntityTypes.TNT));
		e.entityData.set(DATA_OWNER, owner.getId());
		e.entityData.set(DATA_ORIGIN, tnt.blockPosition());
		e.entityData.set(DATA_SLOT, (byte) slot);
		e.setPos(tnt.position());
		return e;
	}

	/**
	 * A block taken from the owner's inventory: it appears just in front of them.
	 * {@code taken} (the consumed item, empty in creative) goes back to them on cancel.
	 */
	public static LaunchedBlockEntity createFromInventory(Level level, BlockState state, Player owner, int slot, ItemStack taken) {
		LaunchedBlockEntity e = new LaunchedBlockEntity(ModEntities.LAUNCHED_BLOCK, level);
		e.entityData.set(DATA_KIND, KIND_INVENTORY_BLOCK);
		e.entityData.set(DATA_BLOCK, state);
		e.entityData.set(DATA_OWNER, owner.getId());
		e.entityData.set(DATA_ORIGIN, owner.blockPosition());
		e.entityData.set(DATA_SLOT, (byte) slot);
		e.returnStack = taken;
		Vec3 start = owner.getEyePosition().add(owner.getViewVector(1f).scale(0.8));
		e.setPos(start.x, start.y - BLOCK_HALF, start.z);
		return e;
	}

	/**
	 * An arrow taken from the owner's inventory (Sneak + Launch): a projectile like a caught arrow,
	 * appearing just in front of them. {@code taken} (the consumed arrow, empty in creative) drops on cancel.
	 */
	public static LaunchedBlockEntity createArrowFromInventory(Level level, EntityType<?> arrowType, Player owner, int slot, ItemStack taken) {
		LaunchedBlockEntity e = new LaunchedBlockEntity(ModEntities.LAUNCHED_BLOCK, level);
		e.entityData.set(DATA_KIND, KIND_PROJECTILE);
		e.entityData.set(DATA_MOB_TYPE, BuiltInRegistries.ENTITY_TYPE.getId(arrowType));
		e.entityData.set(DATA_OWNER, owner.getId());
		e.entityData.set(DATA_ORIGIN, owner.blockPosition());
		e.entityData.set(DATA_SLOT, (byte) slot);
		e.returnStack = taken;
		Vec3 start = owner.getEyePosition().add(owner.getViewVector(1f).scale(0.8));
		e.setPos(start.x, start.y - e.halfHeight(), start.z);
		return e;
	}

	@Override
	protected void defineSynchedData(SynchedEntityData.Builder builder) {
		builder.define(DATA_KIND, KIND_BLOCK);
		builder.define(DATA_BLOCK, Blocks.STONE.defaultBlockState());
		builder.define(DATA_MOB_TYPE, -1);
		builder.define(DATA_OWNER, -1);
		builder.define(DATA_TARGET, -1);
		builder.define(DATA_MODE, MODE_HELD);
		builder.define(DATA_SLOT, (byte) 0);
		builder.define(DATA_ORIGIN, BlockPos.ZERO);
		builder.define(DATA_FOIL, false);
	}

	// ---- Accessors ------------------------------------------------------------

	public BlockState getBlockState() {
		return entityData.get(DATA_BLOCK);
	}

	public byte getKind() {
		return entityData.get(DATA_KIND);
	}

	/** The entity type drawn for this object (the body's mob, the projectile, or lit TNT), or null if it's a block. */
	public EntityType<?> getBodyType() {
		int id = entityData.get(DATA_MOB_TYPE);
		return id < 0 ? null : BuiltInRegistries.ENTITY_TYPE.byId(id);
	}

	public boolean isBody() {
		return getKind() == KIND_BODY;
	}

	public boolean isProjectile() {
		return getKind() == KIND_PROJECTILE;
	}

	public boolean isFromInventory() {
		return getKind() == KIND_INVENTORY_BLOCK;
	}

	/** A caught trident that was enchanted (drawn with the glint). */
	public boolean isFoil() {
		return entityData.get(DATA_FOIL);
	}

	public boolean isTnt() {
		return getKind() == KIND_TNT;
	}

	/** Plain TNT as a block (caught lit TNT, or an unlit TNT block): placing it by redstone power would light it. */
	private boolean isTntBlock() {
		return getKind() != KIND_BODY && getKind() != KIND_PROJECTILE && getBlockState().is(Blocks.TNT);
	}

	/**
	 * Goes off with one Charge round's blast where its flight ends, instead of shattering: caught lit TNT,
	 * and an unlit TNT block picked out of the world or taken from the inventory. Only when thrown:
	 * held, cancelled or settled it's put back (placed, or returned to the inventory) and never explodes.
	 */
	public boolean explodesOnImpact() {
		return isTnt() || isTntBlock();
	}

	/** A caught trident: it drops as its item wherever it ends up, so it's never lost. */
	public boolean isTrident() {
		return isProjectile() && getBodyType() == EntityTypes.TRIDENT;
	}

	/** Projectiles and dense objects punch through their target and also hit mobs right behind it. */
	public boolean piercesTarget() {
		return isProjectile() || isDense();
	}

	public BlockPos getOrigin() {
		return entityData.get(DATA_ORIGIN);
	}

	public int getOwnerId() {
		return entityData.get(DATA_OWNER);
	}

	public int getSlot() {
		return entityData.get(DATA_SLOT);
	}

	public byte getMode() {
		return entityData.get(DATA_MODE);
	}

	public boolean isHeld() {
		return getMode() == MODE_HELD;
	}

	/** Client only: the size to draw this frame (shrunk while held, see {@link #HELD_RENDER_SCALE}). */
	public float getRenderScale(float partialTick) {
		return Mth.lerp(partialTick, renderScaleO, renderScale);
	}

	public boolean isLaunched() {
		return getMode() == MODE_LAUNCHED;
	}

	private double halfHeight() {
		EntityType<?> body = getBodyType();
		return body == null ? BLOCK_HALF : body.getDimensions().height() * 0.5;
	}

	private double bodyWidth() {
		EntityType<?> body = getBodyType();
		return body == null ? 1.0 : body.getDimensions().width();
	}

	public Vec3 center() {
		return position().add(0, halfHeight(), 0);
	}

	// ---- Commands -------------------------------------------------------------

	/** Throw it from the server. {@code target} may be null to fly straight along {@code dir}. */
	public void launch(Entity target, Vec3 dir, boolean doubleHit) {
		this.doubleHit = doubleHit;
		entityData.set(DATA_TARGET, target == null ? -1 : target.getId());
		entityData.set(DATA_MODE, MODE_LAUNCHED);
		setDeltaMovement(dir.normalize().scale(PowerConfig.LAUNCH_SPEED));
	}

	/**
	 * Cancel: a world block flies home and becomes a block again, an inventory block flies back
	 * into the owner's inventory, a body simply dissolves, a projectile drops (an arrow or trident, as an
	 * item) or fizzles, lit TNT flies home and becomes an unlit TNT block (never explodes).
	 */
	public void cancel() {
		if (isBody()) {
			dissolve();
		} else if (isProjectile()) {
			dropProjectile();
		} else {
			entityData.set(DATA_MODE, MODE_RETURNING);
			flightTicks = 0;
		}
	}

	/**
	 * Where a held object wants to be. Slot 0 sits to the right of your view,
	 * slot 1 to the left, slot 2 above; bigger bodies are held a little further out.
	 */
	public static Vec3 holdCenter(Player owner, int slot, double size, float partialTick) {
		Vec3 eye = owner.getEyePosition(partialTick);
		Vec3 look = owner.getViewVector(partialTick);
		float yawRad = owner.getYRot(partialTick) * Mth.DEG_TO_RAD;
		Vec3 right = new Vec3(-Mth.cos(yawRad), 0, -Mth.sin(yawRad));
		double distance = 2.2 + size * 0.6;
		return switch (slot) {
			case 1 -> eye.add(look.scale(distance)).add(right.scale(-1.0 - size * 0.3)).add(0, -0.25, 0);
			case 2 -> eye.add(look.scale(distance + 0.4)).add(0, 0.9 + size * 0.3, 0);
			default -> eye.add(look.scale(distance)).add(right.scale(1.0 + size * 0.3)).add(0, -0.25, 0);
		};
	}

	// ---- Tick -----------------------------------------------------------------

	@Override
	public void tick() {
		super.tick();
		Level level = level();
		Entity ownerEntity = level.getEntity(getOwnerId());
		Player owner = ownerEntity instanceof Player p ? p : null;

		if (level.isClientSide()) {
			renderScaleO = renderScale;
			float target = isHeld() ? HELD_RENDER_SCALE : 1f;
			renderScale += Mth.clamp(target - renderScale, -RENDER_SCALE_STEP, RENDER_SCALE_STEP);
		}

		switch (getMode()) {
			case MODE_LAUNCHED -> tickLaunched(level, owner);
			case MODE_RETURNING -> tickReturning(level, owner);
			default -> tickHeld(level, owner);
		}
	}

	private void tickHeld(Level level, Player owner) {
		heldTicks++;
		if (owner == null || !owner.isAlive() || owner.isSpectator()) {
			// Owner gone (died, logged out): put blocks back, let bodies dissolve.
			if (!level.isClientSide()) cancel();
			return;
		}
		// A respawned player keeps the old entity id but starts with an empty held list:
		// an object its owner no longer lists is orphaned, so settle it the same way.
		if (!level.isClientSide() && owner instanceof ServerPlayer serverOwner
				&& !PowerManager.get(serverOwner).heldIds.contains(getId())) {
			cancel();
			return;
		}
		Vec3 target = holdCenter(owner, getSlot(), Math.max(halfHeight() * 2, bodyWidth()) - 1.0, 1f);
		Vec3 current = center();
		// Ease toward the hold point; fast enough to feel attached, soft enough to show weight.
		Vec3 next = current.add(target.subtract(current).scale(heldTicks < 6 ? 0.35 : 0.6));
		setDeltaMovement(next.subtract(current));
		setPos(next.x, next.y - halfHeight(), next.z);

		if (level.isClientSide() && isTnt() && random.nextInt(4) == 0) {
			level.addParticle(ParticleTypes.SMOKE, next.x, next.y + 0.6, next.z, 0, 0.02, 0);
		}
		if (level.isClientSide() && random.nextInt(3) == 0) {
			double r = Math.max(0.3, bodyWidth() * 0.4);
			level.addParticle(ParticleTypes.REVERSE_PORTAL,
					getX() + random.nextGaussian() * r, next.y + random.nextGaussian() * r, getZ() + random.nextGaussian() * r,
					0, 0.02, 0);
		}
	}

	private void tickReturning(Level level, Player owner) {
		flightTicks++;
		if (isFromInventory()) {
			tickReturningToOwner(level, owner);
			return;
		}
		Vec3 home = Vec3.atBottomCenterOf(getOrigin());
		Vec3 toHome = home.subtract(position());
		double dist = toHome.length();
		Vec3 step = dist > 0 ? toHome.scale(RETURN_SPEED / dist) : Vec3.ZERO;
		if (level instanceof ServerLevel serverLevel && dist > RETURN_SPEED && flightTicks <= MAX_RETURN_TICKS
				&& !serverLevel.isPositionEntityTicking(BlockPos.containing(center().add(step)))) {
			// The way home leaves the entity-ticking range (the owner carried it far off): settle it now.
			placeBack(serverLevel);
			return;
		}
		if (dist <= RETURN_SPEED || flightTicks > MAX_RETURN_TICKS) {
			if (level instanceof ServerLevel serverLevel) {
				// Only jump home if it's loaded; otherwise placeBack settles it where it is.
				if (serverLevel.isLoaded(getOrigin())) setPos(home);
				placeBack(serverLevel);
			} else {
				setPos(home);
			}
			return;
		}
		setDeltaMovement(step);
		setPos(position().add(step));
	}

	/** An inventory block flies back to its owner and goes back into their inventory. */
	private void tickReturningToOwner(Level level, Player owner) {
		if (owner == null || !owner.isAlive()) {
			// Nobody to return to: leave the item where the block is.
			if (level instanceof ServerLevel serverLevel) {
				dropReturnStack(serverLevel, center());
				discard();
			}
			return;
		}
		Vec3 home = owner.position().add(0, owner.getBbHeight() * 0.5 - halfHeight(), 0);
		Vec3 toHome = home.subtract(position());
		double dist = toHome.length();
		if (dist <= RETURN_SPEED + 0.5 || flightTicks > MAX_RETURN_TICKS) {
			if (level instanceof ServerLevel serverLevel) {
				if (!returnStack.isEmpty() && !owner.getInventory().add(returnStack)) {
					owner.drop(returnStack, false);
				}
				returnStack = ItemStack.EMPTY;
				serverLevel.playSound(null, owner.getX(), owner.getY(), owner.getZ(), SoundEvents.ITEM_PICKUP,
						SoundSource.PLAYERS, 0.4f, 1.2f);
				discard();
			}
			return;
		}
		Vec3 step = toHome.scale(RETURN_SPEED / dist);
		setDeltaMovement(step);
		setPos(position().add(step));
	}

	private void dropReturnStack(ServerLevel level, Vec3 at) {
		if (!returnStack.isEmpty()) {
			ItemEntity item = new ItemEntity(level, at.x, at.y, at.z, returnStack);
			item.setDefaultPickUpDelay();
			level.addFreshEntity(item);
			returnStack = ItemStack.EMPTY;
		}
	}

	/**
	 * The owner is leaving (logout, server stop, level change) and this entity is never saved,
	 * so it can't wait to tick: settle it now. Inventory blocks go straight back into the
	 * inventory (before the player is saved), world blocks and lit TNT (unlit now) are re-placed,
	 * projectiles drop, bodies dissolve. A trident (held or still in flight) goes into the owner's
	 * inventory: dropped where nobody is, it could despawn.
	 */
	public void settleNow(ServerPlayer owner) {
		if (!(level() instanceof ServerLevel serverLevel) || isRemoved()) return;
		if (isLaunched() && explodesOnImpact()) {
			// Thrown TNT is a blast either way; it never lands back as a block. (settleAll leaves thrown
			// objects to finish their flight, so this is only a guard.)
			explode(serverLevel, owner);
			return;
		}
		switch (getKind()) {
			case KIND_BODY -> dissolve();
			case KIND_PROJECTILE -> {
				if (isTrident()) {
					giveBack(owner);
				} else {
					dropProjectile();
				}
			}
			case KIND_INVENTORY_BLOCK -> giveBack(owner);
			default -> placeBack(serverLevel);
		}
	}

	/** {@link #returnStack} straight into the owner's inventory (dropped at their feet if full); then gone. */
	private void giveBack(ServerPlayer owner) {
		if (!returnStack.isEmpty() && !owner.getInventory().add(returnStack)) {
			owner.drop(returnStack, false);
		}
		returnStack = ItemStack.EMPTY;
		discard();
	}

	/** A cancelled arrow or trident falls out of the air as an item (if it could be picked up at all); other projectiles fizzle. Server only. */
	private void dropProjectile() {
		if (!(level() instanceof ServerLevel serverLevel) || isRemoved()) return;
		Vec3 c = center();
		dropReturnStack(serverLevel, c);
		serverLevel.sendParticles(ParticleTypes.POOF, c.x, c.y, c.z, 6, 0.15, 0.15, 0.15, 0.01);
		discard();
	}

	/**
	 * Re-place the block at its origin (or just above it if something now occupies that spot).
	 * TNT (lit TNT caught, or an unlit TNT block) skips spots next to redstone power, which would
	 * light it; if there's nowhere to put it, TNT drops as an item instead of shattering.
	 */
	private void placeBack(ServerLevel level) {
		BlockState state = getBlockState();
		for (int up = 0; up <= 3; up++) {
			BlockPos pos = getOrigin().above(up);
			if (isTntBlock() && level.hasNeighborSignal(pos)) continue;
			if (level.getBlockState(pos).canBeReplaced() && level.isUnobstructed(state, pos, CollisionContext.empty())) {
				level.setBlockAndUpdate(pos, state);
				level.playSound(null, pos, state.getSoundType().getPlaceSound(), SoundSource.BLOCKS, 1.0f, 0.9f);
				level.sendParticles(ParticleTypes.REVERSE_PORTAL, pos.getX() + 0.5, pos.getY() + 0.5, pos.getZ() + 0.5,
						12, 0.3, 0.3, 0.3, 0.02);
				discard();
				return;
			}
		}
		if (isTntBlock()) {
			returnStack = new ItemStack(Items.TNT);
			dropProjectile();
			return;
		}
		shatter(); // nowhere to put it
	}

	private void tickLaunched(Level level, Player owner) {
		flightTicks++;
		Vec3 vel = getDeltaMovement();

		Entity target = level.getEntity(entityData.get(DATA_TARGET));
		if (target != null && target.isAlive()) {
			Vec3 desired = target.getBoundingBox().getCenter().subtract(center()).normalize().scale(PowerConfig.LAUNCH_SPEED);
			vel = vel.add(desired.subtract(vel).scale(HOMING));
		}

		Vec3 start = center();
		Vec3 end = start.add(vel);

		if (level instanceof ServerLevel serverLevel) {
			BlockHitResult blockHit = level.clip(new ClipContext(start, end, ClipContext.Block.COLLIDER, ClipContext.Fluid.NONE, this));
			Vec3 hitEnd = blockHit.getType() == HitResult.Type.MISS ? end : blockHit.getLocation();
			EntityHitResult entityHit = ProjectileUtil.getEntityHitResult(this, start, hitEnd,
					getBoundingBox().expandTowards(vel).inflate(1.0),
					e -> owner != null && Hitscan.canHit(owner, e), start.distanceToSqr(hitEnd) + 1.0);
			if (entityHit != null) {
				hitEntity(serverLevel, entityHit.getEntity(), owner, vel);
				return;
			}
			if (blockHit.getType() != HitResult.Type.MISS) {
				// TNT goes off just in front of the face it hit, not inside the block.
				Vec3 at = explodesOnImpact() ? hitEnd.subtract(vel.normalize().scale(0.5)) : hitEnd;
				setPos(at.x, at.y - halfHeight(), at.z);
				impact(serverLevel, owner);
				return;
			}
			// Past the entity-ticking range this (noSave) entity would freeze and later vanish with
			// whatever it carries (a trident's item): end the flight here instead, where it's still ticking.
			if (flightTicks > PowerConfig.LAUNCH_MAX_FLIGHT_TICKS || !serverLevel.isPositionEntityTicking(BlockPos.containing(end))) {
				impact(serverLevel, owner);
				return;
			}
		} else if (isTnt()) {
			level.addParticle(ParticleTypes.SMOKE, start.x, start.y + 0.5, start.z, 0, 0, 0);
		} else if (isProjectile()) {
			level.addParticle(ParticleTypes.CRIT, start.x, start.y, start.z, 0, 0, 0);
		} else if (isBody()) {
			level.addParticle(ParticleTypes.POOF, start.x, start.y, start.z, 0, 0, 0);
		} else {
			level.addParticle(new BlockParticleOption(ParticleTypes.BLOCK, getBlockState()), start.x, start.y, start.z, 0, 0, 0);
		}

		setDeltaMovement(vel);
		setPos(end.x, end.y - halfHeight(), end.z);
	}

	/**
	 * Base impact damage for whatever this is: dense things hit hardest, then projectiles. Thrown TNT
	 * ({@link #explodesOnImpact}) never deals it: its blast replaces the hit.
	 */
	public float impactDamage() {
		return switch (getKind()) {
			case KIND_PROJECTILE -> PowerConfig.LAUNCH_ARROW_DAMAGE;
			case KIND_BODY -> LaunchDamage.forMob(getBodyType());
			default -> LaunchDamage.forBlock(level(), getOrigin(), getBlockState());
		};
	}

	/** Impact damage with the owner's Launch skill bonuses. */
	public float impactDamage(Player owner) {
		float damage = impactDamage();
		return owner != null ? damage * SkillTree.launchDamageMultiplier(owner, isProjectile()) : damage;
	}

	public boolean isDense() {
		return switch (getKind()) {
			case KIND_PROJECTILE -> false;
			case KIND_BODY -> LaunchDamage.isDense(getBodyType());
			default -> LaunchDamage.isDense(getBlockState());
		};
	}

	private void hitEntity(ServerLevel level, Entity victim, Player owner, Vec3 vel) {
		if (explodesOnImpact()) {
			// No impact damage (and no collateral): the blast does the work.
			setPos(victim.getX(), victim.getY() + victim.getBbHeight() * 0.5 - halfHeight(), victim.getZ());
			// Keep the direct hit's cooldown handling for ordinary blasts. A double-hit blast does
			// this for every blast victim so both hits register, including on secondary targets.
			if (!doubleHit && owner != null && Hitscan.canHit(owner, victim)) victim.invulnerableTime = 0;
			explode(level, owner);
			return;
		}
		DamageSource source = ModDamageTypes.launch(level, this, owner != null ? owner : this);
		damage(level, victim, source, impactDamage(owner), vel, 1.0);
		if (piercesTarget() && owner != null) {
			hitCollateral(level, victim, owner, source, vel);
		}
		setPos(victim.getX(), victim.getY() + victim.getBbHeight() * 0.5 - halfHeight(), victim.getZ());
		shatter();
	}

	private void damage(ServerLevel level, Entity victim, DamageSource source, float amount, Vec3 vel, double knockScale) {
		boolean hurt = LaunchDamage.hitIgnoringCooldown(level, victim, source, amount);
		if (doubleHit && amount > 0f && victim.isAlive()) {
			hurt |= LaunchDamage.hitIgnoringCooldown(level, victim, source, amount);
		}
		if (hurt) {
			Vec3 push = vel.normalize().scale((isDense() ? 1.6 : 0.9) * knockScale);
			victim.push(push.x, (isDense() ? 0.5 : 0.35) * knockScale, push.z);
			victim.hurtMarked = true;
		}
	}

	/**
	 * Collateral: the object carries on through {@code victim} for a few blocks along its flight
	 * line (stopped by walls) and hits every other targetable mob there for a share of the damage.
	 * Only mobs: item frames, paintings, end crystals and vehicles behind the target are left alone.
	 */
	private void hitCollateral(ServerLevel level, Entity victim, Player owner, DamageSource source, Vec3 vel) {
		Vec3 dir = vel.normalize();
		Vec3 start = victim.getBoundingBox().getCenter();
		Vec3 end = start.add(dir.scale(PowerConfig.LAUNCH_COLLATERAL_RANGE));
		BlockHitResult wall = level.clip(new ClipContext(start, end, ClipContext.Block.COLLIDER, ClipContext.Fluid.NONE, this));
		if (wall.getType() != HitResult.Type.MISS) end = wall.getLocation();
		final Vec3 lineEnd = end;
		AABB area = new AABB(start, lineEnd).inflate(1.0);
		float amount = impactDamage(owner) * PowerConfig.LAUNCH_COLLATERAL_FRACTION;
		for (Entity other : level.getEntities(this, area, e -> e != victim && Hitscan.isTargetable(owner, e))) {
			AABB box = other.getBoundingBox().inflate(0.4);
			if (box.contains(start) || box.clip(start, lineEnd).isPresent()) {
				damage(level, other, source, amount, vel, 0.7);
			}
		}
		double length = lineEnd.distanceTo(start);
		for (double d = 0.5; d < length; d += 0.5) {
			Vec3 p = start.add(dir.scale(d));
			level.sendParticles(ParticleTypes.CRIT, p.x, p.y, p.z, 1, 0.05, 0.05, 0.05, 0.0);
		}
	}

	/** A thrown object ends its flight: TNT explodes, anything else shatters. Server only. */
	private void impact(ServerLevel level, Player owner) {
		if (explodesOnImpact()) {
			explode(level, owner);
		} else {
			shatter();
		}
	}

	/**
	 * Thrown TNT goes off with one Charge round's blast (the owner's one-round Charge radius, the
	 * Charge ultimate's 2x included, and centre damage with their Charge damage bonuses), credited to
	 * the owner and sparing them and their seized mobs. It never breaks blocks or lights fires,
	 * whatever the {@code tntExplodes} / {@code mobGriefing} gamerules say. TNT's big puff and boom.
	 * An owner who is gone (logged out) gets the base numbers.
	 */
	private void explode(ServerLevel level, Player owner) {
		if (isRemoved()) return;
		Vec3 c = center();
		ChargeRoundEntity.blast(level, this, owner, c, ChargeRoundEntity.blastCenterDamage(owner),
				ChargeRoundEntity.singleRoundBlastRadius(owner), doubleHit);
		// The blast's own puff is the small one; TNT should look like TNT.
		level.sendParticles(ParticleTypes.EXPLOSION_EMITTER, c.x, c.y, c.z, 1, 0, 0, 0, 0);
		returnStack = ItemStack.EMPTY; // an inventory TNT was used up
		discard();
	}

	/**
	 * Break apart on impact (blocks: block particles and break sound; bodies: a burst). A trident
	 * drops as its item (a Loyalty one flies back to the thrower). Server only. TNT doesn't come here: thrown, it explodes
	 * in {@link #impact}; it drops as an item when {@link #placeBack} finds no room.
	 */
	public void shatter() {
		if (!(level() instanceof ServerLevel serverLevel) || isRemoved()) return;
		Vec3 c = center();
		if (isTrident()) {
			// The real item, where it hit (backed off the surface a little): pick it up again like a thrown one.
			Vec3 vel = getDeltaMovement();
			Vec3 at = vel.lengthSqr() > 1.0E-6 ? c.subtract(vel.normalize().scale(0.4)) : c;
			if (!returnLoyalTrident(serverLevel, at)) dropReturnStack(serverLevel, at);
			serverLevel.playSound(null, c.x, c.y, c.z, SoundEvents.TRIDENT_HIT, SoundSource.PLAYERS, 1.0f, 1.0f);
		} else if (isProjectile()) {
			serverLevel.sendParticles(ParticleTypes.CRIT, c.x, c.y, c.z, 10, 0.2, 0.2, 0.2, 0.2);
			serverLevel.playSound(null, c.x, c.y, c.z, SoundEvents.ARROW_HIT, SoundSource.PLAYERS, 1.0f, 0.8f);
		} else if (isBody()) {
			serverLevel.sendParticles(ParticleTypes.POOF, c.x, c.y, c.z, 20, 0.4, 0.4, 0.4, 0.05);
			serverLevel.sendParticles(ParticleTypes.DAMAGE_INDICATOR, c.x, c.y, c.z, 8, 0.3, 0.3, 0.3, 0.1);
			serverLevel.playSound(null, c.x, c.y, c.z, SoundEvents.GENERIC_BIG_FALL, SoundSource.PLAYERS, 1.2f, 0.7f);
		} else {
			BlockState state = getBlockState();
			serverLevel.sendParticles(new BlockParticleOption(ParticleTypes.BLOCK, state), c.x, c.y, c.z, 40, 0.35, 0.35, 0.35, 0.15);
			serverLevel.sendParticles(ParticleTypes.POOF, c.x, c.y, c.z, 6, 0.3, 0.3, 0.3, 0.02);
			serverLevel.playSound(null, c.x, c.y, c.z, state.getSoundType().getBreakSound(), SoundSource.PLAYERS, 1.2f, 0.8f);
		}
		if (isDense()) {
			serverLevel.playSound(null, c.x, c.y, c.z, SoundEvents.ANVIL_LAND, SoundSource.PLAYERS, 0.6f, 0.6f);
		}
		discard();
	}

	/**
	 * A thrown-back Loyalty trident comes home like a vanilla one: a real {@link ThrownTrident}
	 * carrying {@link #returnStack}, owned by the thrower and already returning (no physics, as after
	 * a vanilla hit), so it flies back and is picked up by them. False (nothing spawned) if the stack
	 * has no Loyalty or the thrower isn't around to return to; the caller drops the item instead.
	 */
	private boolean returnLoyalTrident(ServerLevel level, Vec3 at) {
		if (returnStack.isEmpty()) return false;
		if (!(level.getEntity(getOwnerId()) instanceof ServerPlayer owner) || !owner.isAlive() || owner.isSpectator()) return false;
		if (EnchantmentHelper.getTridentReturnToOwnerAcceleration(level, returnStack, owner) <= 0) return false;
		ThrownTrident trident = new ThrownTrident(level, owner, returnStack);
		trident.pickup = AbstractArrow.Pickup.ALLOWED;
		trident.setNoPhysics(true);
		trident.setPos(at.x, at.y - trident.getBbHeight() * 0.5, at.z);
		trident.setDeltaMovement(Vec3.ZERO);
		if (!level.addFreshEntity(trident)) return false;
		returnStack = ItemStack.EMPTY;
		return true;
	}

	/** A cancelled body fades away: it was already dead. Server only. */
	private void dissolve() {
		if (!(level() instanceof ServerLevel serverLevel) || isRemoved()) return;
		Vec3 c = center();
		serverLevel.sendParticles(ParticleTypes.POOF, c.x, c.y, c.z, 16, 0.3, 0.4, 0.3, 0.02);
		serverLevel.sendParticles(ParticleTypes.SOUL, c.x, c.y, c.z, 6, 0.3, 0.4, 0.3, 0.02);
		serverLevel.playSound(null, c.x, c.y, c.z, SoundEvents.SOUL_ESCAPE.value(), SoundSource.PLAYERS, 1.0f, 1.0f);
		discard();
	}

	@Override
	public boolean hurtServer(ServerLevel level, DamageSource source, float amount) {
		return false;
	}

	/**
	 * Blasts (a sibling TNT's, a Charge round's) don't push Launch objects: a thrown one would be
	 * knocked off its line, as Charge rounds were.
	 */
	@Override
	public boolean ignoreExplosion(net.minecraft.world.level.Explosion explosion) {
		return true;
	}

	@Override
	public boolean isPickable() {
		return false;
	}

	@Override
	public boolean canBeHitByProjectile() {
		return false;
	}

	@Override
	protected void readAdditionalSaveData(ValueInput input) {
		// Never saved (noSave on the entity type).
	}

	@Override
	protected void addAdditionalSaveData(ValueOutput output) {
	}
}
