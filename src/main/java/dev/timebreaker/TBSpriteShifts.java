package dev.timebreaker;

import com.simibubi.create.foundation.block.connected.AllCTTypes;
import com.simibubi.create.foundation.block.connected.CTSpriteShiftEntry;
import com.simibubi.create.foundation.block.connected.CTSpriteShifter;

/** Connected textures, with Create's system: a pane of containment glass joins its neighbours into one window. */
public class TBSpriteShifts {
	public static final CTSpriteShiftEntry CONTAINMENT_GLASS = CTSpriteShifter.getCT(AllCTTypes.OMNIDIRECTIONAL,
		TimeBreaker.asResource("block/containment_glass"), TimeBreaker.asResource("block/containment_glass_connected"));
}
