package com.jesse.jessemod.power;

/**
 * Levitate's life cycle:
 * <pre>
 * NONE --double-press jump in the air--> RISING (while jump is held, up to 10 blocks)
 * RISING --jump released / cap reached--> HOVER (holds that height, up to 10 s)
 * HOVER --jump pressed / 10 s elapsed--> DESCEND (slow fall, no fall damage)
 * any --touch the ground--> NONE
 * </pre>
 */
public enum LevitationPhase {
	NONE, RISING, HOVER, DESCEND;

	public static LevitationPhase byId(int id) {
		LevitationPhase[] values = values();
		return id >= 0 && id < values.length ? values[id] : NONE;
	}

	public boolean active() {
		return this != NONE;
	}
}
