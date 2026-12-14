package com.jesse.jessemod.client;

import com.jesse.jessemod.ability.ShieldAbility;
import com.jesse.jessemod.client.HudLayout.Box;
import com.jesse.jessemod.client.HudLayout.Part;
import com.jesse.jessemod.client.mixin.BossHealthOverlayAccessor;
import com.jesse.jessemod.item.ServiceWeaponItem;
import com.jesse.jessemod.power.LevitationPhase;
import com.jesse.jessemod.power.PowerConfig;
import com.jesse.jessemod.power.Unlock;
import com.jesse.jessemod.power.Unlocks;
import com.jesse.jessemod.power.WeaponForm;
import com.jesse.jessemod.skill.SkillTree;
import net.minecraft.client.DeltaTracker;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.Font;
import net.minecraft.client.gui.GuiGraphicsExtractor;
import net.minecraft.client.player.LocalPlayer;
import net.minecraft.network.chat.Component;
import net.minecraft.util.Mth;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.player.Inventory;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import org.joml.Matrix3x2fStack;

import java.util.List;

/**
 * The powers HUD.
 * <ul>
 *   <li><b>Ammo:</b> a segmented half-ring hugging the bottom of the crosshair, one
 *       segment per shot a full magazine gives in the current form.
 *       Red while overheated. A thin outer arc shows
 *       Pierce/Charge charge-up.</li>
 *   <li><b>Energy:</b> a boss-bar-style bar across the top-centre half of the screen
 *       (25% each side of centre), placed below any vanilla boss bars.</li>
 *   <li>Levitation time under the energy bar; Launch / Seize prompts under the ring.</li>
 * </ul>
 */
public final class PowerHud {
	private PowerHud() {}

	// ---- Ring geometry (GUI pixels / degrees; 0 deg = right, 90 deg = straight down) ----
	private static final float RING_RADIUS = 16f;   // clear of the 15px crosshair and the attack indicator
	private static final float RING_THICKNESS = 3f;
	private static final float RING_START_DEG = 190f; // left end, a touch above the crosshair
	private static final float RING_END_DEG = -10f;   // right end
	/** Charge arc sits just OUTSIDE the ammo ring, clear of vanilla's attack indicator under the crosshair. */
	private static final float CHARGE_RADIUS = RING_RADIUS + RING_THICKNESS + 1.5f;
	private static final float CHARGE_THICKNESS = 1.5f;
	static final float RING_MIDDLE = RING_RADIUS + RING_THICKNESS / 2;
	static final float CHARGE_MIDDLE = CHARGE_RADIUS + CHARGE_THICKNESS / 2;
	/** Vanilla's crosshair sprite size; it's placed with integer maths we must match. */
	private static final int CROSSHAIR_SIZE = 15;
	/** Vanilla action bar text starts at guiHeight - 72 (backdrop from - 74); keep prompts above it. */
	private static final int ACTION_BAR_TOP_FROM_BOTTOM = 74;
	private static final int LINE = 11;
	/** Arcs are drawn as rotated quads of at most this many degrees. */
	private static final float MAX_QUAD_DEG = 4f;
	/** Gap between ring segments, in GUI pixels. */
	private static final float SEGMENT_GAP_PX = 1.5f;
	/** Above this many shots per magazine the ring is one continuous gauge (segments would be sub-pixel). */
	private static final int MAX_RING_SEGMENTS = 48;
	/** Quads are drawn in quarter-pixel units so the curve stays smooth at any GUI scale. */
	private static final float SUBPIXEL = 4f;

	// ---- Energy bar ----------------------------------------------------------
	private static final int ENERGY_HEIGHT = 5;
	/** Energy between two notches of the energy bar. */
	private static final float ENERGY_NOTCH = 10f;
	/** Vanilla boss bars: first bar at y=12, then every 19 px, stopping at 1/3 of the screen. */
	private static final int BOSS_FIRST_Y = 12;
	private static final int BOSS_SPACING = 19;

