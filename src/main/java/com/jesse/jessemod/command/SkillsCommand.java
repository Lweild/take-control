package com.jesse.jessemod.command;

import com.jesse.jessemod.power.Unlock;
import com.jesse.jessemod.power.Unlocks;
import com.mojang.brigadier.CommandDispatcher;
import com.mojang.brigadier.arguments.StringArgumentType;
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

import java.util.Arrays;
import java.util.Collection;
import java.util.List;
import java.util.stream.Stream;

/**
 * Operator command for the ability locks (until the skill tree hands out unlocks in play):
 * <pre>
 * /jessemod skills list &lt;player&gt;
 * /jessemod skills unlock &lt;players&gt; &lt;unlock|all&gt;
 * /jessemod skills lock &lt;players&gt; &lt;unlock|all&gt;
 * </pre>
 * Also how existing worlds give their players back everything they had before locks existed.
 */
public final class SkillsCommand {
	private SkillsCommand() {}

	private static final String ALL = "all";
	private static final DynamicCommandExceptionType UNKNOWN = new DynamicCommandExceptionType(
			id -> Component.translatable("commands.jessemod.skills.unknown", id));

	public static void register(CommandDispatcher<CommandSourceStack> dispatcher) {
		dispatcher.register(Commands.literal("jessemod")
				.requires(Commands.hasPermission(Commands.LEVEL_GAMEMASTERS))
				.then(Commands.literal("skills")
						.then(Commands.literal("list")
								.then(Commands.argument("player", EntityArgument.player())
										.executes(SkillsCommand::list)))
						.then(change("unlock", true))
						.then(change("lock", false))));
	}

	private static com.mojang.brigadier.builder.LiteralArgumentBuilder<CommandSourceStack> change(String name, boolean grant) {
		return Commands.literal(name)
				.then(Commands.argument("targets", EntityArgument.players())
						.then(Commands.argument("unlock", StringArgumentType.word())
								.suggests((ctx, builder) -> SharedSuggestionProvider.suggest(
										Stream.concat(Stream.of(ALL), Arrays.stream(Unlock.values()).map(Unlock::getSerializedName)), builder))
								.executes(ctx -> apply(ctx, grant))));
	}

	private static int apply(CommandContext<CommandSourceStack> ctx, boolean grant) throws CommandSyntaxException {
		Collection<ServerPlayer> targets = EntityArgument.getPlayers(ctx, "targets");
		List<Unlock> unlocks = parse(StringArgumentType.getString(ctx, "unlock"));
		int changed = 0;
		for (ServerPlayer player : targets) {
			changed += grant ? Unlocks.grant(player, unlocks) : Unlocks.revoke(player, unlocks);
		}
		int total = changed;
		String key = grant ? "commands.jessemod.skills.unlocked" : "commands.jessemod.skills.locked";
		ctx.getSource().sendSuccess(() -> Component.translatable(key, total, targets.size()), true);
		return total;
	}

	private static List<Unlock> parse(String id) throws CommandSyntaxException {
		if (ALL.equals(id)) return List.of(Unlock.values());
		Unlock unlock = Unlock.byId(id);
		if (unlock == null) throw UNKNOWN.create(id);
		return List.of(unlock);
	}

	private static int list(CommandContext<CommandSourceStack> ctx) throws CommandSyntaxException {
		ServerPlayer player = EntityArgument.getPlayer(ctx, "player");
		var unlocked = Unlocks.get(player);
		if (unlocked.isEmpty()) {
			ctx.getSource().sendSuccess(() -> Component.translatable("commands.jessemod.skills.list.none", player.getDisplayName()), false);
		} else {
			Component names = ComponentUtils.formatList(unlocked.stream().map(Unlock::displayName).toList(), Component.literal(", "));
			ctx.getSource().sendSuccess(() -> Component.translatable("commands.jessemod.skills.list", player.getDisplayName(), names), false);
		}
		return unlocked.size();
	}
}
