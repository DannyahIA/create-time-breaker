package dev.timebreaker;

import com.simibubi.create.foundation.data.CreateRegistrate;
import com.tterrag.registrate.util.entry.EntityEntry;

import dev.timebreaker.content.core.FallingSingularity;
import dev.timebreaker.content.core.FallingSingularityRenderer;
import net.minecraft.world.entity.MobCategory;

public class TBEntityTypes {
	private static final CreateRegistrate REGISTRATE = TimeBreaker.REGISTRATE;

	public static final EntityEntry<FallingSingularity> FALLING_SINGULARITY = REGISTRATE
		.entity("falling_singularity", FallingSingularity::new, MobCategory.MISC)
		.properties(builder -> builder.sized(0.5f, 0.5f).clientTrackingRange(10).updateInterval(1).fireImmune())
		.renderer(() -> FallingSingularityRenderer::new)
		.register();

	public static void register() {}
}