	// ---- Colours (ARGB; text needs full alpha) --------------------------------
	private static final int COLOR_ENERGY = 0xFF7FE7FF;
	private static final int COLOR_ENERGY_LOW = 0xFF3C7F8F;
	private static final int COLOR_OVERHEAT = 0xFFFF4040;
	private static final int COLOR_BACK = 0xB0000000;
	private static final int COLOR_NOTCH = 0x70000000;
	private static final int COLOR_LEVITATE = 0xFFC8B8FF;
	private static final int COLOR_CHARGED = 0xFFFFFFFF;

	public static void render(GuiGraphicsExtractor g, DeltaTracker delta) {
		Minecraft mc = Minecraft.getInstance();
		// The editor draws one complete sample layout over the world, including inactive powers.
		if (mc.player == null || mc.player.isSpectator() || mc.gui.screen() instanceof HudEditorScreen) return;
		draw(g, HudLayout.active(), null, delta.getGameTimeDeltaPartialTick(true));
	}

	static void draw(GuiGraphicsExtractor g, HudLayout layout, Part editing, float partialTick) {
		layout.bounds.clear();
		Minecraft mc = Minecraft.getInstance();
		LocalPlayer player = mc.player;
		if (player == null) return;
		boolean preview = editing != null;
		if (editing == Part.GLOW) ShieldClient.drawGlow(g, layout, 110);
		int w = g.guiWidth();
		int h = g.guiHeight();
		// Exactly where vanilla centres its crosshair (integer division first).
		float cx = (w - CROSSHAIR_SIZE) / 2 + CROSSHAIR_SIZE / 2f;
		float cy = (h - CROSSHAIR_SIZE) / 2 + CROSSHAIR_SIZE / 2f;
		boolean main = ServiceWeaponItem.isWeapon(player.getMainHandItem());
		boolean wheel = preview ? editing == Part.WHEEL : ClientFormWheel.isOpen();
		// Show the normal label position when editing Overheat. Editing Parry shows both together.
		float parry = preview ? (editing == Part.OVERHEAT ? 0f : 0.7f) : ClientPowerState.parryFraction(player, partialTick);
		float below = cy + 15;
		if (main || preview) {
			WeaponForm form = preview ? WeaponForm.GRIP : ServiceWeaponItem.getForm(player.getMainHandItem());
			Box ammo = layout.place(Part.AMMO, w, h, cx, cy, 38, 38);
			ammo.push(g);
			drawAmmoRing(g, player, 0, 0, form);
			g.pose().popMatrix();

			Box charge = layout.place(Part.CHARGE, w, h, ammo.x(), ammo.y(), 44, 44);
			charge.push(g);
			if (preview) {
				drawSegmentedArc(g, 0, 0, CHARGE_RADIUS, CHARGE_THICKNESS, 3, i -> i < 2 ? 1 : 0,
						i -> COLOR_CHARGED, dim(COLOR_CHARGED, 0.25f));
			} else {
				drawCharge(g, player, 0, 0, form, partialTick);
			}
			g.pose().popMatrix();
			below = Math.max(below, cy + 4 + Math.max(ammo.height(), charge.height()) / 2);

			if (preview ? editing == Part.OVERHEAT || editing == Part.PARRY : ClientPowerState.overheated) {
				Component text = Component.translatable("hud.jessemod.overheated");
				float gap = parry > 0 ? 22 * layout.scale(Part.PARRY) : CROSSHAIR_SIZE / 2f;
				Box label = layout.place(Part.OVERHEAT, w, h, ammo.x(), ammo.y() - gap - 2 - LINE * layout.scale(Part.OVERHEAT) / 2,
						mc.font.width(text) + 2, LINE);
				label.pushText(g);
				g.centeredText(mc.font, text, 0, 0, COLOR_OVERHEAT);
				g.pose().popMatrix();
			}
		}

		if (parry > 0) {
			Box indicator = layout.place(Part.PARRY, w, h, cx, cy, 42, 42);
			indicator.push(g);
			int color = !preview && ClientPowerState.parryLanded ? 0xFFFFD067 : 0xFF82FFDB;
			// The upper arc closes towards twelve o'clock, clear of the ammo and charge arcs below.
			arc(g, 0, 0, RING_RADIUS, RING_THICKNESS, 198, 342, dim(color, 0.24f));
			arc(g, 0, 0, RING_RADIUS, RING_THICKNESS, 270 - 72 * parry, 270 + 72 * parry, color);
			g.pose().popMatrix();
		}

		Box energy = drawEnergyBar(g, mc, layout, preview);
		drawLevitation(g, mc.font, layout, energy, preview);
		if (wheel && (preview || main || ServiceWeaponItem.isWeapon(player.getOffhandItem()))) {
			WeaponForm form = preview ? WeaponForm.GRIP : ServiceWeaponItem.getForm(main ? player.getMainHandItem() : player.getOffhandItem());
			Box picker = layout.place(Part.WHEEL, w, h, cx, cy, 126, 120);
			picker.push(g);
			drawFormWheel(g, mc.font, player, 0, 0, form);
			g.pose().popMatrix();
		} else {
			drawPrompts(g, mc, layout, cy - 24, below, editing);
		}
		if (preview) ShieldClient.previewShield(g, layout);
	}

