package com.jesse.jessemod.client;

import com.jesse.jessemod.network.ModPayloads;
import com.jesse.jessemod.power.PowerConfig;
import com.jesse.jessemod.registry.ModItems;
import com.jesse.jessemod.skill.SkillBranch;
import com.jesse.jessemod.skill.SkillData;
import com.jesse.jessemod.skill.SkillNode;
import com.jesse.jessemod.skill.SkillTree;
import net.fabricmc.fabric.api.client.networking.v1.ClientPlayNetworking;
import net.minecraft.ChatFormatting;
import net.minecraft.client.gui.GuiGraphicsExtractor;
import net.minecraft.client.gui.components.Button;
import net.minecraft.client.gui.components.Tooltip;
import net.minecraft.client.gui.screens.Screen;
import net.minecraft.client.input.KeyEvent;
import net.minecraft.client.input.MouseButtonEvent;
import net.minecraft.client.player.LocalPlayer;
import net.minecraft.client.resources.sounds.SimpleSoundInstance;
import net.minecraft.network.chat.Component;
import net.minecraft.network.chat.MutableComponent;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.util.Mth;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import org.joml.Matrix3x2fStack;

import java.math.BigDecimal;
import java.math.RoundingMode;
import java.util.ArrayList;
import java.util.EnumMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.function.IntToDoubleFunction;

/**
 * The skill tree (Skill Tree key, K by default). Four branches around an always-unlocked centre,
 * clockwise from the top: Core, Defensive, Weapon, Offensive. Each branch has the same shape
 * (see {@link SkillNode}), a plus: node 1 nearest the centre, then node 4 with 2 and 3 on either side
 * of it, and node 5 outermost.
 * <p>
 * Clicking a node that can be upgraded asks the server to spend a point; the screen just draws
 * the synced {@link SkillData}, so it updates itself when the server answers. The whole tree is
 * laid out in fixed "tree units" and scaled down to fit small windows.
 * <p>
 * Mastery shares the screen: once the tree is maxed, the header shows mastery points, the Buy button
 * buys mastery points instead, clicking a skill with mastery spends one there, and a gold bar under
 * each such skill shows how far its mastery has gone.
 */
public class SkillTreeScreen extends Screen {
	/** Distance between neighbouring nodes of a branch, centre to centre, in tree units (pixels at scale 1). */
	private static final int UNIT = 40;
	/**
	 * From the centre out to node 1, in tree units. Must stay longer than {@link #UNIT}: the elbow links
	 * of neighbouring branches would cross otherwise.
	 */
	private static final int STEM = 64;
	private static final int NODE = 22;
	private static final int HALF = NODE / 2;
	private static final int LINE_WIDTH = 2;
	/** How far node 5 is from the centre, in tree units. */
	private static final int REACH = STEM + 2 * UNIT;
	/** Half the tree's height in tree units, labels included (for fitting it on screen). */
	private static final int TREE_HALF_HEIGHT = REACH + HALF + 20;
	/** Gap between node 5 and its branch name. */
	private static final int LABEL_GAP = 5;
	private static final int HEADER = 44;
	private static final int FOOTER = 32;
	/** Ticks the Reset button waits for its confirming second click. */
	private static final int RESET_CONFIRM_TICKS = 60;

	private static final int COLOR_PANEL = 0xE0101418;
	private static final int COLOR_LOCKED = 0xFF3A3F47;
	private static final int COLOR_LINE_LOCKED = 0xFF2A2E35;
	private static final int COLOR_DIM_ICON = 0xB0101418;
	private static final int COLOR_PIP_EMPTY = 0xFF2A2E35;
	private static final int COLOR_TEXT = 0xFFFFFFFF;
	private static final int COLOR_SUBTEXT = 0xFFB0B8C0;
	private static final int COLOR_MASTERY = 0xFFFFC23A;

	private static final Map<SkillNode, ItemStack> ICONS = new EnumMap<>(SkillNode.class);

	private Button resetButton;
	private Button buyButton;
	/** XP the Buy button's tooltip was last built for (rebuilt only when it changes). */
	private int buyTooltipXp = -1;
	/** Keep the spendable-node pulse moving while single-player simulation is paused. */
	private int animationTicks;
	/** Whether the Buy button currently buys mastery points (it switches once no more ability points can be had). */
	private boolean buyingMastery;
	private int resetConfirm;
	private float scale = 1f;
	private int centerX;
	private int centerY;

	public SkillTreeScreen() {
		super(Component.translatable("screen.jessemod.skill_tree"));
	}

