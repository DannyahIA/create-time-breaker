package dev.timebreaker.content.travel;

import java.util.Optional;

import net.minecraft.core.BlockPos;
import net.minecraft.core.registries.Registries;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.resources.ResourceKey;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.level.Level;
import net.minecraft.world.phys.Vec3;

/**
 * Links a traveller in Day Zero to the injector that sent them. Stored in the player's persistent data,
 * so it survives logging out mid-trip.
 *
 * @param anchor     the injector holding the traveller in the past
 * @param returnPos  where the traveller lands when pulled back
 * @param returnTime Overworld game time at which the trip ends
 */
public record TemporalTether(ResourceKey<Level> anchorDimension, BlockPos anchor, Vec3 returnPos, long returnTime) {
	private static final String KEY = "timebreaker:tether";

	public static Optional<TemporalTether> get(Player player) {
		CompoundTag data = player.getPersistentData();
		if (!data.contains(KEY))
			return Optional.empty();
		CompoundTag tag = data.getCompound(KEY);
		ResourceLocation dimension = ResourceLocation.tryParse(tag.getString("Dimension"));
		if (dimension == null)
			return Optional.empty();
		return Optional.of(new TemporalTether(
			ResourceKey.create(Registries.DIMENSION, dimension),
			BlockPos.of(tag.getLong("Anchor")),
			new Vec3(tag.getDouble("X"), tag.getDouble("Y"), tag.getDouble("Z")),
			tag.getLong("ReturnTime")));
	}

	public void attach(Player player) {
		CompoundTag tag = new CompoundTag();
		tag.putString("Dimension", anchorDimension.location().toString());
		tag.putLong("Anchor", anchor.asLong());
		tag.putDouble("X", returnPos.x);
		tag.putDouble("Y", returnPos.y);
		tag.putDouble("Z", returnPos.z);
		tag.putLong("ReturnTime", returnTime);
		player.getPersistentData().put(KEY, tag);
	}

	public static void detach(Player player) {
		player.getPersistentData().remove(KEY);
	}
}