	// ---- Form wheel ---------------------------------------------------------------

	private static final float WHEEL_INNER = 30f;
	private static final float WHEEL_THICKNESS = 24f;
	static final float WHEEL_MIDDLE = WHEEL_INNER + WHEEL_THICKNESS / 2;
	private static final float WHEEL_SECTOR_GAP_DEG = 3f;
	private static final int COLOR_WHEEL_LOCKED = 0xC0303030;
	private static final int COLOR_WHEEL_LOCKED_SELECTED = 0xE0505050;

	/**
	 * Radial form picker (hold Switch Form). Five sectors clockwise from the top; the one
	 * the mouse points at lights up in its colour and pops out a little, the current form
	 * gets a white rim, and a dot shows where the mouse is pointing.
	 */
	private static void drawFormWheel(GuiGraphicsExtractor g, Font font, LocalPlayer player, float cx, float cy, WeaponForm current) {
		WeaponForm[] forms = WeaponForm.values();
		float sector = 360f / forms.length;
		WeaponForm selected = ClientFormWheel.selected();
		for (WeaponForm form : forms) {
			float mid = ClientFormWheel.sectorCenterDeg(form);
			float from = mid - sector / 2f + WHEEL_SECTOR_GAP_DEG;
			float to = mid + sector / 2f - WHEEL_SECTOR_GAP_DEG;
			boolean isSelected = form == selected;
			boolean locked = !Unlocks.hasForm(player, form);
			float inner = isSelected ? WHEEL_INNER + 2f : WHEEL_INNER;
			// Locked forms stay grey (a bit lighter when pointed at) and never light up in their colour.
			int fill = locked ? (isSelected ? COLOR_WHEEL_LOCKED_SELECTED : COLOR_WHEEL_LOCKED)
					: isSelected ? form.color : dim(form.color, 0.3f);
			arc(g, cx, cy, inner, WHEEL_THICKNESS, from, to, fill);
			if (form == current) {
				arc(g, cx, cy, inner + WHEEL_THICKNESS + 1f, 1.5f, from, to, 0xFFFFFFFF);
			}
			// Label in the middle of the sector.
			float labelR = inner + WHEEL_THICKNESS / 2f;
			float rad = mid * Mth.DEG_TO_RAD;
			int lx = Math.round(cx + Mth.cos(rad) * labelR);
			int ly = Math.round(cy + Mth.sin(rad) * labelR) - 4;
			int labelColor = locked ? 0xFF808080 : isSelected ? 0xFF000000 | 0x101010 : 0xFFE0E0E0;
			g.centeredText(font, form.displayName(), lx, ly, labelColor);
		}
		// Pointer dot, inside the wheel's hole.
		double px = ClientFormWheel.cursorX();
		double py = ClientFormWheel.cursorY();
		double len = Math.sqrt(px * px + py * py);
		if (len > 0.5) {
			double reach = Math.min(len, WHEEL_INNER - 6);
			int dx = Math.round(cx + (float) (px / len * reach));
			int dy = Math.round(cy + (float) (py / len * reach));
			int dot = selected == null ? 0xFFFFFFFF : Unlocks.hasForm(player, selected) ? selected.color : 0xFF808080;
			g.fill(dx - 1, dy - 1, dx + 2, dy + 2, dot);
		}
	}