	private static ItemStack icon(SkillNode node) {
		if (ICONS.isEmpty()) {
			ICONS.put(SkillNode.CORE_SPEED, new ItemStack(Items.SUGAR));
			ICONS.put(SkillNode.CORE_ENERGY, new ItemStack(Items.PRISMARINE_CRYSTALS));
			ICONS.put(SkillNode.CORE_ENERGY_REGEN, new ItemStack(Items.GLOWSTONE_DUST));
			ICONS.put(SkillNode.CORE_HEALTH, new ItemStack(Items.GOLDEN_APPLE));
			ICONS.put(SkillNode.CORE_MASTERY, new ItemStack(Items.NETHER_STAR));
			ICONS.put(SkillNode.EVADE, new ItemStack(Items.FEATHER));
			ICONS.put(SkillNode.EVADE_MASTERY, new ItemStack(Items.RABBIT_FOOT));
			ICONS.put(SkillNode.PROJECTILE_SLOW, new ItemStack(Items.COBWEB));
			ICONS.put(SkillNode.SHIELD, new ItemStack(Items.SHIELD));
			ICONS.put(SkillNode.DEFENSIVE_MASTERY, new ItemStack(Items.PHANTOM_MEMBRANE));
			ICONS.put(SkillNode.WEAPON_FORMS, new ItemStack(ModItems.SERVICE_WEAPON));
			ICONS.put(SkillNode.WEAPON_AMMO, new ItemStack(Items.GUNPOWDER));
			ICONS.put(SkillNode.WEAPON_DAMAGE, new ItemStack(Items.BLAZE_POWDER));
			ICONS.put(SkillNode.WEAPON_COOLING, new ItemStack(Items.BLUE_ICE));
			ICONS.put(SkillNode.WEAPON_ULTIMATE, new ItemStack(Items.END_CRYSTAL));
			ICONS.put(SkillNode.SEIZE, new ItemStack(Items.LEAD));
			ICONS.put(SkillNode.LAUNCH_EFFICIENCY, new ItemStack(Items.EMERALD));
			ICONS.put(SkillNode.LAUNCH_PROJECTILES, new ItemStack(Items.ARROW));
			ICONS.put(SkillNode.LAUNCH_POWER, new ItemStack(Items.ANVIL));
			ICONS.put(SkillNode.LAUNCH_MASTERY, new ItemStack(Items.HEAVY_CORE));
		}
		return ICONS.get(node);
	}

	// ---- Layout -------------------------------------------------------------------

	/** Outward direction of a branch on screen (x, y): Core up, then clockwise. */
	private static int[] direction(SkillBranch branch) {
		return switch (branch) {
			case CORE -> new int[] {0, -1};
			case DEFENSIVE -> new int[] {1, 0};
			case WEAPON -> new int[] {0, 1};
			case OFFENSIVE -> new int[] {-1, 0};
		};
	}

	/**
	 * A point of a branch in tree units: {@code along} out from the centre, {@code side} across
	 * (positive = a quarter turn clockwise from the branch's direction).
	 */
	private static int[] point(SkillBranch branch, int along, int side) {
		int[] d = direction(branch);
		int px = -d[1];
		int py = d[0]; // d turned a quarter clockwise
		return new int[] {d[0] * along + px * side, d[1] * along + py * side};
	}

	/**
	 * Each branch is a plus around node 4: node 1 at {@link #STEM} out, node 4 one {@link #UNIT}
	 * further with nodes 2 and 3 one unit to either side of it (clockwise side = 3), node 5 one more
	 * unit out.
	 */
	private static int along(SkillNode node) {
		return switch (node.index) {
			case 1 -> STEM;
			case 5 -> REACH;
			default -> STEM + UNIT;
		};
	}

	private static int side(SkillNode node) {
		return node.index == 2 ? -UNIT : node.index == 3 ? UNIT : 0;
	}

	/** A node's centre in tree units. */
	private static int[] position(SkillNode node) {
		return point(node.branch, along(node), side(node));
	}

	@Override
	protected void init() {
		int top = HEADER;
		int bottom = height - FOOTER;
		centerX = width / 2;
		centerY = (top + bottom) / 2;
		// The side branches' names sit past their outermost node, so they set the tree's width.
		int labelWidth = Math.max(font.width(SkillBranch.DEFENSIVE.displayName()), font.width(SkillBranch.OFFENSIVE.displayName()));
		int treeHalfWidth = REACH + HALF + LABEL_GAP + labelWidth + 4;
		scale = Math.min(1f, Math.min((bottom - top) / (2f * TREE_HALF_HEIGHT), (width - 16) / (2f * treeHalfWidth)));

		int buttonY = height - FOOTER + 6;
		addRenderableWidget(Button.builder(Component.translatable("screen.jessemod.hud.edit"),
				b -> minecraft.gui.setScreen(new HudEditorScreen(this))).bounds(width - 63, 4, 59, 18).build());
		buyButton = addRenderableWidget(Button.builder(Component.translatable("screen.jessemod.skill_tree.buy", SkillTree.XP_PER_POINT),
				b -> ClientPlayNetworking.send(new ModPayloads.BuySkillPoint(buyingMastery))).bounds(width / 2 - 154, buttonY, 100, 20).build());
		buyingMastery = false; // Reconcile the fresh button's ability-point label when returning from Edit HUD.
		buyTooltipXp = -1;
		resetButton = addRenderableWidget(Button.builder(Component.translatable("screen.jessemod.skill_tree.reset"), b -> onReset())
				.bounds(width / 2 - 50, buttonY, 100, 20).build());
		addRenderableWidget(Button.builder(Component.translatable("gui.done"), b -> onClose())
				.bounds(width / 2 + 54, buttonY, 100, 20).build());
		resetConfirm = 0;
		updateResetButton();
		updateBuyButton();
	}

	private void onReset() {
		if (resetConfirm > 0) {
			ClientPlayNetworking.send(new ModPayloads.ResetSkills());
			resetConfirm = 0;
		} else {
			resetConfirm = RESET_CONFIRM_TICKS;
		}
		updateResetButton();
	}

