package dev.timebreaker.content.ring;

import java.util.List;

import com.simibubi.create.content.kinetics.base.KineticBlockEntity;
import com.simibubi.create.foundation.utility.CreateLang;

import dev.timebreaker.TBLang;
import net.minecraft.ChatFormatting;
import net.minecraft.core.BlockPos;
import net.minecraft.network.chat.Component;
import net.minecraft.world.level.block.entity.BlockEntityType;
import net.minecraft.world.level.block.state.BlockState;

public class RFCavityBlockEntity extends KineticBlockEntity {

	public RFCavityBlockEntity(BlockEntityType<?> type, BlockPos pos, BlockState state) {
		super(type, pos, state);
	}

	/**
	 * Field this cavity pushes into the beam. The sign follows the shaft's rotation: cavities spinning
	 * against the rest of the ring push the beam backwards. An overstressed network gives nothing.
	 */
	public float getField() {
		if (isOverStressed())
			return 0;
		return getSpeed();
	}

	@Override
	public boolean addToGoggleTooltip(List<Component> tooltip, boolean isPlayerSneaking) {
		super.addToGoggleTooltip(tooltip, isPlayerSneaking);

		TBLang.translate("gui.goggles.chronal_field")
			.style(ChatFormatting.GRAY)
			.forGoggles(tooltip);
		CreateLang.number(Math.abs(getField()))
			.space()
			.add(TBLang.translate("generic.unit.field"))
			.style(ChatFormatting.LIGHT_PURPLE)
			.forGoggles(tooltip, 1);
		return true;
	}
}