	// ---- Ammo ring -----------------------------------------------------------

	private static void drawAmmoRing(GuiGraphicsExtractor g, LocalPlayer player, float cx, float cy, WeaponForm form) {
		int segments = ServiceWeaponItem.shotsPerFullAmmo(player, form);
		float ammo = ClientPowerState.ammo;
		float fullness = Mth.clamp(ammo / SkillTree.maxAmmo(player), 0f, 1f);
		if (ClientPowerState.overheated) {
			// Can't fire: show the forced refill as a smooth red sweep.
			float refill = fullness * segments;
			drawSegmentedArc(g, cx, cy, RING_RADIUS, RING_THICKNESS, segments, i -> Mth.clamp(refill - i, 0f, 1f),
					i -> COLOR_OVERHEAT, dim(COLOR_OVERHEAT, 0.25f));
			return;
		}
		if (segments > MAX_RING_SEGMENTS) {
			// Too many shots to tell apart (Spin's ultimate): one continuous gauge instead.
			drawSegmentedArc(g, cx, cy, RING_RADIUS, RING_THICKNESS, 1, i -> fullness,
					i -> form.color, dim(form.color, 0.25f));
			return;
		}
		// Lit segments = exactly the shots the server will allow; the next segment shows,
		// dimmed, how close regeneration is to giving another shot.
		int shots = ServiceWeaponItem.shotsAvailable(player, form, ammo, false);
		float cost = SkillTree.ammoCost(player, form);
		boolean overheats = SkillTree.overheats(player);
		// Overheating: the last shot fires with any ammo left, so segment k fills over the k-th cost.
		// Without it a shot needs its full cost, so the next segment fills toward the next full cost.
		float next = overheats
				? (shots == 0 ? 0f : Mth.clamp((ammo - (shots - 1) * cost) / cost, 0f, 1f))
				: Mth.clamp((ammo - shots * cost) / cost, 0f, 1f);
		int partial = dim(form.color, 0.55f);
		drawSegmentedArc(g, cx, cy, RING_RADIUS, RING_THICKNESS, segments,
				i -> i < shots ? 1f : (i == shots ? next : 0f),
				i -> i < shots ? form.color : partial, dim(form.color, 0.25f));
	}

	/**
	 * Charge arc outside the ammo ring while charging Pierce (one stage) or Charge (one
	 * per round). A stage only turns white if the server would really fire it now.
	 */
	private static void drawCharge(GuiGraphicsExtractor g, LocalPlayer player, float cx, float cy, WeaponForm form, float partialTick) {
		int stages = ServiceWeaponItem.chargeStages(player, form);
		if (stages == 0 || !ClientWeaponController.isTriggerHeld() || ClientWeaponController.pressForm() != form) return;
		// Partial tick for smoothness, but never reaching a threshold before the real tick does.
		float held = ClientWeaponController.triggerTicks() + Mth.clamp(partialTick, 0f, 0.999f);
		int shots = ServiceWeaponItem.shotsAvailable(player, form, ClientPowerState.ammo, ClientPowerState.overheated);
		int honoured = form == WeaponForm.CHARGE ? Math.min(stages, shots) : Math.min(1, shots);
		drawSegmentedArc(g, cx, cy, CHARGE_RADIUS, CHARGE_THICKNESS, stages,
				i -> ServiceWeaponItem.chargeStageFill(player, form, i, held),
				i -> i >= honoured ? dim(COLOR_OVERHEAT, 0.6f)
						: ServiceWeaponItem.chargeStageFill(player, form, i, held) >= 1f ? COLOR_CHARGED : form.color,
				dim(form.color, 0.25f));
	}