	/** With the whole tree maxed, Reset only takes back mastery (same rule as {@link com.jesse.jessemod.skill.SkillManager#reset}). */
	private void updateResetButton() {
		LocalPlayer player = minecraft.player;
		SkillData data = player == null ? SkillData.EMPTY : SkillTree.data(player);
		boolean masteryOnly = data.isTreeMaxed();
		resetButton.active = masteryOnly ? data.masterySpent() > 0 : data.spent() > 0 || data.masterySpent() > 0;
		resetButton.setMessage(resetConfirm > 0
				? Component.translatable("screen.jessemod.skill_tree.reset_confirm").withStyle(ChatFormatting.RED)
				: Component.translatable(masteryOnly ? "screen.jessemod.skill_tree.reset_mastery" : "screen.jessemod.skill_tree.reset"));
	}

	/**
	 * Buy: active when the trade would go through; the tooltip explains the cost and what you have.
	 * Once every ability point is had and mastery is open, it buys mastery points instead.
	 */
	private void updateBuyButton() {
		LocalPlayer player = minecraft.player;
		if (player == null) return;
		SkillData data = SkillTree.data(player);
		boolean mastery = SkillTree.masteryOpen(player) && data.spent() + data.points() >= SkillNode.TOTAL_LEVELS;
		if (mastery != buyingMastery) {
			buyingMastery = mastery;
			buyTooltipXp = -1;
			buyButton.setMessage(mastery
					? Component.translatable("screen.jessemod.skill_tree.buy_mastery", SkillTree.MASTERY_XP_PER_POINT)
					: Component.translatable("screen.jessemod.skill_tree.buy", SkillTree.XP_PER_POINT));
		}
		buyButton.active = mastery ? SkillTree.canBuyMasteryPoint(player) : SkillTree.canBuyPoint(player);
		int xp = SkillTree.totalXp(player);
		if (xp != buyTooltipXp) {
			buyTooltipXp = xp;
			buyButton.setTooltip(Tooltip.create(mastery
					? Component.translatable("screen.jessemod.skill_tree.buy_mastery.tooltip",
							SkillTree.MASTERY_XP_PER_POINT, SkillTree.MASTERY_KILLS_PER_POINT, xp)
					: Component.translatable("screen.jessemod.skill_tree.buy.tooltip",
							SkillTree.XP_PER_POINT, SkillTree.XP_LEVELS_PER_POINT, xp)));
		}
	}

	@Override
	public void tick() {
		animationTicks++;
		if (resetConfirm > 0) resetConfirm--;
		updateResetButton();
		updateBuyButton();
	}

	@Override
	public boolean keyPressed(KeyEvent event) {
		// The key that opens the tree closes it too.
		if (ModKeyMappings.SKILL_TREE.matches(event)) {
			onClose();
			return true;
		}
		return super.keyPressed(event);
	}

	// ---- Input --------------------------------------------------------------------

	/** The node under the mouse, or null (0 = the centre is reported as null too). */
	private SkillNode nodeAt(double mouseX, double mouseY) {
		double tx = (mouseX - centerX) / scale;
		double ty = (mouseY - centerY) / scale;
		for (SkillNode node : SkillNode.values()) {
			int[] p = position(node);
			if (Math.abs(tx - p[0]) <= HALF && Math.abs(ty - p[1]) <= HALF) return node;
		}
		return null;
	}

	private boolean overCenter(double mouseX, double mouseY) {
		return Math.abs((mouseX - centerX) / scale) <= HALF && Math.abs((mouseY - centerY) / scale) <= HALF;
	}

	@Override
	public boolean mouseClicked(MouseButtonEvent event, boolean doubleClick) {
		if (event.button() == 0 && minecraft.player != null) {
			SkillNode node = nodeAt(event.x(), event.y());
			if (node != null) {
				// Only ask when it can work; the tooltip already says why it can't.
				SkillData data = SkillTree.data(minecraft.player);
				boolean level = data.canUpgrade(node);
				if (level || canMaster(minecraft.player, data, node)) {
					if (event.hasShiftDown()) {
						// Shift is mastery-only, including in creative where both currencies can be available.
						if (level || !ClientPlayNetworking.canSend(ModPayloads.BulkMastery.TYPE)) return true;
						ClientPlayNetworking.send(new ModPayloads.BulkMastery(node.ordinal(), false));
					} else {
						ClientPlayNetworking.send(new ModPayloads.SpendSkillPoint(node.ordinal(), !level));
					}
					minecraft.getSoundManager().play(SimpleSoundInstance.forUI(SoundEvents.UI_BUTTON_CLICK, 1f));
				}
				return true;
			}
		}
		if (event.button() == 1 && minecraft.player != null) {
			SkillNode node = nodeAt(event.x(), event.y());
			if (node != null) {
				// Right-click: the inverse of spending a mastery point.
				if (SkillTree.data(minecraft.player).mastery(node) > 0) {
					if (event.hasShiftDown()) {
						if (!ClientPlayNetworking.canSend(ModPayloads.BulkMastery.TYPE)) return true;
						ClientPlayNetworking.send(new ModPayloads.BulkMastery(node.ordinal(), true));
					} else {
						ClientPlayNetworking.send(new ModPayloads.RefundMasteryPoint(node.ordinal()));
					}
					minecraft.getSoundManager().play(SimpleSoundInstance.forUI(SoundEvents.UI_BUTTON_CLICK, 0.8f));
				}
				return true;
			}
		}
		return super.mouseClicked(event, doubleClick);
	}

