package dev.timebreaker.content.core;

import java.util.List;

import com.simibubi.create.content.kinetics.base.KineticBlockEntity;

import dev.timebreaker.TBLang;
import net.minecraft.ChatFormatting;
import net.minecraft.core.BlockPos;
import net.minecraft.core.HolderLookup;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.network.chat.Component;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.entity.BlockEntityType;
import net.minecraft.world.level.block.state.BlockState;

public class FieldRegulatorBlockEntity extends KineticBlockEntity {
	private FieldClock clock = FieldClock.INTERNAL;

	public FieldRegulatorBlockEntity(BlockEntityType<?> type, BlockPos pos, BlockState state) {
		super(type, pos, state);
	}

	/** Fits a clock, or takes it out with {@link FieldClock#INTERNAL}. Returns the one that was there. */
	public FieldClock install(FieldClock clock) {
		FieldClock previous = this.clock;
		this.clock = clock;
		sendData();
		setChanged();
		return previous;
	}

	public FieldClock getInstalledClock() {
		return clock;
	}

	/** The fitted clock while the shaft keeps it running; without that, only the core's own. */
	public FieldClock getRunningClock() {
		return getSpeed() != 0 && !isOverStressed() ? clock : FieldClock.INTERNAL;
	}

	@Override
	public void destroy() {
		super.destroy();
		ItemStack stack = FieldClockItem.stackOf(clock);
		if (!stack.isEmpty() && level != null)
			Block.popResource(level, worldPosition, stack);
	}

	@Override
	protected void write(CompoundTag tag, HolderLookup.Provider registries, boolean clientPacket) {
		super.write(tag, registries, clientPacket);
		tag.putString("Clock", clock.name());
	}

	@Override
	protected void read(CompoundTag tag, HolderLookup.Provider registries, boolean clientPacket) {
		super.read(tag, registries, clientPacket);
		try {
			clock = FieldClock.valueOf(tag.getString("Clock"));
		} catch (IllegalArgumentException e) {
			clock = FieldClock.INTERNAL;
		}
	}

	@Override
	public boolean addToGoggleTooltip(List<Component> tooltip, boolean isPlayerSneaking) {
		TBLang.translate("gui.goggles.regulator").forGoggles(tooltip);
		if (clock == FieldClock.INTERNAL) {
			TBLang.translate("gui.goggles.regulator.empty").style(ChatFormatting.GOLD).forGoggles(tooltip, 1);
		} else {
			TBLang.translate(clock.langKey()).style(ChatFormatting.AQUA).forGoggles(tooltip, 1);
			TBLang.translate("gui.goggles.regulator.precision", String.format("%.2f%%", clock.precision * 100),
					Math.round(1 / (2 * clock.precision - clock.precision * clock.precision)))
				.style(ChatFormatting.GRAY)
				.forGoggles(tooltip, 1);
			TBLang.translate("gui.goggles.regulator.needs", TBLang.translate(clock.minTier.langKey()).component())
				.style(ChatFormatting.GRAY)
				.forGoggles(tooltip, 1);
			if (getRunningClock() != clock)
				TBLang.translate("gui.goggles.regulator.stopped").style(ChatFormatting.RED).forGoggles(tooltip, 1);
		}
		super.addToGoggleTooltip(tooltip, isPlayerSneaking);
		return true;
	}
}