	/** Opaque colour: {@code amount} of {@code color} over a dark base, so it reads on light and dark scenes. */
	private static int dim(int color, float amount) {
		int base = 0x16181C;
		int r = Math.round(((color >> 16) & 0xFF) * amount + ((base >> 16) & 0xFF) * (1 - amount));
		int gr = Math.round(((color >> 8) & 0xFF) * amount + ((base >> 8) & 0xFF) * (1 - amount));
		int b = Math.round((color & 0xFF) * amount + (base & 0xFF) * (1 - amount));
		return 0xFF000000 | (r << 16) | (gr << 8) | b;
	}

	private interface SegmentFloat {
		float get(int index);
	}

	private interface SegmentColor {
		int get(int index);
	}

	/**
	 * Draw {@code count} segments along the ring's sweep (left end to right end). Each
	 * gets an empty background, then is lit from its left edge by {@code fill(i)}.
	 */
	private static void drawSegmentedArc(GuiGraphicsExtractor g, float cx, float cy, float radius, float thickness,
										 int count, SegmentFloat fill, SegmentColor color, int emptyColor) {
		float sweep = RING_END_DEG - RING_START_DEG; // negative: left -> bottom -> right
		float perSegment = sweep / count;
		// A visible ~1.5 px gap measured at the INNER edge (the narrowest), capped so tiny
		// Spin segments keep most of their width.
		float gapDeg = SEGMENT_GAP_PX / radius * Mth.RAD_TO_DEG;
		float gap = Math.min(gapDeg, Math.abs(perSegment) * 0.45f) * Math.signum(perSegment);
		for (int i = 0; i < count; i++) {
			float from = RING_START_DEG + perSegment * i + gap / 2f;
			float to = RING_START_DEG + perSegment * (i + 1) - gap / 2f;
			arc(g, cx, cy, radius, thickness, from, to, emptyColor);
			float f = fill.get(i);
			if (f > 0.001f) {
				arc(g, cx, cy, radius, thickness, from, from + (to - from) * f, color.get(i));
			}
		}
	}

	/** An arc band from {@code fromDeg} to {@code toDeg}, built from small rotated quads. */
	private static void arc(GuiGraphicsExtractor g, float cx, float cy, float radius, float thickness,
							float fromDeg, float toDeg, int color) {
		float span = toDeg - fromDeg;
		int steps = Math.max(1, (int) Math.ceil(Math.abs(span) / MAX_QUAD_DEG));
		float step = span / steps;
		float sinHalf = Mth.sin(Math.abs(step) / 2f * Mth.DEG_TO_RAD);
		// Seams BETWEEN quads of this arc: outer-edge chord plus overlap, so rotated neighbours
		// never leave a hairline gap after rasterization.
		int seam = Math.max(1, Math.round(((radius + thickness) * sinHalf + 0.5f) * SUBPIXEL));
		// The arc's two END sides: inner-edge chord, rounded down, so a rectangle's corners never
		// reach past the arc's angular boundary into the gap between segments.
		int end = Math.max(1, (int) Math.floor(radius * sinHalf * SUBPIXEL));
		int inner = Math.round(radius * SUBPIXEL);
		int outer = Math.round((radius + thickness) * SUBPIXEL);
		// In each quad's rotated frame, +y points toward increasing angle.
		boolean fromIsPlusY = step < 0;
		Matrix3x2fStack pose = g.pose();
		for (int i = 0; i < steps; i++) {
			int fromSide = i == 0 ? end : seam;
			int toSide = i == steps - 1 ? end : seam;
			int plusY = fromIsPlusY ? fromSide : toSide;
			int minusY = fromIsPlusY ? toSide : fromSide;
			float mid = (fromDeg + step * (i + 0.5f)) * Mth.DEG_TO_RAD;
			pose.pushMatrix();
			pose.translate(cx, cy);
			pose.rotate(mid);
			pose.scale(1f / SUBPIXEL);
			g.fill(inner, -minusY, outer, plusY, color);
			pose.popMatrix();
		}
	}

	// ---- Energy (top, boss-bar style) -------------------------------------------