	/** Can a mastery point go into this node now (mastery open, a point to spend, room left)? */
	private static boolean canMaster(LocalPlayer player, SkillData data, SkillNode node) {
		return data.canUpgradeMastery(node, SkillTree.masteryOpen(player));
	}

	// ---- Drawing ------------------------------------------------------------------

	@Override
	public void extractRenderState(GuiGraphicsExtractor g, int mouseX, int mouseY, float partialTick) {
		LocalPlayer player = minecraft.player;
		if (player == null) return;
		SkillData data = SkillTree.data(player);
		float time = animationTicks + partialTick;

		drawHeader(g, player, data);

		Matrix3x2fStack pose = g.pose();
		pose.pushMatrix();
		pose.translate(centerX, centerY);
		pose.scale(scale);
		for (SkillNode node : SkillNode.values()) drawLink(g, data, node);
		drawCenter(g);
		SkillNode hovered = nodeAt(mouseX, mouseY);
		boolean masteryOpen = SkillTree.masteryOpen(player);
		for (SkillNode node : SkillNode.values()) {
			drawNodeBox(g, data, node, node == hovered, time, masteryOpen && canMaster(player, data, node));
		}
		for (SkillNode node : SkillNode.values()) {
			int[] p = position(node);
			g.item(icon(node), p[0] - 8, p[1] - 8);
		}
		// Items render in their own pass: start a new layer so the dimming and pips land on top.
		g.nextStratum();
		for (SkillNode node : SkillNode.values()) drawNodeOverlay(g, data, node, masteryOpen);
		for (SkillBranch branch : SkillBranch.values()) drawBranchLabel(g, branch);
		pose.popMatrix();

		super.extractRenderState(g, mouseX, mouseY, partialTick);

		if (hovered != null) {
			g.setComponentTooltipForNextFrame(font, tooltip(player, data, hovered), mouseX, mouseY);
		} else if (overCenter(mouseX, mouseY)) {
			g.setComponentTooltipForNextFrame(font, List.of(
					Component.translatable("screen.jessemod.skill_tree.center").withStyle(ChatFormatting.WHITE),
					Component.translatable("screen.jessemod.skill_tree.center.desc").withStyle(ChatFormatting.GRAY)), mouseX, mouseY);
		}
	}

	private void drawHeader(GuiGraphicsExtractor g, LocalPlayer player, SkillData data) {
		g.centeredText(font, title, width / 2, 6, COLOR_TEXT);
		Component points = Component.translatable("screen.jessemod.skill_tree.points",
				Component.literal(Integer.toString(data.points())).withStyle(data.points() > 0 ? ChatFormatting.GREEN : ChatFormatting.GRAY),
				data.spent(), SkillNode.TOTAL_LEVELS);
		g.centeredText(font, points, width / 2, 18, COLOR_SUBTEXT);
		if (SkillTree.masteryOpen(player) || data.masteryPoints() > 0 || data.masterySpent() > 0) {
			Component mastery = Component.translatable("screen.jessemod.skill_tree.mastery_points",
					Component.literal(Integer.toString(data.masteryPoints())).withStyle(data.masteryPoints() > 0 ? ChatFormatting.GREEN : ChatFormatting.GRAY),
					data.masterySpent(), SkillTree.TOTAL_MASTERY,
					SkillTree.formatKills(SkillTree.MASTERY_KILLS_PER_POINT * 10 - data.masteryKillTenths()));
			g.centeredText(font, mastery, width / 2, 29, SkillTree.masteryOpen(player) ? COLOR_MASTERY : COLOR_SUBTEXT);
		}
		if (player.isCreative()) {
			g.text(font, Component.translatable("screen.jessemod.skill_tree.creative"), 6, 6, 0xFFFFD060);
		}
	}

	/**
	 * The line from a node's parent (or the centre) out to it: lit once the parent is maxed.
	 * Nodes 2 and 3 sit beside node 4 but hang off node 1, so their links leave node 1 sideways
	 * and turn outward, an elbow around node 4.
	 */
	private static void drawLink(GuiGraphicsExtractor g, SkillData data, SkillNode node) {
		int[] to = position(node);
		int color = data.prerequisitesMet(node) ? node.branch.color : COLOR_LINE_LOCKED;
		SkillNode parent = node.parent();
		if (parent == null) {
			drawSegment(g, new int[] {0, 0}, to, color);
			return;
		}
		int[] from = position(parent);
		if (side(node) != 0 && along(node) != along(parent)) {
			int[] corner = point(node.branch, along(parent), side(node));
			drawSegment(g, from, corner, color);
			drawSegment(g, corner, to, color);
		} else {
			drawSegment(g, from, to, color);
		}
	}

	/** A horizontal or vertical line (so a fill is enough), overlapping at the ends so elbows join. */
	private static void drawSegment(GuiGraphicsExtractor g, int[] from, int[] to, int color) {
		int x0 = Math.min(from[0], to[0]) - LINE_WIDTH / 2;
		int x1 = Math.max(from[0], to[0]) + (LINE_WIDTH + 1) / 2;
		int y0 = Math.min(from[1], to[1]) - LINE_WIDTH / 2;
		int y1 = Math.max(from[1], to[1]) + (LINE_WIDTH + 1) / 2;
		g.fill(x0, y0, x1, y1, color);
	}

