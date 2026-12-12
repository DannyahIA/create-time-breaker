package dev.timebreaker;

import com.simibubi.create.foundation.data.CreateRegistrate;
import com.tterrag.registrate.util.entry.EntityEntry;

import dev.timebreaker.content.core.FallingSingularity;
import dev.timebreaker.content.core.FallingSingularityRenderer;
import dev.timebreaker.content.rewind.Echo;
import dev.timebreaker.content.rewind.EchoRenderer;
import dev.timebreaker.content.travel.FoldEntity;
import dev.timebreaker.content.travel.FoldRenderer;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.MobCategory;

public class TBEntityTypes {
	private static final CreateRegistrate REGISTRATE = TimeBreaker.REGISTRATE;

	public static final EntityEntry<FallingSingularity> FALLING_SINGULARITY = REGISTRATE
		.entity("falling_singularity", FallingSingularity::new, MobCategory.MISC)
		.properties(builder -> builder.sized(0.5f, 0.5f).clientTrackingRange(10).updateInterval(1).fireImmune())
		.renderer(() -> FallingSingularityRenderer::new)
		.register();

	public static final EntityEntry<FoldEntity> FOLD = REGISTRATE
		.entity("fold", FoldEntity::new, MobCategory.MISC)
		.properties(builder -> builder.sized(0.5f, 0.5f).clientTrackingRange(16).updateInterval(1).fireImmune().noSave())
		.renderer(() -> FoldRenderer::new)
		.register();

	public static final EntityEntry<Echo> ECHO = REGISTRATE
		.entity("echo", Echo::new, MobCategory.MISC)
		.properties(builder -> builder.sized(0.6f, 1.8f).clientTrackingRange(10).updateInterval(1).fireImmune())
		.attributes(LivingEntity::createLivingAttributes)
		.renderer(() -> EchoRenderer::new)
		.register();

	public static void register() {}
}
