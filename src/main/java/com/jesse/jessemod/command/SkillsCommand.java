package com.jesse.jessemod.command;

import com.jesse.jessemod.skill.SkillBranch;
import com.jesse.jessemod.skill.SkillData;
import com.jesse.jessemod.skill.SkillManager;
import com.jesse.jessemod.skill.SkillNode;
import com.jesse.jessemod.skill.SkillTree;
import com.mojang.brigadier.CommandDispatcher;
import com.mojang.brigadier.arguments.IntegerArgumentType;
import com.mojang.brigadier.arguments.StringArgumentType;
import com.mojang.brigadier.builder.LiteralArgumentBuilder;
import com.mojang.brigadier.context.CommandContext;
import com.mojang.brigadier.exceptions.CommandSyntaxException;
import com.mojang.brigadier.exceptions.DynamicCommandExceptionType;
import net.minecraft.commands.CommandSourceStack;
import net.minecraft.commands.Commands;
import net.minecraft.commands.SharedSuggestionProvider;
import net.minecraft.commands.arguments.EntityArgument;
import net.minecraft.network.chat.Component;
import net.minecraft.network.chat.ComponentUtils;
import net.minecraft.server.level.ServerPlayer;

import java.util.ArrayList;
import java.util.Arrays;
import java.util.Collection;
import java.util.List;
import java.util.function.UnaryOperator;

/**
 * Operator command for the skill tree (how points are earned in play isn't designed yet):
 * <pre>
 * /jessemod skills list &lt;player&gt;
 * /jessemod skills points &lt;players&gt; add|set &lt;amount&gt;
 * /jessemod skills set &lt;players&gt; &lt;skill&gt; &lt;level&gt;   (no prerequisites, no points spent)
 * /jessemod skills max &lt;players&gt;                      (every skill at max level, mastery kept)
 * /jessemod skills reset &lt;players&gt;                    (every spent point back, mastery points too)
 * /jessemod skills mastery points &lt;players&gt; add|set &lt;amount&gt;
 * /jessemod skills mastery set &lt;players&gt; &lt;skill&gt; &lt;level&gt;
 * </pre>
 * Points are capped so spent + unspent never goes over the tree's {@link SkillNode#TOTAL_LEVELS}
 * (mastery: {@link SkillTree#TOTAL_MASTERY}).
 */
public final class SkillsCommand {
	private SkillsCommand() {}

	private static final DynamicCommandExceptionType UNKNOWN = new DynamicCommandExceptionType(
			id -> Component.translatable("commands.jessemod.skills.unknown", id));

	public static void register(CommandDispatcher<CommandSourceStack> dispatcher) {
		dispatcher.register(Commands.literal("jessemod")
				.requires(Commands.hasPermission(Commands.LEVEL_GAMEMASTERS))
				.then(Commands.literal("skills")
						.then(Commands.literal("list")
								.then(Commands.argument("player", EntityArgument.player())
										.executes(SkillsCommand::list)))
						.then(Commands.literal("points")
								.then(Commands.argument("targets", EntityArgument.players())
										.then(Commands.literal("add")
												.then(Commands.argument("amount", IntegerArgumentType.integer())
														.executes(ctx -> points(ctx, true))))
										.then(Commands.literal("set")
												.then(Commands.argument("amount", IntegerArgumentType.integer(0, SkillNode.TOTAL_LEVELS))
														.executes(ctx -> points(ctx, false))))))
						.then(Commands.literal("set")
								.then(Commands.argument("targets", EntityArgument.players())
										.then(Commands.argument("skill", StringArgumentType.word())
												.suggests((ctx, builder) -> SharedSuggestionProvider.suggest(
														Arrays.stream(SkillNode.values()).map(SkillNode::getSerializedName), builder))
												.then(Commands.argument("level", IntegerArgumentType.integer(0, 3))
														.executes(SkillsCommand::setLevel)))))
						.then(whole("max", "commands.jessemod.skills.max", SkillData::withTreeMaxed))
						.then(whole("reset", "commands.jessemod.skills.reset", SkillData::reset))
						.then(Commands.literal("mastery")
								.then(Commands.literal("points")
										.then(Commands.argument("targets", EntityArgument.players())
												.then(Commands.literal("add")
														.then(Commands.argument("amount", IntegerArgumentType.integer())
																.executes(ctx -> masteryPoints(ctx, true))))
												.then(Commands.literal("set")
														.then(Commands.argument("amount", IntegerArgumentType.integer(0, SkillTree.TOTAL_MASTERY))
																.executes(ctx -> masteryPoints(ctx, false))))))
								.then(Commands.literal("set")
										.then(Commands.argument("targets", EntityArgument.players())
												.then(Commands.argument("skill", StringArgumentType.word())
														.suggests((ctx, builder) -> SharedSuggestionProvider.suggest(
																Arrays.stream(SkillNode.values()).filter(n -> SkillTree.masteryCap(n) > 0)
																		.map(SkillNode::getSerializedName), builder))
														.then(Commands.argument("level", IntegerArgumentType.integer(0, 127))
																.executes(SkillsCommand::setMastery))))))));
	}