	private void drawCenter(GuiGraphicsExtractor g) {
		g.fill(-HALF - 1, -HALF - 1, HALF + 1, HALF + 1, 0xFF000000);
		g.fill(-HALF, -HALF, HALF, HALF, COLOR_PANEL);
		g.outline(-HALF, -HALF, NODE, NODE, 0xFFE0E0E0);
		g.item(new ItemStack(Items.ENDER_EYE), -8, -8);
	}

	private static void drawNodeBox(GuiGraphicsExtractor g, SkillData data, SkillNode node, boolean hovered, float time,
									boolean masterable) {
		int[] p = position(node);
		int x = p[0] - HALF;
		int y = p[1] - HALF;
		int level = data.level(node);
		int border;
		if (masterable) {
			// Can take a mastery point right now: pulse between gold and white.
			float pulse = 0.5f + 0.5f * Mth.sin(time * 0.25f);
			border = mix(COLOR_MASTERY, 0xFFFFFFFF, pulse * 0.6f);
		} else if (data.isMaxed(node)) {
			border = node.branch.color;
		} else if (data.canUpgrade(node)) {
			// Can take a point right now: pulse between the branch colour and white.
			float pulse = 0.5f + 0.5f * Mth.sin(time * 0.25f);
			border = mix(node.branch.color, 0xFFFFFFFF, pulse * 0.6f);
		} else if (level > 0) {
			border = mix(node.branch.color, 0xFF000000, 0.35f);
		} else {
			border = COLOR_LOCKED;
		}
		if (hovered) border = mix(border, 0xFFFFFFFF, 0.4f);
		g.fill(x - 1, y - 1, x + NODE + 1, y + NODE + 1, 0xFF000000);
		int background = data.isMaxed(node) ? mix(node.branch.color, 0xFF101418, 0.72f) : COLOR_PANEL;
		g.fill(x, y, x + NODE, y + NODE, background);
		g.outline(x, y, NODE, NODE, border);
		if (data.isMaxed(node)) g.outline(x + 1, y + 1, NODE - 2, NODE - 2, mix(border, 0xFF000000, 0.4f));
	}

	/**
	 * Dims nodes whose path isn't open yet, draws one pip per level under each node and, with mastery
	 * open (or some put in), a gold bar under the pips filled by the node's share of its mastery cap.
	 */
	private static void drawNodeOverlay(GuiGraphicsExtractor g, SkillData data, SkillNode node, boolean masteryOpen) {
		int[] p = position(node);
		if (!data.prerequisitesMet(node)) {
			g.fill(p[0] - 8, p[1] - 8, p[0] + 8, p[1] + 8, COLOR_DIM_ICON);
		}
		int pipWidth = 4;
		int gap = 1;
		int total = node.maxLevel * pipWidth + (node.maxLevel - 1) * gap;
		int x = p[0] - total / 2;
		int y = p[1] + HALF + 2;
		for (int i = 0; i < node.maxLevel; i++) {
			int color = i < data.level(node) ? node.branch.color : COLOR_PIP_EMPTY;
			g.fill(x - 1, y - 1, x + pipWidth + 1, y + 3, 0xFF000000);
			g.fill(x, y, x + pipWidth, y + 2, color);
			x += pipWidth + gap;
		}
		int cap = SkillTree.masteryCap(node);
		if (cap > 0 && (masteryOpen || data.mastery(node) > 0)) {
			int barX = p[0] - HALF + 2;
			int barW = NODE - 4;
			int barY = y + 4;
			int filled = Math.round(barW * (float) data.mastery(node) / cap);
			g.fill(barX - 1, barY - 1, barX + barW + 1, barY + 3, 0xFF000000);
			g.fill(barX, barY, barX + barW, barY + 2, COLOR_PIP_EMPTY);
			if (filled > 0) g.fill(barX, barY, barX + filled, barY + 2, COLOR_MASTERY);
		}
	}

	/**
	 * Branch name just past its outermost node, outward: above Core, below Weapon (under the pips),
	 * and beside the side branches, where above node 5 would run into nodes 2 and 3.
	 */
	private void drawBranchLabel(GuiGraphicsExtractor g, SkillBranch branch) {
		int[] d = direction(branch);
		int[] outer = position(SkillNode.get(branch, 5));
		Component name = branch.displayName();
		if (d[1] < 0) {
			g.centeredText(font, name, outer[0], outer[1] - HALF - 4 - font.lineHeight, branch.color);
		} else if (d[1] > 0) {
			g.centeredText(font, name, outer[0], outer[1] + HALF + 7, branch.color);
		} else {
			int x = d[0] > 0 ? outer[0] + HALF + LABEL_GAP : outer[0] - HALF - LABEL_GAP - font.width(name);
			g.text(font, name, x, outer[1] - font.lineHeight / 2, branch.color);
		}
	}

	// ---- Tooltip ------------------------------------------------------------------

