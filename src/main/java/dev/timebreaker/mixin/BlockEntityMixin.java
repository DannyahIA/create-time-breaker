package dev.timebreaker.mixin;

import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

import dev.timebreaker.content.rewind.TimeJournal;
import net.minecraft.core.BlockPos;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.entity.BlockEntity;
import net.minecraft.world.level.block.state.BlockState;

/**
 * Block entities report changes to their contents through the static {@code setChanged}, the instance one included:
 * the time journal notes which ones did.
 */
@Mixin(BlockEntity.class)
public abstract class BlockEntityMixin {
	@Inject(method = "setChanged(Lnet/minecraft/world/level/Level;Lnet/minecraft/core/BlockPos;Lnet/minecraft/world/level/block/state/BlockState;)V",
		at = @At("HEAD"))
	private static void timebreaker$noteChange(Level level, BlockPos pos, BlockState state, CallbackInfo ci) {
		TimeJournal.contentsChanged(level, pos);
	}
}
