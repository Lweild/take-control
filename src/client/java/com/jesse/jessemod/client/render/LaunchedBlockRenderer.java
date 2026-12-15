package com.jesse.jessemod.client.render;

import com.jesse.jessemod.entity.LaunchedBlockEntity;
import com.mojang.blaze3d.vertex.PoseStack;
import com.mojang.math.Axis;
import net.minecraft.client.multiplayer.ClientLevel;
import net.minecraft.client.renderer.SubmitNodeCollector;
import net.minecraft.client.renderer.entity.EntityRenderDispatcher;
import net.minecraft.client.renderer.entity.EntityRenderer;
import net.minecraft.client.renderer.entity.EntityRendererProvider;
import net.minecraft.client.renderer.entity.FallingBlockRenderer;
import net.minecraft.client.renderer.entity.state.EntityRenderState;
import net.minecraft.client.renderer.entity.state.FallingBlockRenderState;
import net.minecraft.client.renderer.state.level.CameraRenderState;
import net.minecraft.core.BlockPos;
import net.minecraft.util.Mth;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.EntitySpawnReason;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.entity.EntityTypes;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.item.PrimedTnt;
import net.minecraft.world.entity.projectile.arrow.ThrownTrident;
import net.minecraft.core.component.DataComponents;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.phys.Vec3;

import java.util.Map;
import java.util.WeakHashMap;

/**
 * Draws a Launch object.
 * <ul>
 *   <li>Block: exactly like a vanilla falling block (delegated to {@link FallingBlockRenderer}).</li>
 *   <li>Body: a client-only "dummy" of the dead mob's type, drawn by that mob's own
 *       vanilla renderer and laid flat, so any mob (even modded ones) looks right.</li>
 *   <li>Caught projectile (arrow, fireball...): the same dummy trick with the projectile's own
 *       renderer, pointed along its heading (an enchanted trident keeps its glint).</li>
 *   <li>Caught lit TNT: a dummy primed TNT drawn by vanilla's TNT renderer, blinking slowly while
 *       held and fast once thrown (never swelling: the fuse is stopped).</li>
 * </ul>
 * Held objects are drawn smaller ({@link LaunchedBlockEntity#HELD_RENDER_SCALE}) and wobble gently;
 * thrown ones grow back to full size and tumble. Caught projectiles are small already and keep their size.
 */
public class LaunchedBlockRenderer extends EntityRenderer<LaunchedBlockEntity, LaunchedBlockRenderer.State> {
	private final FallingBlockRenderer blockRenderer;
	private final EntityRenderDispatcher dispatcher;
	/** One dummy body per launched entity, dropped automatically when the entity is gone. */
	private final Map<LaunchedBlockEntity, Entity> dummies = new WeakHashMap<>();

	public LaunchedBlockRenderer(EntityRendererProvider.Context context) {
		super(context);
		this.blockRenderer = new FallingBlockRenderer(context);
		this.dispatcher = context.getEntityRenderDispatcher();
		this.shadowRadius = 0.4f;
	}

	public static class State extends FallingBlockRenderState {
		public boolean launched;
		/** Set for bodies: the dead mob's own render state + renderer. */
		public EntityRenderState bodyState;
		public EntityRenderer<?, ?> bodyRenderer;
		public float bodyHeight;
		/** A caught projectile: drawn pointing along its heading, without tumbling. */
		public boolean projectile;
		/** Caught lit TNT: a block-like body (tumbles, not laid on its side). */
		public boolean tnt;
		/** Shrunk while held so held objects don't fill the owner's view. */
		public float drawScale = 1f;
	}

	@Override
	public State createRenderState() {
		return new State();
	}

	@Override
	public void extractRenderState(LaunchedBlockEntity entity, State state, float partialTick) {
		super.extractRenderState(entity, state, partialTick);
		state.launched = entity.isLaunched();
		state.bodyState = null;
		state.bodyRenderer = null;
		state.projectile = entity.isProjectile();
		state.tnt = entity.isTnt();
		state.drawScale = entity.getRenderScale(partialTick);

		EntityType<?> bodyType = entity.getBodyType();
		if (bodyType != null) {
			Entity dummy = dummies.computeIfAbsent(entity, e -> {
				Entity created = bodyType == EntityTypes.TRIDENT && e.isFoil()
						? new ThrownTrident(e.level(), 0, 0, 0, glintTrident())
						: bodyType.create(e.level(), EntitySpawnReason.LOAD);
				// Never added to the world, so it has no id; renderers read it (e.g. as a random seed).
				// Negative ids can't collide with real entities.
				if (created != null) created.setId(-1000 - e.getId());
				return created;
			});
			if (dummy != null) {
				extractBody(entity, dummy, state, partialTick);
				return;
			}
		}

		BlockPos pos = BlockPos.containing(entity.getX(), entity.getBoundingBox().maxY, entity.getZ());
		state.movingBlockRenderState.randomSeedPos = entity.getOrigin();
		state.movingBlockRenderState.blockPos = pos;
		state.movingBlockRenderState.blockState = entity.getBlockState();
		if (entity.level() instanceof ClientLevel level) {
			state.movingBlockRenderState.biome = level.getBiome(pos);
			state.movingBlockRenderState.cardinalLighting = level.cardinalLighting();
			state.movingBlockRenderState.lightEngine = level.getLightEngine();
		}
	}

