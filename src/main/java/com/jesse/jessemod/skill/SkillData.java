package com.jesse.jessemod.skill;

import com.mojang.serialization.Codec;
import com.mojang.serialization.codecs.RecordCodecBuilder;
import io.netty.buffer.ByteBuf;
import net.minecraft.network.codec.ByteBufCodecs;
import net.minecraft.network.codec.StreamCodec;

import java.util.Arrays;
import java.util.LinkedHashMap;
import java.util.Map;

/**
 * One player's skill tree: the level of every node plus the ability points not spent yet.
 * Immutable; every change makes a new copy (it lives in a synced attachment, which must be
 * set again to sync). Spent + unspent points never exceed {@link SkillNode#TOTAL_LEVELS}.
 */
public final class SkillData {
	public static final SkillData EMPTY = new SkillData(new byte[SkillNode.values().length], 0);

	/** Saved form: node ids to levels, so reordering the enum never scrambles saves; unknown ids are dropped. */
	public static final Codec<SkillData> CODEC = RecordCodecBuilder.create(i -> i.group(
			Codec.unboundedMap(Codec.STRING, Codec.INT).optionalFieldOf("levels", Map.of()).forGetter(SkillData::levelsById),
			Codec.INT.optionalFieldOf("points", 0).forGetter(SkillData::points)
	).apply(i, SkillData::fromSaved));

	/** Network form: levels by ordinal (client and server run the same mod version). */
	public static final StreamCodec<ByteBuf, SkillData> STREAM_CODEC = StreamCodec.composite(
			ByteBufCodecs.BYTE_ARRAY, data -> data.levels.clone(),
			ByteBufCodecs.VAR_INT, SkillData::points,
			SkillData::new);

	/** Level of each node, indexed by {@link SkillNode#ordinal()}. Never modified after construction. */
	private final byte[] levels;
	private final int points;

	private SkillData(byte[] levels, int points) {
		byte[] fixed = new byte[SkillNode.values().length];
		int spent = 0;
		for (SkillNode node : SkillNode.values()) {
			int level = node.ordinal() < levels.length ? levels[node.ordinal()] : 0;
			fixed[node.ordinal()] = (byte) Math.clamp(level, 0, node.maxLevel);
			spent += fixed[node.ordinal()];
		}
		this.levels = fixed;
		this.points = Math.clamp(points, 0, SkillNode.TOTAL_LEVELS - spent);
	}

	private static SkillData fromSaved(Map<String, Integer> byId, int points) {
		byte[] levels = new byte[SkillNode.values().length];
		byId.forEach((id, level) -> {
			SkillNode node = SkillNode.byId(id);
			if (node != null) levels[node.ordinal()] = (byte) Math.clamp(level, 0, node.maxLevel);
		});
		return new SkillData(levels, points);
	}

	private Map<String, Integer> levelsById() {
		Map<String, Integer> map = new LinkedHashMap<>();
		for (SkillNode node : SkillNode.values()) {
			if (level(node) > 0) map.put(node.getSerializedName(), level(node));
		}
		return map;
	}

	// ---- Queries ----------------------------------------------------------------

	public int level(SkillNode node) {
		return levels[node.ordinal()];
	}

	public boolean isMaxed(SkillNode node) {
		return level(node) >= node.maxLevel;
	}

	/** Unspent ability points. */
	public int points() {
		return points;
	}

	/** Points already spent on levels. */
	public int spent() {
		int spent = 0;
		for (byte level : levels) spent += level;
		return spent;
	}

	public boolean isEmpty() {
		return points == 0 && spent() == 0;
	}

	/** Every node on the way to this one is at max level (node 0, the centre, always is). */
	public boolean prerequisitesMet(SkillNode node) {
		for (SkillNode parent = node.parent(); parent != null; parent = parent.parent()) {
			if (!isMaxed(parent)) return false;
		}
		return true;
	}

	/** Could one point be spent on this node right now? */
	public boolean canUpgrade(SkillNode node) {
		return points > 0 && !isMaxed(node) && prerequisitesMet(node);
	}

	// ---- Changes (each returns a new copy) ---------------------------------------

	/** One more level of {@code node} for one point. Call only when {@link #canUpgrade} is true. */
	public SkillData upgrade(SkillNode node) {
		byte[] next = levels.clone();
		next[node.ordinal()]++;
		return new SkillData(next, points - 1);
	}

	/** Every level back as points. */
	public SkillData reset() {
		return new SkillData(new byte[levels.length], points + spent());
	}

	/** Unspent points, clamped so spent + unspent stays within the tree's total. */
	public SkillData withPoints(int newPoints) {
		return new SkillData(levels, newPoints);
	}

	/** Sets a level directly (operator command): no prerequisites, no points spent. */
	public SkillData withLevel(SkillNode node, int level) {
		byte[] next = levels.clone();
		next[node.ordinal()] = (byte) Math.clamp(level, 0, node.maxLevel);
		return new SkillData(next, points);
	}

	/** Every node at max level, nothing left to spend. */
	public static SkillData maxed() {
		byte[] levels = new byte[SkillNode.values().length];
		for (SkillNode node : SkillNode.values()) levels[node.ordinal()] = (byte) node.maxLevel;
		return new SkillData(levels, 0);
	}

	@Override
	public boolean equals(Object o) {
		return o instanceof SkillData other && points == other.points && Arrays.equals(levels, other.levels);
	}

	@Override
	public int hashCode() {
		return 31 * Arrays.hashCode(levels) + points;
	}

	@Override
	public String toString() {
		return "SkillData" + levelsById() + " points=" + points;
	}
}
