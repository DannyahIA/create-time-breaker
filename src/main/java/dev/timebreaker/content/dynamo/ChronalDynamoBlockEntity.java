package dev.timebreaker.content.dynamo;

import java.util.List;

import com.simibubi.create.content.kinetics.base.KineticBlockEntity;
import com.simibubi.create.foundation.utility.CreateLang;

import dev.timebreaker.TBLang;
import net.minecraft.ChatFormatting;
import net.minecraft.core.BlockPos;
import net.minecraft.core.particles.ParticleTypes;
import net.minecraft.network.chat.Component;
import net.minecraft.util.RandomSource;
import net.minecraft.world.level.block.entity.BlockEntityType;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.phys.Vec3;

public class ChronalDynamoBlockEntity extends KineticBlockEntity {

	public ChronalDynamoBlockEntity(BlockEntityType<?> type, BlockPos pos, BlockState state) {
		super(type, pos, state);
	}

	/**
	 * Field strength this dynamo feeds into the accelerator ring.
	 * Follows shaft speed one to one and drops to zero when the network is overstressed.
	 */
	public float getFieldStrength() {
		if (isOverStressed())
			return 0;
		return Math.abs(getSpeed());
	}

	@Override
	public void tick() {
		super.tick();
		if (level != null && level.isClientSide)
			spawnFieldParticles();
	}

	private void spawnFieldParticles() {
		float strength = getFieldStrength();
		RandomSource random = level.random;
		// At max speed (256 RPM) a particle spawns every tick; slower shafts fizzle less often.
		if (strength == 0 || random.nextFloat() > strength / 256f)
			return;

		Vec3 center = Vec3.atCenterOf(worldPosition);
		Vec3 offset = new Vec3(random.nextGaussian(), random.nextGaussian(), random.nextGaussian()).scale(0.6);
		// Portal particles start at position + velocity and drift back to position, so they get pulled into the core.
		level.addParticle(ParticleTypes.PORTAL, center.x, center.y, center.z, offset.x, offset.y, offset.z);
	}

	@Override
	public boolean addToGoggleTooltip(List<Component> tooltip, boolean isPlayerSneaking) {
		super.addToGoggleTooltip(tooltip, isPlayerSneaking);

		TBLang.translate("gui.goggles.chronal_field")
			.style(ChatFormatting.GRAY)
			.forGoggles(tooltip);
		CreateLang.number(getFieldStrength())
			.space()
			.add(TBLang.translate("generic.unit.field"))
			.style(ChatFormatting.LIGHT_PURPLE)
			.forGoggles(tooltip, 1);
		return true;
	}
}
