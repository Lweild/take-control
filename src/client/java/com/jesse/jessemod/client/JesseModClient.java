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
import net.fabricmc.fabric.api.client.event.lifecycle.v1.ClientEntityEvents;
import net.fabricmc.fabric.api.client.event.lifecycle.v1.ClientTickEvents;
import net.fabricmc.fabric.api.client.networking.v1.ClientPlayConnectionEvents;
import net.fabricmc.fabric.api.client.networking.v1.ClientPlayNetworking;
import net.minecraft.client.renderer.entity.EntityRenderers;
import net.fabricmc.fabric.api.client.rendering.v1.hud.HudElementRegistry;
import net.fabricmc.fabric.api.client.rendering.v1.hud.VanillaHudElements;
import net.minecraft.client.renderer.entity.NoopRenderer;
import net.minecraft.client.Minecraft;
import net.minecraft.client.player.LocalPlayer;
import net.minecraft.client.particle.Particle;

import java.util.Collections;
import java.util.Set;
import java.util.WeakHashMap;

public class JesseModClient implements ClientModInitializer {
	/** Charge rounds in the client level, so drawing their trails needn't scan every entity each tick. */
	private static final Set<ChargeRoundEntity> CHARGE_ROUNDS = Collections.newSetFromMap(new WeakHashMap<>());

	@Override
	public void onInitializeClient() {
		ModKeyMappings.init();
		HudLayout.load();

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
		ClientPlayNetworking.registerGlobalReceiver(ModPayloads.ParryWindow.TYPE,
				(payload, context) -> ClientPowerState.applyParry(payload));
		// Use the server's tunable values while connected; go back to our own file on disconnect.
		ClientPlayNetworking.registerGlobalReceiver(ModPayloads.ConfigSync.TYPE,
				(payload, context) -> JesseModConfig.applyFromServer(payload.json()));
		ClientPlayNetworking.registerGlobalReceiver(ModPayloads.Shot.TYPE,
				(payload, context) -> ShotEffects.draw(context.client().level, payload));
		ClientPlayConnectionEvents.DISCONNECT.register((handler, client) -> {
			JesseModConfig.local.apply();
			ClientPowerState.reset();
			ClientWeaponController.reset();
			ClientLevitation.reset();
			ClientFormWheel.reset();
			ShieldClient.reset();
			CHARGE_ROUNDS.clear();
		});

		ClientTickEvents.END_CLIENT_TICK.register(ClientAbilityController::onEndTick);
		ClientTickEvents.END_CLIENT_TICK.register(mc -> ClientPowerState.tickParry(mc.isPaused()));
		ClientTickEvents.END_CLIENT_TICK.register(ShieldClient::tick);
		// Charge-round trails, drawn here rather than in the entity's tick (see clientTrailTick).
		ClientEntityEvents.ENTITY_LOAD.register((entity, level) -> {
			if (entity instanceof ChargeRoundEntity round) CHARGE_ROUNDS.add(round);
		});
		ClientEntityEvents.ENTITY_UNLOAD.register((entity, level) -> {
			if (entity instanceof LocalPlayer) ClientPowerState.clearParry();
			if (entity instanceof ChargeRoundEntity round) CHARGE_ROUNDS.remove(round);
		});
		ClientTickEvents.END_CLIENT_TICK.register(mc -> {
			if (CHARGE_ROUNDS.isEmpty() || mc.level == null || mc.isPaused()) return;
			for (ChargeRoundEntity round : CHARGE_ROUNDS.toArray(new ChargeRoundEntity[0])) {
				if (round.isRemoved() || round.level() != mc.level) {
					CHARGE_ROUNDS.remove(round);
				} else {
					round.clientTrailTick();
				}
			}
		});
		HudElementRegistry.attachElementAfter(VanillaHudElements.HOTBAR, JesseMod.id("powers"), PowerHud::render);
		// Suppress only the vanilla slots still occupied by the shield HUD.
		HudElementRegistry.replaceElement(VanillaHudElements.INFO_BAR, ShieldClient::wrapInfoBar);
		HudElementRegistry.replaceElement(VanillaHudElements.EXPERIENCE_LEVEL, ShieldClient::wrapExperienceLevel);
		HudElementRegistry.attachElementAfter(VanillaHudElements.MISC_OVERLAYS, JesseMod.id("shield_edge"), ShieldClient::renderEdgeGlow);
		ShieldBubbleRenderer.init();
	}
}