	private static Box drawEnergyBar(GuiGraphicsExtractor g, Minecraft mc, HudLayout layout, boolean preview) {
		int w = g.guiWidth(), h = g.guiHeight();
		int width = HudLayout.energyWidth(w) - 2;
		float center = topBelowBossBars(mc, h) - 1 + (ENERGY_HEIGHT + 2) * layout.scale(Part.ENERGY) / 2;
		Box box = layout.place(Part.ENERGY, w, h, w / 2f, center, width + 2, ENERGY_HEIGHT + 2);
		box.push(g);
		g.pose().translate(-width / 2f, -ENERGY_HEIGHT / 2f);
		float max = SkillTree.maxEnergy(mc.player);
		float energy = preview ? 0.75f : Mth.clamp(ClientPowerState.energy / max, 0f, 1f);
		int color = preview || ClientPowerState.energy >= SkillTree.evadeCost(mc.player) ? COLOR_ENERGY : COLOR_ENERGY_LOW;

		g.fill(-1, -1, width + 1, ENERGY_HEIGHT + 1, COLOR_BACK);
		g.fill(0, 0, Math.round(width * energy), ENERGY_HEIGHT, color);
		// A notch every 10 energy (like vanilla's notched boss bars) to make costs readable;
		// a bigger pool from the skill tree just gets more of them.
		for (int k = 1; k * ENERGY_NOTCH < max - 0.01f; k++) {
			int nx = Math.round(width * (k * ENERGY_NOTCH / max));
			g.fill(nx, 0, nx + 1, ENERGY_HEIGHT, COLOR_NOTCH);
		}
		g.pose().popMatrix();
		return box;
	}

	/** Top of the energy bar: near the top edge, or just below the last visible vanilla boss bar. */
	private static int topBelowBossBars(Minecraft mc, int h) {
		int bosses = ((BossHealthOverlayAccessor) mc.gui.hud.getBossOverlay()).jessemod$getEvents().size();
		if (bosses == 0) return 5;
		// Same loop vanilla uses, so we count only the bars it actually draws.
		int y = BOSS_FIRST_Y;
		int visible = 0;
		while (visible < bosses) {
			visible++;
			y += BOSS_SPACING;
			if (y >= h / 3) break;
		}
		return BOSS_FIRST_Y + BOSS_SPACING * (visible - 1) + ENERGY_HEIGHT + 5;
	}

	// ---- Levitation -------------------------------------------------------------

	private static void drawLevitation(GuiGraphicsExtractor g, Font font, HudLayout layout, Box energy, boolean preview) {
		LevitationPhase phase = ClientLevitation.phase();
		boolean timer = preview || phase == LevitationPhase.RISING || phase == LevitationPhase.HOVER;
		if (!timer && phase != LevitationPhase.DESCEND) return;
		float left = preview ? 0.72f : ClientLevitation.hoverRemaining();
		Component text;
		if (timer) {
			String seconds = String.format("%.1fs", left * PowerConfig.LEVITATE_HOVER_TICKS / 20f);
			text = Component.translatable("hud.jessemod.levitate", seconds);
		} else {
			String key = ClientLevitation.isNormalFall() ? "hud.jessemod.levitate_falling" : "hud.jessemod.levitate_descending";
			text = Component.translatable(key, Minecraft.getInstance().options.keyJump.getTranslatedKeyMessage());
		}
		int half = g.guiWidth() / 8;
		float scale = layout.scale(Part.LEVITATION);
		Box box = layout.place(Part.LEVITATION, g.guiWidth(), g.guiHeight(), energy.x(), energy.bottom() + 2 + 8 * scale,
				Math.max(2 * half, font.width(text)) + 2, 16);
		box.push(g);
		if (timer) {
			g.fill(-half - 1, -8, half + 1, -4, COLOR_BACK);
			g.fill(-half, -7, -half + Math.round(2 * half * left), -5, COLOR_LEVITATE);
		}
		g.centeredText(font, text, 0, timer ? -2 : -6, COLOR_LEVITATE);
		g.pose().popMatrix();
	}

	// ---- Prompts ----------------------------------------------------------------

	private record Prompt(Component text, int color) {}

	private static final Part[] ABOVE_RING = {Part.PARRY, Part.OVERHEAT, Part.LEVITATION, Part.ENERGY};