	/** A subcommand that changes each target's whole tree the same way. */
	private static LiteralArgumentBuilder<CommandSourceStack> whole(String name, String messageKey, UnaryOperator<SkillData> change) {
		return Commands.literal(name)
				.then(Commands.argument("targets", EntityArgument.players())
						.executes(ctx -> {
							Collection<ServerPlayer> targets = EntityArgument.getPlayers(ctx, "targets");
							for (ServerPlayer player : targets) SkillManager.set(player, change.apply(SkillTree.data(player)));
							ctx.getSource().sendSuccess(() -> Component.translatable(messageKey, targets.size()), true);
							return targets.size();
						}));
	}

	private static int points(CommandContext<CommandSourceStack> ctx, boolean add) throws CommandSyntaxException {
		Collection<ServerPlayer> targets = EntityArgument.getPlayers(ctx, "targets");
		int amount = IntegerArgumentType.getInteger(ctx, "amount");
		for (ServerPlayer player : targets) {
			SkillData data = SkillTree.data(player);
			SkillManager.set(player, data.withPoints(add ? data.points() + amount : amount));
		}
		String key = add ? "commands.jessemod.skills.points.add" : "commands.jessemod.skills.points.set";
		ctx.getSource().sendSuccess(() -> Component.translatable(key, amount, targets.size()), true);
		return targets.size();
	}

	private static int masteryPoints(CommandContext<CommandSourceStack> ctx, boolean add) throws CommandSyntaxException {
		Collection<ServerPlayer> targets = EntityArgument.getPlayers(ctx, "targets");
		int amount = IntegerArgumentType.getInteger(ctx, "amount");
		for (ServerPlayer player : targets) {
			SkillData data = SkillTree.data(player);
			SkillManager.set(player, data.withMasteryPoints(add ? data.masteryPoints() + amount : amount));
		}
		String key = add ? "commands.jessemod.skills.mastery_points.add" : "commands.jessemod.skills.mastery_points.set";
		ctx.getSource().sendSuccess(() -> Component.translatable(key, amount, targets.size()), true);
		return targets.size();
	}

	private static int setMastery(CommandContext<CommandSourceStack> ctx) throws CommandSyntaxException {
		Collection<ServerPlayer> targets = EntityArgument.getPlayers(ctx, "targets");
		String id = StringArgumentType.getString(ctx, "skill");
		SkillNode node = SkillNode.byId(id);
		if (node == null || SkillTree.masteryCap(node) <= 0) throw UNKNOWN.create(id);
		int level = Math.min(IntegerArgumentType.getInteger(ctx, "level"), SkillTree.masteryCap(node));
		for (ServerPlayer player : targets) SkillManager.set(player, SkillTree.data(player).withMastery(node, level));
		ctx.getSource().sendSuccess(() -> Component.translatable("commands.jessemod.skills.mastery_set",
				node.displayName(), level, targets.size()), true);
		return targets.size();
	}

	private static int setLevel(CommandContext<CommandSourceStack> ctx) throws CommandSyntaxException {
		Collection<ServerPlayer> targets = EntityArgument.getPlayers(ctx, "targets");
		String id = StringArgumentType.getString(ctx, "skill");
		SkillNode node = SkillNode.byId(id);
		if (node == null) throw UNKNOWN.create(id);
		int level = Math.min(IntegerArgumentType.getInteger(ctx, "level"), node.maxLevel);
		for (ServerPlayer player : targets) SkillManager.set(player, SkillTree.data(player).withLevel(node, level));
		ctx.getSource().sendSuccess(() -> Component.translatable("commands.jessemod.skills.set",
				node.displayName(), level, targets.size()), true);
		return targets.size();
	}

	private static int list(CommandContext<CommandSourceStack> ctx) throws CommandSyntaxException {
		ServerPlayer player = EntityArgument.getPlayer(ctx, "player");
		SkillData data = SkillTree.data(player);
		ctx.getSource().sendSuccess(() -> Component.translatable("commands.jessemod.skills.list",
				player.getDisplayName(), data.points(), data.spent(), SkillNode.TOTAL_LEVELS), false);
		for (SkillBranch branch : SkillBranch.values()) {
			List<Component> levels = new ArrayList<>();
			for (SkillNode node : SkillNode.values()) {
				if (node.branch == branch && data.level(node) > 0) {
					levels.add(data.mastery(node) > 0
							? Component.translatable("commands.jessemod.skills.list.level_mastery", node.displayName(),
									data.level(node), node.maxLevel, data.mastery(node), SkillTree.masteryCap(node))
							: Component.translatable("commands.jessemod.skills.list.level", node.displayName(),
									data.level(node), node.maxLevel));
				}
			}
			Component line = levels.isEmpty() ? Component.translatable("commands.jessemod.skills.list.empty")
					: ComponentUtils.formatList(levels, Component.literal(", "));
			ctx.getSource().sendSuccess(() -> Component.translatable("commands.jessemod.skills.list.branch",
					branch.displayName(), line), false);
		}
		if (data.isTreeMaxed() || data.masteryPoints() > 0 || data.masterySpent() > 0) {
			ctx.getSource().sendSuccess(() -> Component.translatable("commands.jessemod.skills.list.mastery",
					data.masteryPoints(), data.masterySpent(), SkillTree.TOTAL_MASTERY,
					SkillTree.formatKills(data.masteryKillTenths()), SkillTree.MASTERY_KILLS_PER_POINT), false);
		}
		return data.spent();
	}
}
