package com.jesse.jessemod.client.render;

import com.jesse.jessemod.JesseMod;
import com.jesse.jessemod.ability.ShieldAbility;
import com.jesse.jessemod.client.ShieldClient;
import com.jesse.jessemod.power.PowerConfig;
import com.mojang.blaze3d.vertex.PoseStack;
import com.mojang.blaze3d.vertex.VertexConsumer;
import net.fabricmc.fabric.api.client.rendering.v1.level.LevelExtractionContext;
import net.fabricmc.fabric.api.client.rendering.v1.level.LevelRenderContext;
import net.fabricmc.fabric.api.client.rendering.v1.level.LevelRenderEvents;
import net.minecraft.client.Camera;
import net.minecraft.client.player.AbstractClientPlayer;
import net.minecraft.client.renderer.rendertype.RenderType;
import net.minecraft.client.renderer.rendertype.RenderTypes;
import net.minecraft.client.renderer.texture.OverlayTexture;
import net.minecraft.resources.Identifier;
import net.minecraft.util.LightCoordsUtil;
import net.minecraft.util.Mth;
import net.minecraft.world.phys.Vec3;

import java.util.ArrayList;
import java.util.List;

/**
 * Draws every shielded player's bubble: a hex-patterned sphere that is nearly clear where you
 * look straight through it and glows at the rim (a cheap Fresnel term, worked out per vertex).
 * <p>
 * It uses vanilla's {@code eyes} render type: full-bright, translucent and, importantly, it
 * doesn't write depth, so water, particles and other see-through things behind the bubble still
 * show. Only the half facing the camera is emitted, so no face is ever drawn twice and back-face
 * culling never hides the front. Your own bubble shows in third person only; in first person the
 * HUD ({@link ShieldClient}) shows the shield instead.
 * <p>
 * Positions are gathered at the end of extraction (from the live level) and drawn when the
 * level collects its submits, like vanilla's own extract-then-submit split.
 */
public final class ShieldBubbleRenderer {
	private ShieldBubbleRenderer() {}

	private static final Identifier TEXTURE = JesseMod.id("textures/entity/shield_bubble.png");
	/** Sphere resolution: rings from pole to pole, segments around. */
	private static final int RINGS = 18;
	private static final int SEGMENTS = 36;
	/** Texture repeats around the equator (a whole number, so the wrap is seamless) and pole to pole. */
	private static final float U_REPEAT = 3f;
	private static final float V_REPEAT = 1.75f;
	private static final float TWO_PI = Mth.PI * 2f;

	private record Bubble(double x, double y, double z, float radius, float strength, float flash) {}

	private static final List<Bubble> BUBBLES = new ArrayList<>();
	private static float scrollU;
	private static float scrollV;

	public static void init() {
		LevelRenderEvents.END_EXTRACTION.register(ShieldBubbleRenderer::extract);
		LevelRenderEvents.COLLECT_SUBMITS.register(ShieldBubbleRenderer::submit);
	}

	private static void extract(LevelExtractionContext ctx) {
		BUBBLES.clear();
		Camera camera = ctx.camera();
		float partial = ctx.deltaTracker().getGameTimeDeltaPartialTick(true);
		float time = (ctx.level().getGameTime() % 24000L) + partial;
		// The pattern drifts slowly so the field looks alive.
		scrollU = (time * 0.0015f) % 1f;
		scrollV = (time * 0.0009f) % 1f;
		for (AbstractClientPlayer player : ctx.level().players()) {
			float left = ShieldAbility.durability(player);
			if (left <= 0f || player.isSpectator() || !player.isAlive()) continue;
			if (player == camera.entity() && !camera.isDetached()) continue; // first person: the HUD shows it
			float frac = PowerConfig.SHIELD_DURABILITY > 0f ? Mth.clamp(left / PowerConfig.SHIELD_DURABILITY, 0f, 1f) : 0f;
			// A weaker shield looks thinner, and flickers once it's nearly gone.
			float strength = 0.55f + 0.45f * frac;
			if (frac < 0.25f) strength *= 0.75f + 0.25f * Mth.sin(time * 0.8f + player.getId());
			float grow = ShieldClient.grow(player, partial);
			float eased = 1f - (1f - grow) * (1f - grow);
			Vec3 pos = player.getPosition(partial);
			BUBBLES.add(new Bubble(pos.x, pos.y + player.getBbHeight() * 0.5, pos.z,
					(float) PowerConfig.SHIELD_RADIUS * (0.6f + 0.4f * eased), strength, ShieldClient.flash(player, partial)));
		}
	}

