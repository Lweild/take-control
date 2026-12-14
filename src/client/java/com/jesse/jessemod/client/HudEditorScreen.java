package com.jesse.jessemod.client;

import com.jesse.jessemod.client.HudLayout.Box;
import com.jesse.jessemod.client.HudLayout.Part;
import com.jesse.jessemod.client.HudLayout.Placement;
import net.minecraft.client.gui.GuiGraphicsExtractor;
import net.minecraft.client.gui.components.Button;
import net.minecraft.client.gui.components.Tooltip;
import net.minecraft.client.gui.screens.Screen;
import net.minecraft.client.input.CharacterEvent;
import net.minecraft.client.input.KeyEvent;
import net.minecraft.client.input.MouseButtonEvent;
import net.minecraft.network.chat.Component;
import org.lwjgl.glfw.GLFW;

import java.util.ArrayList;
import java.util.List;

/** Edits a local draft with the same renderer, GUI coordinates and hit boxes as the in-game HUD. */
public final class HudEditorScreen extends Screen {
	private static final int ACCENT = 0xFF85EEFF;
	private static final int PANEL = 0xE010151D;
	private static final double DRAG_THRESHOLD = 2.0; // GUI pixels from the original press
	private final Screen parent;
	private HudLayout draft = HudLayout.active().copy();
	private final List<Button> toolbar = new ArrayList<>();
	private Part selected = Part.ENERGY;
	private MouseButtonEvent press;
	private boolean dragging;
	private double grabX, grabY;
	private boolean saveFailed;

	public HudEditorScreen(Screen parent) {
		super(message("edit"));
		this.parent = parent;
	}

	HudLayout previewLayout() {
		return draft;
	}

	private static Component message(String key) {
		return Component.translatable("screen.jessemod.hud." + key);
	}

	@Override
	protected void init() {
		press = null;
		dragging = false;
		draft.bounds.clear(); // No hit testing or nudging with the previous viewport's geometry.
		toolbar.clear();
		button(0, 16, Component.literal("<"), "previous", () -> cycle(-1));
		button(118, 16, Component.literal(">"), "next", () -> cycle(1));
		button(138, 16, Component.literal("-"), "smaller", () -> resizePart(-5));
		button(156, 16, Component.literal("+"), "larger", () -> resizePart(5));
		button(176, 40, message("reset"), "reset.tooltip", () -> draft.reset(selected));
		button(218, 56, message("all"), "all.tooltip", () -> draft = new HudLayout());
		button(278, 36, message("save"), "save.tooltip", this::save);
	}

	private void button(int x, int w, Component text, String hint, Runnable action) {
		toolbar.add(addRenderableWidget(Button.builder(text, b -> action.run())
				.bounds((width - 314) / 2 + x, height - 21, w, 18)
				.tooltip(Tooltip.create(message(hint))).build()));
	}

	private void save() {
		if (draft.save()) onClose();
		else saveFailed = true;
	}

	@Override
	public void onClose() {
		minecraft.gui.setScreen(parent);
	}

	private void cycle(int direction) {
		Part[] parts = Part.values();
		selected = parts[Math.floorMod(selected.ordinal() + direction, parts.length)];
		press = null;
		dragging = false;
	}

	private void resizePart(int step) {
		Placement p = draft.get(selected);
		draft.set(selected, p.withScale(p.percent() + step));
	}

	private void move(double x, double y) {
		Box box = draft.bounds.get(selected);
		if (box == null || width <= 0 || height <= 0) return;
		// Store the visible centre, so moving back from an edge takes effect on the first pixel.
		float halfW = Math.min(width, box.width()) / 2;
		float halfH = Math.min(height, box.height()) / 2;
		float cx = Math.clamp((float) x, halfW, width - halfW);
		float cy = Math.clamp((float) y, halfH, height - halfH);
		if (Math.round(cx) == Math.round(box.x()) && Math.round(cy) == Math.round(box.y())) return;
		draft.set(selected, new Placement(cx / width, cy / height, draft.get(selected).percent(),
				width, height, box.width(), box.height()));
	}

	private Part at(double x, double y) {
		// The three arcs normally share a centre. Pick the closest painted band, not its whole square.
		Part hit = null;
		double closest = Double.MAX_VALUE;
		float smallest = Float.MAX_VALUE;
		for (var entry : draft.bounds.entrySet()) {
			Part part = entry.getKey();
			Box box = entry.getValue();
			if (part == Part.GLOW || !box.contains(x, y)) continue;
			double dx = x - box.x(), dy = y - box.y();
			if (part == Part.PARRY && dy >= 0) continue;
			if ((part == Part.AMMO || part == Part.CHARGE) && dy < -4 * box.scale()) continue;
			double distance = switch (part) {
				case PARRY, AMMO -> Math.abs(Math.hypot(dx, dy) - PowerHud.RING_MIDDLE * box.scale());
				case CHARGE -> Math.abs(Math.hypot(dx, dy) - PowerHud.CHARGE_MIDDLE * box.scale());
				case WHEEL -> Math.abs(Math.hypot(dx, dy) - PowerHud.WHEEL_MIDDLE * box.scale());
				default -> Math.max(0, Math.max(Math.abs(dx) - box.width() / 2, Math.abs(dy) - box.height() / 2));
			};
			float area = box.width() * box.height();
			if (distance < closest || (distance == closest && (area < smallest || (area == smallest && part == selected)))) {
				hit = part;
				closest = distance;
				smallest = area;
			}
		}
		if (hit != null) return hit;
		Box glow = draft.bounds.get(Part.GLOW);
		return glow != null && glow.contains(x, y) ? Part.GLOW : null;
	}