	private void extractBody(LaunchedBlockEntity entity, Entity dummy, State state, float partialTick) {
		// Put the dummy exactly where our entity is this frame, facing a fixed way
		// (projectiles: along their flight once thrown, where the owner looks while held).
		Vec3 pos = entity.getPosition(partialTick);
		float yaw = entity.getYRot();
		float pitch = 0f;
		if (entity.isProjectile()) {
			Entity owner = entity.level().getEntity(entity.getOwnerId());
			Vec3 dir = entity.isHeld() && owner != null ? owner.getViewVector(partialTick) : entity.getDeltaMovement();
			if (dir.lengthSqr() > 1.0E-6) {
				yaw = (float) (Mth.atan2(dir.x, dir.z) * Mth.RAD_TO_DEG);
				pitch = (float) (Mth.atan2(dir.y, dir.horizontalDistance()) * Mth.RAD_TO_DEG);
			}
		}
		dummy.setPos(pos);
		dummy.setOldPosAndRot(pos, yaw, pitch);
		dummy.setYRot(yaw);
		dummy.setXRot(pitch);
		dummy.tickCount = entity.tickCount;
		if (dummy instanceof PrimedTnt tnt) {
			// A fuse that never runs out: kept at 20..29 so it blinks (lit every other 5) but never swells.
			// Slow while held, vanilla speed once thrown.
			int phase = entity.isLaunched() ? entity.tickCount : entity.tickCount / 3;
			tnt.setFuse(20 + phase % 10);
		}
		if (dummy instanceof LivingEntity living) {
			living.yBodyRot = living.yBodyRotO = yaw;
			living.yHeadRot = living.yHeadRotO = yaw;
		}
		EntityRenderer<? super Entity, ?> renderer = dispatcher.getRenderer(dummy);
		state.bodyRenderer = renderer;
		state.bodyState = renderer.createRenderState(dummy, partialTick);
		state.bodyHeight = dummy.getBbHeight();
	}

	/** Any trident item with the glint, for drawing an enchanted caught trident (only its glint is read). */
	private static ItemStack glintTrident() {
		ItemStack stack = new ItemStack(Items.TRIDENT);
		stack.set(DataComponents.ENCHANTMENT_GLINT_OVERRIDE, true);
		return stack;
	}

	@Override
	@SuppressWarnings({"unchecked", "rawtypes"})
	public void submit(State state, PoseStack poseStack, SubmitNodeCollector collector, CameraRenderState camera) {
		float t = state.ageInTicks;
		boolean body = state.bodyState != null;
		float pivot = body ? state.bodyHeight * 0.5f : 0.5f;

		poseStack.pushPose();
		if (state.projectile) {
			// Vanilla draws a projectile centred on its position; ours sits at the object's base.
			poseStack.translate(0, pivot, 0);
			((EntityRenderer) state.bodyRenderer).submit(state.bodyState, poseStack, collector, camera);
			poseStack.popPose();
			return;
		}
		// Rotate and scale around the object's centre, not its base.
		poseStack.translate(0, pivot, 0);
		poseStack.scale(state.drawScale, state.drawScale, state.drawScale);
		if (state.launched) {
			poseStack.mulPose(Axis.XP.rotationDegrees(t * 28f));
			poseStack.mulPose(Axis.ZP.rotationDegrees(t * 19f));
		} else {
			poseStack.mulPose(Axis.YP.rotationDegrees(t * 2.5f));
			poseStack.mulPose(Axis.XP.rotationDegrees(Mth.sin(t * 0.12f) * 8f));
		}
		if (body && !state.tnt) {
			poseStack.mulPose(Axis.ZP.rotationDegrees(90f)); // limp body, lying on its side
		}
		poseStack.translate(0, -pivot, 0);

		if (body) {
			((EntityRenderer) state.bodyRenderer).submit(state.bodyState, poseStack, collector, camera);
		} else {
			blockRenderer.submit(state, poseStack, collector, camera);
		}
		poseStack.popPose();
	}
}