	private static void submit(LevelRenderContext ctx) {
		if (BUBBLES.isEmpty()) return;
		Vec3 cam = ctx.levelState().cameraRenderState.pos;
		PoseStack poseStack = ctx.poseStack();
		RenderType type = RenderTypes.eyes(TEXTURE);
		for (Bubble b : BUBBLES) {
			// The camera, relative to the bubble's centre.
			final float ex = (float) (cam.x - b.x());
			final float ey = (float) (cam.y - b.y());
			final float ez = (float) (cam.z - b.z());
			if (ex * ex + ey * ey + ez * ez <= b.radius() * b.radius()) continue; // inside it: nothing faces you
			poseStack.pushPose();
			poseStack.translate(b.x() - cam.x, b.y() - cam.y, b.z() - cam.z);
			ctx.submitNodeCollector().submitCustomGeometry(poseStack, type, (pose, vc) -> sphere(pose, vc, b, ex, ey, ez));
			poseStack.popPose();
		}
	}

	/** The camera-facing half of a UV sphere, each quad counter-clockwise as seen from outside. */
	private static void sphere(PoseStack.Pose pose, VertexConsumer vc, Bubble b, float ex, float ey, float ez) {
		float r = b.radius();
		for (int i = 0; i < RINGS; i++) {
			float t0 = Mth.PI * i / RINGS;
			float t1 = Mth.PI * (i + 1) / RINGS;
			for (int j = 0; j < SEGMENTS; j++) {
				float p0 = TWO_PI * j / SEGMENTS;
				float p1 = TWO_PI * (j + 1) / SEGMENTS;
				// Skip quads facing away from the camera (their centre's normal points away from it).
				float tm = (t0 + t1) * 0.5f;
				float pm = (p0 + p1) * 0.5f;
				float nx = Mth.sin(tm) * Mth.cos(pm);
				float ny = Mth.cos(tm);
				float nz = Mth.sin(tm) * Mth.sin(pm);
				if (nx * (ex - nx * r) + ny * (ey - ny * r) + nz * (ez - nz * r) <= 0f) continue;
				vertex(pose, vc, b, t0, p0, ex, ey, ez);
				vertex(pose, vc, b, t0, p1, ex, ey, ez);
				vertex(pose, vc, b, t1, p1, ex, ey, ez);
				vertex(pose, vc, b, t1, p0, ex, ey, ez);
			}
		}
	}

	private static void vertex(PoseStack.Pose pose, VertexConsumer vc, Bubble b, float theta, float phi,
							   float ex, float ey, float ez) {
		float s = Mth.sin(theta);
		float nx = s * Mth.cos(phi);
		float ny = Mth.cos(theta);
		float nz = s * Mth.sin(phi);
		float x = nx * b.radius();
		float y = ny * b.radius();
		float z = nz * b.radius();
		// Fresnel: how much this point faces the camera. Straight on = faint, grazing = bright rim.
		float vx = ex - x;
		float vy = ey - y;
		float vz = ez - z;
		float len = Mth.sqrt(vx * vx + vy * vy + vz * vz);
		float facing = len < 1.0E-4f ? 1f : Mth.clamp((nx * vx + ny * vy + nz * vz) / len, 0f, 1f);
		float rim = (1f - facing) * (1f - facing);
		float alpha = Mth.clamp(b.strength() * (0.14f + 0.8f * rim) + 0.45f * b.flash(), 0f, 1f);
		// A hit washes the bubble toward white for a moment.
		float white = 0.5f * b.flash();
		int red = Math.round(255 * Mth.lerp(white, 0.45f, 1f));
		int green = Math.round(255 * Mth.lerp(white, 0.80f, 1f));
		float u = phi / TWO_PI * U_REPEAT + scrollU;
		float v = theta / Mth.PI * V_REPEAT + scrollV;
		vc.addVertex(pose, x, y, z)
				.setColor(red, green, 255, Math.round(alpha * 255))
				.setUv(u, v)
				.setOverlay(OverlayTexture.NO_OVERLAY)
				.setLight(LightCoordsUtil.FULL_BRIGHT)
				.setNormal(pose, nx, ny, nz);
	}
}
