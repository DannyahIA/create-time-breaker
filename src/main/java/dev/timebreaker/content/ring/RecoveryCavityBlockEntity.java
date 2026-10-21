package dev.timebreaker.content.ring;

import java.util.List;

import com.simibubi.create.content.kinetics.base.GeneratingKineticBlockEntity;
import com.simibubi.create.content.kinetics.motor.KineticScrollValueBehaviour;
import com.simibubi.create.foundation.blockEntity.behaviour.BlockEntityBehaviour;
import com.simibubi.create.foundation.blockEntity.behaviour.CenteredSideValueBoxTransform;
import com.simibubi.create.foundation.blockEntity.behaviour.scrollValue.ScrollValueBehaviour;

import dev.timebreaker.TBLang;
import net.minecraft.ChatFormatting;
import net.minecraft.core.BlockPos;
import net.minecraft.core.HolderLookup;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.network.chat.Component;
import net.minecraft.world.level.block.entity.BlockEntityType;
import net.minecraft.world.level.block.state.BlockState;

/**
 * Turns the energy it takes out of the beam into rotational force. How hard it pulls is set like a creative motor's
 * speed: at that many RPM it asks the beam for as much energy as an RF cavity at that speed would give. While the beam
 * pays in full it drives its shaft at that speed with {@link #CAPACITY_PER_RPM} SU per RPM, half what an RF cavity
 * costs to run; short of that, proportionally less, and with no beam it stops.
 */
public class RecoveryCavityBlockEntity extends GeneratingKineticBlockEntity {
	public static final int MAX_SPEED = 256;
	public static final float CAPACITY_PER_RPM = 4;
	/** Without word from the ring's injector for this long, the cavity assumes there is no beam. */
	private static final int LOAD_TIMEOUT = 10;

	private ScrollValueBehaviour speed;
	// Fraction of what it asked for that the beam gave it, as reported by the ring's injector.
	private float load;
	private float reportedLoad;
	private long lastReport;

	public RecoveryCavityBlockEntity(BlockEntityType<?> type, BlockPos pos, BlockState state) {
		super(type, pos, state);
	}

	@Override
	public void addBehaviours(List<BlockEntityBehaviour> behaviours) {
		super.addBehaviours(behaviours);
		// The value sits on the faces that are neither the beam's nor the shaft's.
		speed = new KineticScrollValueBehaviour(TBLang.translate("gui.recovery_cavity.speed").component(), this,
			new CenteredSideValueBoxTransform((state, side) -> side.getAxis() != state.getValue(CavityBlock.BEAM_AXIS)
				&& side.getAxis() != CavityBlock.shaftAxis(state)));
		speed.between(-MAX_SPEED, MAX_SPEED);
		speed.withCallback(value -> updateGeneratedRotation());
		behaviours.add(speed);
	}

	/** Energy per tick it asks of the beam. */
	public float getDemand() {
		return Math.abs(speed.getValue()) * Beam.ACCELERATION_PER_FIELD;
	}

	/** Called by the ring's injector every tick with the fraction of the demand the beam actually gave. */
	public void setLoad(float load) {
		lastReport = level.getGameTime();
		applyLoad(load);
	}

	private void applyLoad(float next) {
		boolean wasRunning = load > 0;
		load = next;
		if ((load > 0) != wasRunning) {
			reportedLoad = load;
			updateGeneratedRotation();
			sendData();
		} else if (Math.abs(load - reportedLoad) > 0.05f) {
			reportedLoad = load;
			notifyStressCapacityChange(calculateAddedStressCapacity());
			sendData();
		}
	}

	@Override
	public void tick() {
		super.tick();
		if (level != null && !level.isClientSide && load > 0 && level.getGameTime() - lastReport > LOAD_TIMEOUT)
			applyLoad(0);
	}

	@Override
	public float getGeneratedSpeed() {
		return load > 0 ? speed.getValue() : 0;
	}

	@Override
	public float calculateAddedStressCapacity() {
		float capacity = CAPACITY_PER_RPM * reportedLoad;
		lastCapacityProvided = capacity;
		return capacity;
	}

	@Override
	protected void write(CompoundTag tag, HolderLookup.Provider registries, boolean clientPacket) {
		super.write(tag, registries, clientPacket);
		tag.putFloat("Load", load);
	}

	@Override
	protected void read(CompoundTag tag, HolderLookup.Provider registries, boolean clientPacket) {
		super.read(tag, registries, clientPacket);
		load = tag.getFloat("Load");
		reportedLoad = load;
	}

	@Override
	public boolean addToGoggleTooltip(List<Component> tooltip, boolean isPlayerSneaking) {
		TBLang.translate("gui.goggles.recovery").forGoggles(tooltip);
		if (speed.getValue() == 0)
			TBLang.translate("gui.goggles.recovery.idle").style(ChatFormatting.DARK_GRAY).forGoggles(tooltip, 1);
		else if (load <= 0)
			TBLang.translate("gui.goggles.recovery.no_beam").style(ChatFormatting.GOLD).forGoggles(tooltip, 1);
		else
			TBLang.translate("gui.goggles.recovery.running", Math.round(load * 100))
				.style(ChatFormatting.AQUA)
				.forGoggles(tooltip, 1);
		super.addToGoggleTooltip(tooltip, isPlayerSneaking);
		return true;
	}
}