	/** Find the nearest full-height gap above the reticle, or the largest gap if space is tight. */
	private record Gap(float top, float bottom) {
		float height() { return bottom - top; }
	}

	private static Gap promptGap(HudLayout layout, float centre, float halfWidth, float bottom, float needed) {
		Gap best = new Gap(0, 0);
		while (bottom > 0) {
			Box obstacle = null;
			for (Part part : ABOVE_RING) {
				Box box = layout.bounds.get(part);
				if (box == null || box.top() - 2 >= bottom || Math.abs(box.x() - centre) >= box.width() / 2 + halfWidth + 2) continue;
				if (obstacle == null || box.bottom() > obstacle.bottom()) obstacle = box;
			}
			Gap gap = new Gap(obstacle == null ? 0 : obstacle.bottom() + 2, bottom);
			if (gap.height() >= needed) return gap;
			if (gap.height() > best.height()) best = gap;
			if (obstacle == null) break;
			bottom = obstacle.top() - 2;
		}
		return best;
	}

	private static void drawPrompts(GuiGraphicsExtractor g, Minecraft mc, HudLayout layout, float above, float below, Part editing) {
		boolean preview = editing != null;
		int slot = preview ? 4 : ClientAbilityController.inventoryLaunchSlot();
		// The slot is chosen once per tick, but the server can empty it between frames.
		ItemStack stack;
		List<Prompt> launch;
		if (preview) {
			// While adding an inventory item, the only other Launch prompt is Cancel.
			boolean throwing = editing == Part.LAUNCH || editing == Part.PARRY || editing == Part.OVERHEAT;
			stack = throwing ? ItemStack.EMPTY : new ItemStack(Items.COBBLESTONE, 32);
			Prompt cancel = new Prompt(cancelHint(), 0xFFB0B0B0);
			launch = throwing ? List.of(new Prompt(Component.translatable("hud.jessemod.launch",
					ModKeyMappings.LAUNCH.getTranslatedKeyMessage(), 2), 0xFFFFB070), cancel) : List.of(cancel);
		} else {
			stack = slot < 0 ? ItemStack.EMPTY : mc.player.getInventory().getItem(slot);
			launch = launchPrompts();
		}
		LivingEntity target = ClientAbilityController.seizeCandidate();
		if (stack.isEmpty() && launch.isEmpty() && !preview && target == null) return;

		// Measure once, using the actual translated labels, keys and item name. Only automatic
		// widgets reserve space, including their full width on either side of the crosshair.
		var groups = new java.util.ArrayList<PromptGroup>(3);
		if (!stack.isEmpty()) {
			Component source = slot == Inventory.SLOT_OFFHAND ? Component.translatable("hud.jessemod.offhand")
					: Component.translatable("hud.jessemod.hotbar", slot + 1);
			Component label = Component.translatable("hud.jessemod.inventory", ModKeyMappings.LAUNCH.getTranslatedKeyMessage(),
					stack.getHoverName(), stack.getCount(), source);
			groups.add(new PromptGroup(Part.INVENTORY, List.of(new Prompt(label, 0xFFFFE0B8)), stack, (mc.font.width(label) + 27) / 2, 20));
		}
		if (!launch.isEmpty()) groups.add(PromptGroup.text(mc.font, Part.LAUNCH, launch));
		if (preview || target != null) {
			Component name = preview ? Component.translatable("entity.minecraft.zombie") : target.getDisplayName();
			Component text = Component.translatable("hud.jessemod.seize", ModKeyMappings.SEIZE.getTranslatedKeyMessage(), name);
			groups.add(PromptGroup.text(mc.font, Part.SEIZE, List.of(new Prompt(text, COLOR_ENERGY))));
		}

		float height = 0, halfWidth = 0;
		for (PromptGroup group : groups) {
			if (!layout.get(group.part).automatic()) continue;
			height += group.spacing(layout);
			halfWidth = Math.max(halfWidth, group.halfWidth * layout.scale(group.part));
		}
		float y = Math.min(below, g.guiHeight() - ACTION_BAR_TOP_FROM_BOTTOM - height);
		float fit = 1f;
		if (height > 0 && y < below - LINE) {
			Gap gap = promptGap(layout, g.guiWidth() / 2, halfWidth, above, height);
			if (gap.height() > 0) {
				fit = Math.min(1f, gap.height() / height);
				y = gap.bottom() - height * fit;
			}
		}
		for (PromptGroup group : groups) {
			group.draw(g, mc.font, layout, y, preview, fit);
			if (layout.get(group.part).automatic()) y += group.spacing(layout) * fit;
		}
	}