	private static List<Component> tooltip(LocalPlayer player, SkillData data, SkillNode node) {
		List<Component> lines = new ArrayList<>();
		int level = data.level(node);
		lines.add(node.displayName().copy().withColor(node.branch.color & 0xFFFFFF)
				.append(Component.literal("  " + level + "/" + node.maxLevel).withStyle(ChatFormatting.GRAY)));
		for (int l = 1; l <= node.maxLevel; l++) {
			ChatFormatting style = l <= level ? ChatFormatting.WHITE
					: l == level + 1 ? ChatFormatting.YELLOW : ChatFormatting.DARK_GRAY;
			boolean first = true;
			for (Component line : describe(node, l)) {
				MutableComponent prefix = node.maxLevel > 1 && first
						? Component.translatable("screen.jessemod.skill_tree.level", l)
						: Component.literal(node.maxLevel > 1 ? "     " : "");
				lines.add(prefix.append(line).withStyle(style));
				first = false;
			}
		}
		lines.add(Component.empty());
		if (data.isMaxed(node)) {
			lines.add(Component.translatable("screen.jessemod.skill_tree.maxed").withStyle(ChatFormatting.GREEN));
		} else if (!data.prerequisitesMet(node)) {
			lines.add(Component.translatable("screen.jessemod.skill_tree.requires", node.parent().displayName())
					.withStyle(ChatFormatting.RED));
		} else if (data.points() <= 0) {
			lines.add(Component.translatable("screen.jessemod.skill_tree.no_points").withStyle(ChatFormatting.RED));
		} else {
			lines.add(Component.translatable("screen.jessemod.skill_tree.click").withStyle(ChatFormatting.GREEN));
		}
		addMastery(lines, player, data, node);
		if (player.isCreative()) {
			lines.add(Component.translatable("screen.jessemod.skill_tree.creative").withStyle(ChatFormatting.GOLD));
		}
		return lines;
	}

	/** The mastery part of a tooltip: level, what it gives now, and what a click would do. */
	private static void addMastery(List<Component> lines, LocalPlayer player, SkillData data, SkillNode node) {
		int cap = SkillTree.masteryCap(node);
		if (cap <= 0) return;
		int mastery = data.mastery(node);
		boolean open = SkillTree.masteryOpen(player);
		int activeMastery = SkillTree.mastery(player, node);
		List<Component> ranges = describeMasteryRange(node, activeMastery, cap);
		lines.add(Component.empty());
		String heading = !ranges.isEmpty() && activeMastery < cap
				? "screen.jessemod.skill_tree.mastery_range" : "screen.jessemod.skill_tree.mastery";
		lines.add(Component.translatable(heading, mastery, cap).withColor(COLOR_MASTERY & 0xFFFFFF));
		ChatFormatting now = SkillTree.has(player, node) ? ChatFormatting.WHITE : ChatFormatting.DARK_GRAY;
		for (Component line : ranges) lines.add(line.copy().withStyle(now));
		if (!open && mastery == 0) {
			lines.add(Component.translatable("screen.jessemod.skill_tree.mastery_locked").withStyle(ChatFormatting.DARK_GRAY));
			return;
		}
		if (ranges.isEmpty()) {
			for (Component line : describeMastery(node, mastery)) {
				lines.add(Component.translatable("screen.jessemod.skill_tree.mastery_now").append(line)
						.withStyle(open ? ChatFormatting.WHITE : ChatFormatting.DARK_GRAY));
			}
			if (mastery < cap) {
				for (Component line : describeMastery(node, cap)) {
					lines.add(Component.translatable("screen.jessemod.skill_tree.mastery_max").append(line).withStyle(ChatFormatting.DARK_GRAY));
				}
			}
		}
		boolean bulk = ClientPlayNetworking.canSend(ModPayloads.BulkMastery.TYPE);
		if (!open) {
			lines.add(Component.translatable("screen.jessemod.skill_tree.mastery_locked").withStyle(ChatFormatting.RED));
		} else if (mastery >= cap) {
			lines.add(Component.translatable("screen.jessemod.skill_tree.mastery_maxed").withColor(COLOR_MASTERY & 0xFFFFFF));
		} else if (data.masteryPoints() <= 0) {
			lines.add(Component.translatable("screen.jessemod.skill_tree.mastery_no_points").withStyle(ChatFormatting.RED));
		} else if (!data.canUpgrade(node)) {
			String hint = switch (node) {
				case CORE_MASTERY, LAUNCH_MASTERY, WEAPON_ULTIMATE -> "mastery_click_rank";
				case CORE_HEALTH -> "mastery_click_heart";
				case SHIELD -> "mastery_click_durability";
				case EVADE -> "mastery_click_block";
				case DEFENSIVE_MASTERY -> "mastery_click_slam";
				default -> "mastery_click";
			};
			lines.add(Component.translatable("screen.jessemod.skill_tree." + hint, Math.round(SkillTree.SLAM_MASTERY_STEP * 100))
					.withColor(COLOR_MASTERY & 0xFFFFFF));
			if (bulk && data.masteryToSpend(node) > 1) {
				lines.add(Component.translatable("screen.jessemod.skill_tree.mastery_fill", data.masteryToSpend(node)).withStyle(ChatFormatting.GREEN));
			}
		}
		if (mastery > 0) {
			lines.add(Component.translatable("screen.jessemod.skill_tree.mastery_refund").withStyle(ChatFormatting.GRAY));
			if (bulk && mastery > 1) {
				lines.add(Component.translatable("screen.jessemod.skill_tree.mastery_refund_all", mastery).withStyle(ChatFormatting.GRAY));
			}
		}
	}

	/** A level 3 bonus raised by {@code mastery} points, capped at twice its level 3 value. */
	private static float mastered(float[] table, int mastery) {
		float top = table[table.length - 1];
		return Math.min(top + mastery * SkillTree.MASTERY_STEP, 2f * top);
	}

