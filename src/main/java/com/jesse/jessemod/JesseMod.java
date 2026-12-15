package com.jesse.jessemod;

import com.jesse.jessemod.ability.EvadeAbility;
import com.jesse.jessemod.ability.LaunchAbility;
import com.jesse.jessemod.ability.LevitateAbility;
import com.jesse.jessemod.ability.SeizeAbility;
import com.jesse.jessemod.ability.ShieldAbility;
import com.jesse.jessemod.command.SkillsCommand;
import com.jesse.jessemod.config.JesseModConfig;
import net.fabricmc.fabric.api.command.v2.CommandRegistrationCallback;
import com.jesse.jessemod.network.ModNetworking;
import com.jesse.jessemod.power.PowerManager;
import com.jesse.jessemod.registry.ModAttachments;
import com.jesse.jessemod.registry.ModComponents;
import com.jesse.jessemod.registry.ModEntities;
import com.jesse.jessemod.registry.ModItems;
import com.jesse.jessemod.skill.SkillManager;
import com.jesse.jessemod.soulbound.Soulbound;
import net.fabricmc.fabric.api.entity.event.v1.ServerEntityLevelChangeEvents;
import net.fabricmc.fabric.api.entity.event.v1.ServerPlayerEvents;
import net.fabricmc.fabric.api.entity.event.v1.ServerLivingEntityEvents;
import net.fabricmc.fabric.api.event.player.AttackEntityCallback;
import net.fabricmc.fabric.api.event.lifecycle.v1.ServerLifecycleEvents;
import net.fabricmc.api.ModInitializer;
import net.fabricmc.fabric.api.event.lifecycle.v1.ServerEntityEvents;
import net.fabricmc.fabric.api.event.lifecycle.v1.ServerTickEvents;
import net.minecraft.resources.Identifier;
import net.minecraft.world.InteractionResult;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;

/**
 * Paranatural powers for Minecraft: a shape-shifting sidearm with regenerating
 * ammo, plus Launch, Seize, Levitate, Evade and Shield powered by regenerating energy.
 */
public class JesseMod implements ModInitializer {
	public static final String MOD_ID = "jessemod";
	public static final Logger LOGGER = LoggerFactory.getLogger(MOD_ID);

	@Override
	public void onInitialize() {
		// Tunable values first (config/jessemod.json), so everything below sees them.
		JesseModConfig.loadAndApply();
		// Order matters: the item references the component, which must be registered first.
		ModComponents.init();
		ModAttachments.init();
		ModEntities.init();
		ModItems.init();
		ModNetworking.init();
		CommandRegistrationCallback.EVENT.register((dispatcher, registryAccess, environment) -> SkillsCommand.register(dispatcher));

		ServerTickEvents.END_SERVER_TICK.register(PowerManager::tickServer);
		// Soulbound weapon: kept through death (PlayerDropEquipmentMixin) and given back, dropped copies (void, stale).
		ServerTickEvents.END_SERVER_TICK.register(Soulbound::tick);
		ServerEntityEvents.ENTITY_LOAD.register((entity, level) -> Soulbound.onEntityLoad(entity));
		ServerTickEvents.END_LEVEL_TICK.register(SeizeAbility::tickVisuals);
		ServerEntityEvents.ENTITY_LOAD.register((entity, level) -> SeizeAbility.onEntityLoad(entity));
		ServerEntityEvents.ENTITY_UNLOAD.register((entity, level) -> SeizeAbility.onEntityUnload(entity));
		// Order matters (the first to cancel wins): Levitate's fall-damage cancel and Ground Slam's
		// immunity come first, so neither a parry nor a shield pays for a hit that does nothing;
		// then a parry blocks a hit before the shield, so it costs the shield nothing.
		ServerLivingEntityEvents.ALLOW_DAMAGE.register(LevitateAbility::allowDamage);
		ServerLivingEntityEvents.ALLOW_DAMAGE.register(EvadeAbility::allowDamage);
		ServerLivingEntityEvents.ALLOW_DAMAGE.register(ShieldAbility::allowDamage);
		ServerLivingEntityEvents.AFTER_DEATH.register((entity, source) -> ShieldAbility.onDeath(entity));
		// Skill tree effects outside the power code: food on hostile kills, attribute bonuses after respawn.
		ServerLivingEntityEvents.AFTER_DEATH.register(SkillManager::onDeath);
		ServerPlayerEvents.AFTER_RESPAWN.register((oldPlayer, newPlayer, alive) -> {
			SkillManager.onRespawn(newPlayer, alive);
			// Cross-level respawns (End exit) also fire AFTER_PLAYER_CHANGE_LEVEL below.
			if (alive && oldPlayer.level() == newPlayer.level()) EvadeAbility.resyncActiveParry(newPlayer);
		});
		// No melee under the shield (mining still works).
		AttackEntityCallback.EVENT.register((player, level, hand, entity, hit) ->
				ShieldAbility.refuseIfShielded(player) ? InteractionResult.FAIL : InteractionResult.PASS);
		// Launch objects are never saved: settle them before players are saved on shutdown,
		// and when a player leaves the level they are in (logout is PlayerListMixin).
		ServerLifecycleEvents.SERVER_STOPPING.register(server ->
				server.getPlayerList().getPlayers().forEach(p -> LaunchAbility.settleAll(p, p.level())));
		ServerEntityLevelChangeEvents.AFTER_PLAYER_CHANGE_LEVEL.register((player, origin, destination) -> {
			LaunchAbility.settleAll(player, origin);
			EvadeAbility.resyncActiveParry(player);
		});

		LOGGER.info("Take Control loaded: weapon forms, Launch, Seize, Levitate, Evade, Shield");
	}

	public static Identifier id(String path) {
		return Identifier.fromNamespaceAndPath(MOD_ID, path);
	}
}
