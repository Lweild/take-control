package com.jesse.jessemod.skill;

import com.mojang.serialization.Codec;
import com.mojang.serialization.codecs.RecordCodecBuilder;
import io.netty.buffer.ByteBuf;
import net.minecraft.network.codec.ByteBufCodecs;
import net.minecraft.network.codec.StreamCodec;

import java.util.Arrays;
import java.util.LinkedHashMap;
import java.util.Map;
import java.util.Optional;

/**
 * One player's skill tree: the level of every node plus the ability points not spent yet, and the
 * mastery that opens once the whole tree is maxed (mastery levels per node, unspent mastery points,
 * and the hostile kills counted toward the next one). Immutable; every change makes a new copy (it
 * lives in a synced attachment, which must be set again to sync). Spent + unspent points never
 * exceed {@link SkillNode#TOTAL_LEVELS}, and the same goes for mastery and {@link SkillTree#TOTAL_MASTERY}.
 */
public final class SkillData {
	public static final SkillData EMPTY = new SkillData(new byte[SkillNode.values().length], 0, new byte[SkillNode.values().length], 0, 0);

	/** Saved form: node ids to levels, so reordering the enum never scrambles saves; unknown ids are dropped. */
	public static final Codec<SkillData> CODEC = RecordCodecBuilder.create(i -> i.group(
			Codec.unboundedMap(Codec.STRING, Codec.INT).optionalFieldOf("levels", Map.of()).forGetter(data -> byId(data.levels)),
			Codec.INT.optionalFieldOf("points", 0).forGetter(SkillData::points),
			Codec.unboundedMap(Codec.STRING, Codec.INT).optionalFieldOf("mastery", Map.of()).forGetter(data -> byId(data.mastery)),
			Codec.INT.optionalFieldOf("mastery_points", 0).forGetter(SkillData::masteryPoints),
			// Saves from before kills scaled with health stored whole kills here: read only, never written.
			Codec.INT.optionalFieldOf("mastery_kills").forGetter(data -> Optional.empty()),
			Codec.INT.optionalFieldOf("mastery_kill_tenths").forGetter(data ->
					data.masteryKillTenths == 0 ? Optional.empty() : Optional.of(data.masteryKillTenths))
	).apply(i, SkillData::fromSaved));

	/** Network form: levels by ordinal (client and server run the same mod version). */
	public static final StreamCodec<ByteBuf, SkillData> STREAM_CODEC = StreamCodec.composite(
			ByteBufCodecs.BYTE_ARRAY, data -> data.levels.clone(),
			ByteBufCodecs.VAR_INT, SkillData::points,
			ByteBufCodecs.BYTE_ARRAY, data -> data.mastery.clone(),
			ByteBufCodecs.VAR_INT, SkillData::masteryPoints,
			ByteBufCodecs.VAR_INT, SkillData::masteryKillTenths,
			SkillData::new);

	/** Level of each node, indexed by {@link SkillNode#ordinal()}. Never modified after construction. */
	private final byte[] levels;
	private final int points;
	/** Mastery level of each node (0..{@link SkillTree#masteryCap}), by ordinal. Never modified after construction. */
	private final byte[] mastery;
	private final int masteryPoints;
	/**
	 * Hostile kills toward the next mastery point, in tenths of a kill (a kill counts by the victim's
	 * health, see {@link SkillTree#masteryKillTenths}): 0..{@link SkillTree#MASTERY_KILLS_PER_POINT} x 10 - 1.
	 */
	private final int masteryKillTenths;

	private SkillData(byte[] levels, int points, byte[] mastery, int masteryPoints, int masteryKillTenths) {
		byte[] fixed = new byte[SkillNode.values().length];
		byte[] fixedMastery = new byte[SkillNode.values().length];
		int spent = 0;
		int masterySpent = 0;
		for (SkillNode node : SkillNode.values()) {
			int level = node.ordinal() < levels.length ? levels[node.ordinal()] : 0;
			fixed[node.ordinal()] = (byte) Math.clamp(level, 0, node.maxLevel);
			spent += fixed[node.ordinal()];
			int m = node.ordinal() < mastery.length ? mastery[node.ordinal()] : 0;
			fixedMastery[node.ordinal()] = (byte) Math.clamp(m, 0, SkillTree.masteryCap(node));
			masterySpent += fixedMastery[node.ordinal()];
		}
		this.levels = fixed;
		this.points = Math.clamp(points, 0, SkillNode.TOTAL_LEVELS - spent);
		this.mastery = fixedMastery;
		this.masteryPoints = Math.clamp(masteryPoints, 0, SkillTree.TOTAL_MASTERY - masterySpent);
		this.masteryKillTenths = Math.clamp(masteryKillTenths, 0, SkillTree.MASTERY_KILLS_PER_POINT * 10 - 1);
	}