	private record PromptGroup(Part part, List<Prompt> lines, ItemStack icon, int halfWidth, int height) {
		static PromptGroup text(Font font, Part part, List<Prompt> lines) {
			int width = 0;
			for (Prompt line : lines) width = Math.max(width, font.width(line.text));
			return new PromptGroup(part, lines, ItemStack.EMPTY, width / 2 + 3, LINE * lines.size());
		}

		float spacing(HudLayout layout) {
			return height * layout.scale(part) + (part == Part.INVENTORY ? 2 : 0);
		}

		void draw(GuiGraphicsExtractor g, Font font, HudLayout layout, float y, boolean preview, float fit) {
			Box box = layout.prompt(part, g.guiWidth(), g.guiHeight(), y, halfWidth * 2, height, fit);
			box.pushText(g);
			if (part == Part.INVENTORY) {
				g.fill(-halfWidth, 0, halfWidth, height, COLOR_BACK);
				g.fill(-halfWidth, 0, 1 - halfWidth, height, 0xFFFFB070);
				g.item(icon, 3 - halfWidth, 2);
				g.text(font, lines.getFirst().text, 22 - halfWidth, 6, lines.getFirst().color);
			} else {
				if (preview) g.fill(-halfWidth, 0, halfWidth, height, 0xE010151D);
				int row = 0;
				for (Prompt line : lines) {
					g.centeredText(font, line.text, 0, row, line.color);
					row += LINE;
				}
			}
			g.pose().popMatrix();
		}
	}

	private static Component cancelHint() {
		return Component.translatable("hud.jessemod.launch_cancel", ModKeyMappings.CANCEL_LAUNCH.getTranslatedKeyMessage());
	}

	private static List<Prompt> launchPrompts() {
		if (ClientAbilityController.inventoryMode()) {
			return ClientPowerState.isHoldingBlock() ? List.of(new Prompt(cancelHint(), 0xFFB0B0B0)) : List.of();
		}
		if (ClientPowerState.isHoldingBlock()) {
			int held = ClientPowerState.heldCount;
			var targets = ClientAbilityController.glowTargets();
			Component key = ModKeyMappings.LAUNCH.getTranslatedKeyMessage();
			Component text;
			if (ShieldAbility.restricts(Minecraft.getInstance().player)) {
				text = Component.translatable("hud.jessemod.launch_shielded", ModKeyMappings.SHIELD.getTranslatedKeyMessage());
			} else if (targets.isEmpty()) {
				text = Component.translatable("hud.jessemod.launch", key, held);
			} else if (targets.size() == 1) {
				text = Component.translatable("hud.jessemod.launch_at", key, held, targets.getFirst().getDisplayName());
			} else {
				text = Component.translatable("hud.jessemod.launch_at_many", key, held, targets.size());
			}
			Component cancel = cancelHint();
			Component hint = held < Unlocks.maxHeld(Minecraft.getInstance().player) && (ClientAbilityController.highlightedBlock() != null
					|| ClientAbilityController.highlightedMob() != null || ClientAbilityController.highlightedProjectile() != null)
					? Component.translatable("hud.jessemod.launch_add").append("   ").append(cancel)
					: cancel;
			return List.of(new Prompt(text, 0xFFFFB070), new Prompt(hint, 0xFFB0B0B0));
		}
		var entity = ClientAbilityController.highlightedProjectile();
		if (entity == null) entity = ClientAbilityController.highlightedMob();
		return entity == null ? List.of() : List.of(new Prompt(Component.translatable("hud.jessemod.launch_pick_body",
				ModKeyMappings.LAUNCH.getTranslatedKeyMessage(), entity.getDisplayName()), 0xFFFFB070));
	}
}
