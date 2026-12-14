package com.jesse.jessemod.network;

import com.jesse.jessemod.ability.EvadeAbility;
import com.jesse.jessemod.ability.LaunchAbility;
import com.jesse.jessemod.ability.LevitateAbility;
import com.jesse.jessemod.ability.SeizeAbility;
import com.jesse.jessemod.ability.ShieldAbility;
import com.jesse.jessemod.item.ServiceWeaponItem;
import com.jesse.jessemod.item.WeaponFiring;
import com.jesse.jessemod.soulbound.Soulbound;
import com.jesse.jessemod.config.JesseModConfig;
import com.jesse.jessemod.skill.SkillManager;
import com.jesse.jessemod.skill.SkillNode;
import net.fabricmc.fabric.api.networking.v1.PayloadTypeRegistry;
import net.fabricmc.fabric.api.networking.v1.ServerPlayConnectionEvents;
import net.fabricmc.fabric.api.networking.v1.ServerPlayNetworking;

public final class ModNetworking {
	private ModNetworking() {}

	public static void init() {
		PayloadTypeRegistry.serverboundPlay().register(ModPayloads.SwitchForm.TYPE, ModPayloads.SwitchForm.CODEC);
		PayloadTypeRegistry.serverboundPlay().register(ModPayloads.SelectForm.TYPE, ModPayloads.SelectForm.CODEC);
		PayloadTypeRegistry.serverboundPlay().register(ModPayloads.LaunchGrab.TYPE, ModPayloads.LaunchGrab.CODEC);
		PayloadTypeRegistry.serverboundPlay().register(ModPayloads.LaunchThrow.TYPE, ModPayloads.LaunchThrow.CODEC);
		PayloadTypeRegistry.serverboundPlay().register(ModPayloads.CancelLaunch.TYPE, ModPayloads.CancelLaunch.CODEC);
		PayloadTypeRegistry.serverboundPlay().register(ModPayloads.LaunchFromInventory.TYPE, ModPayloads.LaunchFromInventory.CODEC);
		PayloadTypeRegistry.serverboundPlay().register(ModPayloads.Seize.TYPE, ModPayloads.Seize.CODEC);
		PayloadTypeRegistry.serverboundPlay().register(ModPayloads.Evade.TYPE, ModPayloads.Evade.CODEC);
		PayloadTypeRegistry.serverboundPlay().register(ModPayloads.Levitate.TYPE, ModPayloads.Levitate.CODEC);
		PayloadTypeRegistry.serverboundPlay().register(ModPayloads.Trigger.TYPE, ModPayloads.Trigger.CODEC);
		PayloadTypeRegistry.serverboundPlay().register(ModPayloads.Shield.TYPE, ModPayloads.Shield.CODEC);
		PayloadTypeRegistry.serverboundPlay().register(ModPayloads.Recall.TYPE, ModPayloads.Recall.CODEC);
		PayloadTypeRegistry.serverboundPlay().register(ModPayloads.EvadeRelease.TYPE, ModPayloads.EvadeRelease.CODEC);
		PayloadTypeRegistry.serverboundPlay().register(ModPayloads.SpendSkillPoint.TYPE, ModPayloads.SpendSkillPoint.CODEC);
		PayloadTypeRegistry.serverboundPlay().register(ModPayloads.ResetSkills.TYPE, ModPayloads.ResetSkills.CODEC);
		PayloadTypeRegistry.serverboundPlay().register(ModPayloads.RefundMasteryPoint.TYPE, ModPayloads.RefundMasteryPoint.CODEC);
		PayloadTypeRegistry.serverboundPlay().register(ModPayloads.BulkMastery.TYPE, ModPayloads.BulkMastery.CODEC);
		PayloadTypeRegistry.serverboundPlay().register(ModPayloads.BuySkillPoint.TYPE, ModPayloads.BuySkillPoint.CODEC);
		PayloadTypeRegistry.clientboundPlay().register(ModPayloads.PowerSync.TYPE, ModPayloads.PowerSync.CODEC);
		PayloadTypeRegistry.clientboundPlay().register(ModPayloads.ParryWindow.TYPE, ModPayloads.ParryWindow.CODEC);
		PayloadTypeRegistry.clientboundPlay().register(ModPayloads.ConfigSync.TYPE, ModPayloads.ConfigSync.CODEC);
		PayloadTypeRegistry.clientboundPlay().register(ModPayloads.Shot.TYPE, ModPayloads.Shot.CODEC);

		// Every joining player gets the server's tunable values.
		ServerPlayConnectionEvents.JOIN.register((handler, sender, server) ->
				sender.sendPacket(new ModPayloads.ConfigSync(JesseModConfig.local.toJson())));

		// Fabric runs these handlers on the server thread, so touching the world is safe.
		ServerPlayNetworking.registerGlobalReceiver(ModPayloads.SwitchForm.TYPE,
				(payload, ctx) -> ServiceWeaponItem.switchForm(ctx.player(), payload.backwards()));
		ServerPlayNetworking.registerGlobalReceiver(ModPayloads.SelectForm.TYPE,
				(payload, ctx) -> ServiceWeaponItem.selectForm(ctx.player(), payload.form()));
		ServerPlayNetworking.registerGlobalReceiver(ModPayloads.Trigger.TYPE,
				(payload, ctx) -> WeaponFiring.onTrigger(ctx.player(), payload.down()));
		ServerPlayNetworking.registerGlobalReceiver(ModPayloads.LaunchGrab.TYPE,
				(payload, ctx) -> LaunchAbility.grab(ctx.player(), payload.pos(), payload.entityId()));
		ServerPlayNetworking.registerGlobalReceiver(ModPayloads.LaunchThrow.TYPE,
				(payload, ctx) -> LaunchAbility.throwAll(ctx.player(), payload.targetIds()));
		ServerPlayNetworking.registerGlobalReceiver(ModPayloads.LaunchFromInventory.TYPE,
				(payload, ctx) -> LaunchAbility.grabFromInventory(ctx.player()));
		ServerPlayNetworking.registerGlobalReceiver(ModPayloads.CancelLaunch.TYPE,
				(payload, ctx) -> LaunchAbility.cancel(ctx.player()));
		ServerPlayNetworking.registerGlobalReceiver(ModPayloads.Seize.TYPE,
				(payload, ctx) -> SeizeAbility.trySeize(ctx.player(), payload.entityId()));
		ServerPlayNetworking.registerGlobalReceiver(ModPayloads.Evade.TYPE,
				(payload, ctx) -> EvadeAbility.tryEvade(ctx.player(), payload.dirX(), payload.dirZ(), payload.parry()));
		ServerPlayNetworking.registerGlobalReceiver(ModPayloads.EvadeRelease.TYPE,
				(payload, ctx) -> EvadeAbility.release(ctx.player()));
		ServerPlayNetworking.registerGlobalReceiver(ModPayloads.Recall.TYPE,
				(payload, ctx) -> Soulbound.recall(ctx.player()));
		ServerPlayNetworking.registerGlobalReceiver(ModPayloads.Shield.TYPE,
				(payload, ctx) -> ShieldAbility.toggle(ctx.player(), payload.light()));
		ServerPlayNetworking.registerGlobalReceiver(ModPayloads.Levitate.TYPE,
				(payload, ctx) -> LevitateAbility.onClientPhase(ctx.player(), payload.phase()));
		ServerPlayNetworking.registerGlobalReceiver(ModPayloads.SpendSkillPoint.TYPE, (payload, ctx) -> {
			SkillNode[] nodes = SkillNode.values();
			if (payload.node() < 0 || payload.node() >= nodes.length) return;
			if (payload.mastery()) SkillManager.tryUpgradeMastery(ctx.player(), nodes[payload.node()], false);
			else SkillManager.tryUpgrade(ctx.player(), nodes[payload.node()]);
		});
		ServerPlayNetworking.registerGlobalReceiver(ModPayloads.RefundMasteryPoint.TYPE, (payload, ctx) -> {
			SkillNode[] nodes = SkillNode.values();
			if (payload.node() >= 0 && payload.node() < nodes.length) SkillManager.refundMastery(ctx.player(), nodes[payload.node()], false);
		});
		ServerPlayNetworking.registerGlobalReceiver(ModPayloads.BulkMastery.TYPE, (payload, ctx) -> {
			SkillNode[] nodes = SkillNode.values();
			if (payload.node() < 0 || payload.node() >= nodes.length) return;
			if (payload.refund()) SkillManager.refundMastery(ctx.player(), nodes[payload.node()], true);
			else SkillManager.tryUpgradeMastery(ctx.player(), nodes[payload.node()], true);
		});
		ServerPlayNetworking.registerGlobalReceiver(ModPayloads.BuySkillPoint.TYPE,
				(payload, ctx) -> {
					if (payload.mastery()) SkillManager.buyMasteryPoint(ctx.player());
					else SkillManager.buyPoint(ctx.player());
				});
		ServerPlayNetworking.registerGlobalReceiver(ModPayloads.ResetSkills.TYPE,
				(payload, ctx) -> SkillManager.reset(ctx.player()));
	}
}