	/** What a mastered skill gives with {@code mastery} points in it (its level 3 line with the raised numbers). */
	private static List<Component> describeMastery(SkillNode node, int mastery) {
		return switch (node) {
			case CORE_SPEED -> desc(node, pct(mastered(SkillTree.SPEED_BONUS, mastery)));
			case CORE_ENERGY -> desc(node, pct(mastered(SkillTree.MAX_ENERGY_BONUS, mastery)));
			case CORE_ENERGY_REGEN -> desc(node, pct(mastered(SkillTree.ENERGY_REGEN_BONUS, mastery)));
			case CORE_HEALTH -> desc(node, SkillTree.HEALTH_BONUS_HEARTS[SkillTree.HEALTH_BONUS_HEARTS.length - 1] + mastery);
			case EVADE -> desc(node, number(SkillTree.EVADE_DISTANCE[SkillTree.EVADE_DISTANCE.length - 1] + mastery),
					number(PowerConfig.EVADE_TAP_DISTANCE));
			case EVADE_MASTERY -> desc(node, pct(mastered(SkillTree.EVADE_COST_DISCOUNT, mastery)),
					pct(mastered(SkillTree.EVADE_AMMO_BACK, mastery)));
			case PROJECTILE_SLOW -> desc(node, pct(Math.min(
					SkillTree.PROJECTILE_SLOW[SkillTree.PROJECTILE_SLOW.length - 1] + mastery * SkillTree.MASTERY_STEP,
					SkillTree.PROJECTILE_SLOW_MAX)));
			case SHIELD -> desc(node, number(SkillTree.SHIELD_DURABILITY[SkillTree.SHIELD_DURABILITY.length - 1] + mastery));
			case DEFENSIVE_MASTERY -> {
				double scale = 1.0 + mastery * SkillTree.SLAM_MASTERY_STEP;
				yield List.of(line(node, 3, preciseNumber(PowerConfig.SLAM_AIM_RANGE * scale), preciseNumber(PowerConfig.SLAM_RADIUS * scale)));
			}
			case WEAPON_AMMO -> desc(node, pct(mastered(SkillTree.MAX_AMMO_BONUS, mastery)));
			case WEAPON_DAMAGE -> desc(node, pct(mastered(SkillTree.WEAPON_DAMAGE_BONUS, mastery)));
			case WEAPON_COOLING -> desc(node, pct(mastered(SkillTree.AMMO_REGEN_BONUS, mastery)));
			case SEIZE -> desc(node, pct(mastered(SkillTree.SEIZE_HEALTH_FRACTION, mastery)));
			case LAUNCH_EFFICIENCY -> desc(node, pct(mastered(SkillTree.LAUNCH_COST_DISCOUNT, mastery)));
			case LAUNCH_PROJECTILES -> desc(node, pct(mastered(SkillTree.PROJECTILE_DAMAGE_BONUS, mastery)));
			case LAUNCH_POWER -> desc(node, pct(mastered(SkillTree.LAUNCH_DAMAGE_BONUS, mastery)));
			default -> List.of();
		};
	}

	/** Compact current-to-maximum values for branch mastery nodes with several scaling effects. */
	private static List<Component> describeMasteryRange(SkillNode node, int rank, int cap) {
		return switch (node) {
			case CORE_MASTERY -> List.of(line(node, 2,
					masteryRange(rank, cap, r -> SkillTree.coreMasteryBonus(SkillTree.MASTERY_MAX_ENERGY_BONUS, r) * 100.0),
					masteryRange(rank, cap, r -> SkillTree.coreMasteryBonus(SkillTree.MASTERY_SPEED_BONUS, r) * 100.0),
					masteryRange(rank, cap, r -> SkillTree.coreMasteryBonus(SkillTree.MASTERY_ENERGY_REGEN_BONUS, r) * 100.0)));
			case LAUNCH_MASTERY -> List.of(
					line(node, 2, masteryRange(rank, cap, r -> SkillTree.launchPickupHealthFraction(r) * 100.0)),
					line(node, 3, masteryRange(rank, cap, r -> SkillTree.launchDoubleHitChance(r) * 100.0)));
			case WEAPON_ULTIMATE -> List.of(
					line(node, 1, masteryRange(rank, cap, r -> SkillTree.gripInitialHitDamageBonus(r) * 100.0)),
					line(node, 6, masteryRange(rank, cap, r -> SkillTree.gripBounceChance(r) * 100.0),
							number(SkillTree.GRIP_BOUNCE_RANGE)),
					line(node, 2, masteryRange(rank, cap, SkillTree::shatterExtraPellets),
							masteryRange(rank, cap, r -> (SkillTree.shatterFireRateMultiplier(r) - 1.0) * 100.0)),
					line(node, 3, masteryRange(rank, cap, r -> SkillTree.spinDamageBonus(r) * 100.0),
							masteryRange(rank, cap, r -> SkillTree.spinAmmoCostMultiplier(r) * 100.0),
							preciseNumber(SkillTree.SPIN_FIRE_RATE_MULTIPLIER)),
					line(node, 4, number(SkillTree.PIERCE_FIRE_COOLDOWN / 20.0), pct(SkillTree.PIERCE_DAMAGE_BONUS)),
					line(node, 7, masteryRange(rank, cap, r -> SkillTree.pierceHeadshotDamageBonus(r) * 100.0),
							masteryRange(rank, cap, r -> SkillTree.pierceRangeDamageMultiplier(r, SkillTree.PIERCE_LONG_RANGE)),
							number(SkillTree.PIERCE_LONG_RANGE)),
					line(node, 5, masteryRange(rank, cap, SkillTree::chargeSpeedMultiplier), number(SkillTree.CHARGE_BLAST_RADIUS_MULTIPLIER),
							masteryRange(rank, cap, r -> SkillTree.chargeDamageBonus(r) * 100.0)));
			default -> List.of();
		};
	}