	@Override
	public boolean mouseClicked(MouseButtonEvent event, boolean doubleClick) {
		if (super.mouseClicked(event, doubleClick)) return true;
		if (event.button() != GLFW.GLFW_MOUSE_BUTTON_LEFT) return false;
		Part hit = at(event.x(), event.y());
		if (hit == null) return false;
		selected = hit;
		Box box = draft.bounds.get(hit);
		grabX = event.x() - box.x();
		grabY = event.y() - box.y();
		press = event;
		dragging = false;
		return true;
	}

	@Override
	public boolean mouseDragged(MouseButtonEvent event, double dx, double dy) {
		if (press == null || event.button() != press.button()) return super.mouseDragged(event, dx, dy);
		if (!dragging && Math.hypot(event.x() - press.x(), event.y() - press.y()) < DRAG_THRESHOLD) return true;
		dragging = true;
		move(event.x() - grabX, event.y() - grabY);
		return true;
	}

	@Override
	public boolean mouseReleased(MouseButtonEvent event) {
		if (press == null || event.button() != press.button()) return super.mouseReleased(event);
		press = null;
		dragging = false;
		return true;
	}

	@Override
	public boolean mouseScrolled(double x, double y, double horizontal, double vertical) {
		if (vertical == 0) return false;
		resizePart(vertical > 0 ? 5 : -5);
		return true;
	}

	@Override
	public boolean keyPressed(KeyEvent event) {
		Box box = draft.bounds.get(selected);
		if (box != null && (event.isLeft() || event.isRight() || event.isUp() || event.isDown())) {
			int step = event.hasShiftDown() ? 10 : 1;
			move(box.x() + (event.isLeft() ? -step : event.isRight() ? step : 0),
					box.y() + (event.isUp() ? -step : event.isDown() ? step : 0));
			return true;
		}
		return super.keyPressed(event);
	}

	@Override
	public boolean charTyped(CharacterEvent event) {
		// Use the printed character, including AltGr and keypad input. Handling both events would double-step.
		switch (event.codepoint()) {
			case '[' -> cycle(-1);
			case ']' -> cycle(1);
			case '-' -> resizePart(-5);
			case '=', '+' -> resizePart(5);
			default -> { return super.charTyped(event); }
		}
		return true;
	}

	@Override
	public void extractBackground(GuiGraphicsExtractor g, int mouseX, int mouseY, float partialTick) {
		// Leave vanilla HUD elements visible to align against.
		g.fill(0, 0, width, height, 0x60000000);
	}

	@Override
	public void extractRenderState(GuiGraphicsExtractor g, int mouseX, int mouseY, float partialTick) {
		PowerHud.draw(g, draft, selected, partialTick);
		Box box = draft.bounds.get(selected);
		if (box == null) return;
		g.nextStratum();
		Part hover = at(mouseX, mouseY);
		if (!dragging && hover != null && hover != selected) outline(g, hover, 0xAAFFFFFF);
		outline(g, selected, ACCENT);
		if (dragging) {
			g.fill(width / 2, 0, width / 2 + 1, height, 0x5085EEFF);
			g.fill(0, height / 2, width, height / 2 + 1, 0x5085EEFF);
			return;
		}

		// Move the toolbar out of the way when selecting a widget against the bottom edge.
		int y = box.bottom() > height - 23 && box.top() > 23 ? 3 : height - 21;
		for (Button b : toolbar) b.setY(y);
		int x = (width - 314) / 2;
		g.fill(x - 3, y - 3, x + 317, y + 21, PANEL);
		Component caption = Component.translatable("screen.jessemod.hud.selected", selected.label(), draft.get(selected).percent());
		g.centeredText(font, caption, x + 67, y + 5, ACCENT);
		drawHelp(g);
		if (saveFailed) g.centeredText(font, message("error"), width / 2, height / 2, 0xFFFF7070);
		super.extractRenderState(g, mouseX, mouseY, partialTick);
	}

	private void drawHelp(GuiGraphicsExtractor g) {
		if (selected == Part.GLOW && draft.get(selected).percent() == 100) {
			g.centeredText(font, message("shrink"), width / 2, 40, ACCENT);
			return;
		}
		// Move the help into free space, or hide it on a crowded layout.
		for (int y : new int[] {38, 80, height - 79}) {
			for (int x : new int[] {4, width - 115}) {
				boolean clear = true;
				for (var entry : draft.bounds.entrySet()) {
					if (entry.getKey() == Part.GLOW) continue;
					Box box = entry.getValue();
					if (box.left() < x + 113 && box.left() + box.width() > x - 2
							&& box.top() < y + 48 && box.bottom() > y - 6) {
						clear = false;
						break;
					}
				}
				if (!clear) continue;
				g.fill(x, y - 4, x + 111, y + 46, PANEL);
				g.text(font, message(draft.get(selected).automatic() ? "auto" : "manual"), x + 4, y, ACCENT);
				g.text(font, message("move"), x + 4, y + 13, 0xFFFFFFFF);
				g.text(font, message("scale"), x + 4, y + 24, 0xFFFFFFFF);
				g.text(font, message("cancel"), x + 4, y + 35, 0xFFB0B8C0);
				return;
			}
		}
	}

	private void outline(GuiGraphicsExtractor g, Part part, int color) {
		Box box = draft.bounds.get(part);
		if (part == Part.GLOW) {
			g.outline(Math.round(box.left()), Math.round(box.top()), Math.round(box.width()), Math.round(box.height()), color);
			return;
		}
		float top = part == Part.AMMO || part == Part.CHARGE ? box.y() - 4 * box.scale() : box.top();
		float bottom = part == Part.PARRY ? box.y() - 4 * box.scale() : box.bottom();
		g.outline(Math.round(box.left()) - 2, Math.round(top) - 2, Math.round(box.width()) + 4,
				Math.round(bottom - top) + 4, color);
	}
}
