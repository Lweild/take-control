package com.jesse.jessemod.client;

import com.jesse.jessemod.JesseMod;
import com.jesse.jessemod.config.JesseModConfig;
import com.jesse.jessemod.client.render.LaunchedBlockRenderer;
import com.jesse.jessemod.client.render.ShieldBubbleRenderer;
import com.jesse.jessemod.entity.ChargeRoundEntity;
import com.jesse.jessemod.entity.TrailParticles;
import com.jesse.jessemod.network.ModPayloads;
import com.jesse.jessemod.registry.ModEntities;
import net.fabricmc.api.ClientModInitializer;
import net.fabricmc.fabric.api.client.event.lifecycle.v1.ClientTickEvents;
import net.fabricmc.fabric.api.client.networking.v1.ClientPlayConnectionEvents;
import net.fabricmc.fabric.api.client.networking.v1.ClientPlayNetworking;
import net.minecraft.client.renderer.entity.EntityRenderers;
import net.fabricmc.fabric.api.client.rendering.v1.hud.HudElementRegistry;
import net.fabricmc.fabric.api.client.rendering.v1.hud.VanillaHudElements;
import net.minecraft.client.renderer.entity.NoopRenderer;
import net.minecraft.client.Minecraft;
import net.minecraft.client.particle.Particle;

public class JesseModClient implements ClientModInitializer {
	@Override
	public void onInitializeClient() {
		ModKeyMappings.init();

		EntityRenderers.register(ModEntities.LAUNCHED_BLOCK, LaunchedBlockRenderer::new);
		// Charge rounds are drawn purely with particles (spawned in the entity's client tick).
		EntityRenderers.register(ModEntities.CHARGE_ROUND, NoopRenderer::new);
		TrailParticles.spawner = (particle, x, y, z, lifetime) -> {
			Particle p = Minecraft.getInstance().particleEngine.createParticle(particle, x, y, z, 0, 0, 0);
			if (p == null) return null;
			p.setLifetime(lifetime);
			return p::remove;
		};

		ClientPlayNetworking.registerGlobalReceiver(ModPayloads.PowerSync.TYPE, (payload, context) -> ClientPowerState.apply(payload));
		// Use the server's tunable values while connected; go back to our own file on disconnect.
		ClientPlayNetworking.registerGlobalReceiver(ModPayloads.ConfigSync.TYPE,
				(payload, context) -> JesseModConfig.applyFromServer(payload.json()));
		ClientPlayConnectionEvents.DISCONNECT.register((handler, client) -> {
			JesseModConfig.local.apply();
			ClientPowerState.reset();
			ClientWeaponController.reset();
			ClientLevitation.reset();
			ClientFormWheel.reset();
			ShieldClient.reset();
		});

		ClientTickEvents.END_CLIENT_TICK.register(ClientAbilityController::onEndTick);
		ClientTickEvents.END_CLIENT_TICK.register(ShieldClient::tick);
		// Charge-round trails, drawn here rather than in the entity's tick (see clientTrailTick).
		ClientTickEvents.END_CLIENT_TICK.register(mc -> {
			if (mc.level == null || mc.isPaused()) return;
			for (var entity : mc.level.entitiesForRendering()) {
				if (entity instanceof ChargeRoundEntity round) round.clientTrailTick();
			}
		});
		HudElementRegistry.attachElementAfter(VanillaHudElements.HOTBAR, JesseMod.id("powers"), PowerHud::render);
		// While the shield is up it takes over the XP bar (durability) and the level number.
		HudElementRegistry.replaceElement(VanillaHudElements.INFO_BAR, ShieldClient::wrapInfoBar);
		HudElementRegistry.replaceElement(VanillaHudElements.EXPERIENCE_LEVEL, ShieldClient::wrapExperienceLevel);
		HudElementRegistry.attachElementAfter(VanillaHudElements.MISC_OVERLAYS, JesseMod.id("shield_edge"), ShieldClient::renderEdgeGlow);
		ShieldBubbleRenderer.init();
	}
}