	private static SkillData fromSaved(Map<String, Integer> levelsById, int points, Map<String, Integer> masteryById,
									   int masteryPoints, Optional<Integer> legacyKills, Optional<Integer> killTenths) {
		int tenths = killTenths.orElseGet(() -> (int) Math.clamp(10L * legacyKills.orElse(0), 0L, Integer.MAX_VALUE));
		// Progress saved before the cost dropped can already cover a point at the new rate.
		if (tenths >= SkillTree.MASTERY_KILLS_PER_POINT * 10) {
			return new SkillData(fromId(levelsById), points, fromId(masteryById), masteryPoints, 0).addMasteryKills(tenths);
		}
		return new SkillData(fromId(levelsById), points, fromId(masteryById), masteryPoints, tenths);
	}

	private static byte[] fromId(Map<String, Integer> byId) {
		byte[] values = new byte[SkillNode.values().length];
		byId.forEach((id, value) -> {
			SkillNode node = SkillNode.byId(id);
			if (node != null) values[node.ordinal()] = (byte) Math.clamp(value, 0, Byte.MAX_VALUE);
		});
		return values;
	}

	private static Map<String, Integer> byId(byte[] values) {
		Map<String, Integer> map = new LinkedHashMap<>();
		for (SkillNode node : SkillNode.values()) {
			if (values[node.ordinal()] > 0) map.put(node.getSerializedName(), (int) values[node.ordinal()]);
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

	/** Every node at max level: mastery is open. */
	public boolean isTreeMaxed() {
		return spent() >= SkillNode.TOTAL_LEVELS;
	}

	public boolean isEmpty() {
		return points == 0 && spent() == 0 && masteryPoints == 0 && masterySpent() == 0 && masteryKillTenths == 0;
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

	// ---- Mastery queries --------------------------------------------------------

	/** Mastery points put into {@code node} (whether or not they count right now; see {@link SkillTree#mastery}). */
	public int mastery(SkillNode node) {
		return mastery[node.ordinal()];
	}

	public int masteryPoints() {
		return masteryPoints;
	}

	/** Kills toward the next mastery point, in tenths of a kill. */
	public int masteryKillTenths() {
		return masteryKillTenths;
	}

	/** Kills toward the next mastery point (fractional: big mobs count for more). */
	public double masteryKills() {
		return masteryKillTenths / 10.0;
	}

	public int masterySpent() {
		int spent = 0;
		for (byte m : mastery) spent += m;
		return spent;
	}

	public boolean isMasteryMaxed(SkillNode node) {
		return mastery(node) >= SkillTree.masteryCap(node);
	}

	/** Room for another mastery point (spent + unspent below everything mastery can take)? */
	public boolean masteryPointsFull() {
		return masterySpent() + masteryPoints >= SkillTree.TOTAL_MASTERY;
	}

	/**
	 * Could one mastery point go into {@code node} right now? Needs the whole tree maxed
	 * ({@code treeMaxed}: the caller passes it so creative players count as maxed).
	 */
	public boolean canUpgradeMastery(SkillNode node, boolean treeMaxed) {
		return treeMaxed && masteryPoints > 0 && SkillTree.masteryCap(node) > 0 && !isMasteryMaxed(node);
	}

	// ---- Changes (each returns a new copy) ---------------------------------------

	/** One more level of {@code node} for one point. Call only when {@link #canUpgrade} is true. */
	public SkillData upgrade(SkillNode node) {
		byte[] next = levels.clone();
		next[node.ordinal()]++;
		return new SkillData(next, points - 1, mastery, masteryPoints, masteryKillTenths);
	}

	/** Every level back as points, and every mastery level back as mastery points (kept for when the tree is maxed again). */
	public SkillData reset() {
		return new SkillData(new byte[levels.length], points + spent(), new byte[mastery.length],
				masteryPoints + masterySpent(), masteryKillTenths);
	}

	/** Every mastery level back as mastery points; the tree's levels stay. */
	public SkillData resetMastery() {
		return new SkillData(levels, points, new byte[mastery.length], masteryPoints + masterySpent(), masteryKillTenths);
	}

	/** Unspent points, clamped so spent + unspent stays within the tree's total. */
	public SkillData withPoints(int newPoints) {
		return new SkillData(levels, newPoints, mastery, masteryPoints, masteryKillTenths);
	}

	/** Sets a level directly (operator command): no prerequisites, no points spent. */
	public SkillData withLevel(SkillNode node, int level) {
		byte[] next = levels.clone();
		next[node.ordinal()] = (byte) Math.clamp(level, 0, node.maxLevel);
		return new SkillData(next, points, mastery, masteryPoints, masteryKillTenths);
	}

	/** Shared by the skill tooltip and the server transaction. */
	public int masteryToSpend(SkillNode node) {
		return Math.min(masteryPoints, SkillTree.masteryCap(node) - mastery(node));
	}

	public SkillData upgradeMastery(SkillNode node, boolean bulk) {
		int amount = masteryToSpend(node);
		if (!bulk) amount = Math.min(1, amount);
		byte[] next = mastery.clone();
		next[node.ordinal()] += amount;
		return new SkillData(levels, points, next, masteryPoints - amount, masteryKillTenths);
	}

	public SkillData refundMastery(SkillNode node, boolean bulk) {
		int amount = bulk ? mastery(node) : Math.min(1, mastery(node));
		byte[] next = mastery.clone();
		next[node.ordinal()] -= amount;
		return new SkillData(levels, points, next, masteryPoints + amount, masteryKillTenths);
	}

	/** Unspent mastery points, clamped so spent + unspent stays within {@link SkillTree#TOTAL_MASTERY}. */
	public SkillData withMasteryPoints(int newPoints) {
		return new SkillData(levels, points, mastery, newPoints, masteryKillTenths);
	}

	/** Sets a mastery level directly (operator command), clamped to the node's cap. */
	public SkillData withMastery(SkillNode node, int level) {
		byte[] next = mastery.clone();
		next[node.ordinal()] = (byte) Math.clamp(level, 0, SkillTree.masteryCap(node));
		return new SkillData(levels, points, next, masteryPoints, masteryKillTenths);
	}

	/**
	 * A hostile kill worth {@code tenths} tenths of a kill: every {@link SkillTree#MASTERY_KILLS_PER_POINT}
	 * kills become a mastery point (one big kill can give several), the rest carries over. Once mastery
	 * points are full the progress is dropped (it could never become a point).
	 */
	public SkillData addMasteryKills(int tenths) {
		int perPoint = SkillTree.MASTERY_KILLS_PER_POINT * 10;
		long total = (long) masteryKillTenths + Math.max(0, tenths);
		int earned = (int) Math.min(total / perPoint, Integer.MAX_VALUE);
		int room = SkillTree.TOTAL_MASTERY - masterySpent() - masteryPoints;
		if (earned >= room) return new SkillData(levels, points, mastery, masteryPoints + Math.max(0, room), 0);
		return new SkillData(levels, points, mastery, masteryPoints + earned, (int) (total % perPoint));
	}

	/** Every node at max level, nothing left to spend (mastery kept). */
	public SkillData withTreeMaxed() {
		byte[] next = new byte[SkillNode.values().length];
		for (SkillNode node : SkillNode.values()) next[node.ordinal()] = (byte) node.maxLevel;
		return new SkillData(next, 0, mastery, masteryPoints, masteryKillTenths);
	}

	/** Every node at max level, nothing left to spend, no mastery. */
	public static SkillData maxed() {
		return EMPTY.withTreeMaxed();
	}

	@Override
	public boolean equals(Object o) {
		return o instanceof SkillData other && points == other.points && Arrays.equals(levels, other.levels)
				&& masteryPoints == other.masteryPoints && masteryKillTenths == other.masteryKillTenths && Arrays.equals(mastery, other.mastery);
	}

	@Override
	public int hashCode() {
		return ((31 * Arrays.hashCode(levels) + points) * 31 + Arrays.hashCode(mastery)) * 31 + masteryPoints * 512 + masteryKillTenths;
	}

	@Override
	public String toString() {
		return "SkillData" + byId(levels) + " points=" + points + " mastery=" + byId(mastery)
				+ " masteryPoints=" + masteryPoints + " masteryKills=" + SkillTree.formatKills(masteryKillTenths);
	}
}
