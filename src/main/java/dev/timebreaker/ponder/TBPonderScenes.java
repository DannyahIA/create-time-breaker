package dev.timebreaker.ponder;

import com.tterrag.registrate.util.entry.ItemProviderEntry;
import com.tterrag.registrate.util.entry.RegistryEntry;

import dev.timebreaker.TBBlocks;
import net.createmod.ponder.api.registration.PonderSceneRegistrationHelper;
import net.minecraft.resources.ResourceLocation;

/** Schematics live in assets/timebreaker/ponder and are built by tools/ponder/schematics.py. */
public class TBPonderScenes {

	public static void register(PonderSceneRegistrationHelper<ResourceLocation> helper) {
		PonderSceneRegistrationHelper<ItemProviderEntry<?, ?>> entries = helper.withKeyFunction(RegistryEntry::getId);
		entries.forComponents(TBBlocks.BEAM_PIPE, TBBlocks.DIPOLE, TBBlocks.QUADRUPOLE, TBBlocks.RF_CAVITY, TBBlocks.PARTICLE_INJECTOR)
			.addStoryBoard("ring/assembly", RingScenes::ringAssembly)
			.addStoryBoard("ring/level_one", RingScenes::levelOne)
			.addStoryBoard("ring/day_zero", RingScenes::dayZero);
		entries.forComponents(TBBlocks.TEMPORAL_DISCHARGER)
			.addStoryBoard("ring/level_one", RingScenes::levelOne);
		entries.forComponents(TBBlocks.TEMPORAL_CHAMBER, TBBlocks.CONTAINMENT_EMITTER, TBBlocks.CONTAINMENT_GLASS)
			.addStoryBoard("core/containment", CoreScenes::containment)
			.addStoryBoard("core/large_vessel", CoreScenes::tiers)
			.addStoryBoard("core/large_vessel", CoreScenes::breach);
	}
}