	private static String masteryRange(int rank, int cap, IntToDoubleFunction value) {
		String current = preciseNumber(value.applyAsDouble(rank), 3);
		String max = preciseNumber(value.applyAsDouble(cap), 3);
		return current.equals(max) ? current : current + "→" + max;
	}

	/** What level {@code level} (1-based) of a node gives, one or more lines. */
	private static List<Component> describe(SkillNode node, int level) {
		int i = level - 1;
		return switch (node) {
			case CORE_SPEED -> desc(node, pct(SkillTree.SPEED_BONUS[i]));
			case CORE_ENERGY -> desc(node, pct(SkillTree.MAX_ENERGY_BONUS[i]));
			case CORE_ENERGY_REGEN -> desc(node, pct(SkillTree.ENERGY_REGEN_BONUS[i]));
			case CORE_HEALTH -> desc(node, SkillTree.HEALTH_BONUS_HEARTS[i]);
			case CORE_MASTERY -> List.of(line(node, 1));
			case EVADE -> desc(node, number(SkillTree.EVADE_DISTANCE[i]),
					number(Math.min(PowerConfig.EVADE_TAP_DISTANCE, SkillTree.EVADE_DISTANCE[i])));
			case EVADE_MASTERY -> desc(node, pct(SkillTree.EVADE_COST_DISCOUNT[i]), pct(SkillTree.EVADE_AMMO_BACK[i]));
			case PROJECTILE_SLOW -> desc(node, pct(SkillTree.PROJECTILE_SLOW[i]));
			case SHIELD -> desc(node, number(SkillTree.SHIELD_DURABILITY[i]));
			case DEFENSIVE_MASTERY -> List.of(line(node, 1), line(node, 2));
			case WEAPON_FORMS -> List.of(line(node, level));
			case WEAPON_AMMO -> desc(node, pct(SkillTree.MAX_AMMO_BONUS[i]));
			case WEAPON_DAMAGE -> desc(node, pct(SkillTree.WEAPON_DAMAGE_BONUS[i]));
			case WEAPON_COOLING -> level >= SkillTree.NO_OVERHEAT_LEVEL
					? List.of(desc(node, pct(SkillTree.AMMO_REGEN_BONUS[i])).getFirst(), line(node, 2))
					: desc(node, pct(SkillTree.AMMO_REGEN_BONUS[i]));
			case WEAPON_ULTIMATE -> List.of();
			case SEIZE -> desc(node, pct(SkillTree.SEIZE_HEALTH_FRACTION[i]));
			case LAUNCH_EFFICIENCY -> desc(node, pct(SkillTree.LAUNCH_COST_DISCOUNT[i]));
			case LAUNCH_PROJECTILES -> desc(node, pct(SkillTree.PROJECTILE_DAMAGE_BONUS[i]));
			case LAUNCH_POWER -> level == 1
					? List.of(desc(node, pct(SkillTree.LAUNCH_DAMAGE_BONUS[i])).getFirst(), line(node, 2))
					: desc(node, pct(SkillTree.LAUNCH_DAMAGE_BONUS[i]));
			case LAUNCH_MASTERY -> List.of(line(node, 1, PowerConfig.LAUNCH_MAX_HELD));
		};
	}

	/** {@code skill.jessemod.<id>.desc} with the level's numbers. */
	private static List<Component> desc(SkillNode node, Object... args) {
		return List.of(Component.translatable("skill.jessemod." + node.getSerializedName() + ".desc", args));
	}

	/** {@code skill.jessemod.<id>.desc.<n>}: one of a node's fixed lines. */
	private static Component line(SkillNode node, int n, Object... args) {
		return Component.translatable("skill.jessemod." + node.getSerializedName() + ".desc." + n, args);
	}

	private static String pct(float fraction) {
		return Integer.toString(Math.round(fraction * 100f));
	}

	private static String number(double value) {
		return value == Math.rint(value) ? Long.toString(Math.round(value)) : String.format(Locale.ROOT, "%.1f", value);
	}

	/** Up to two decimals, trailing zeros dropped (48.96, 4.08, 49.92, 96): for the 2% Ground Slam mastery steps. */
	private static String preciseNumber(double value) {
		return preciseNumber(value, 2);
	}

	private static String preciseNumber(double value, int decimals) {
		return BigDecimal.valueOf(value).setScale(decimals, RoundingMode.HALF_UP).stripTrailingZeros().toPlainString();
	}

	private static int mix(int a, int b, float t) {
		int r = Math.round(((a >> 16) & 0xFF) * (1 - t) + ((b >> 16) & 0xFF) * t);
		int gr = Math.round(((a >> 8) & 0xFF) * (1 - t) + ((b >> 8) & 0xFF) * t);
		int bl = Math.round((a & 0xFF) * (1 - t) + (b & 0xFF) * t);
		return 0xFF000000 | (r << 16) | (gr << 8) | bl;
	}
}
