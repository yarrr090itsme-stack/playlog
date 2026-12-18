package com.serverlogs.playerlogger.mixin;

import com.serverlogs.playerlogger.PlayerLogger;
import net.minecraft.core.BlockPos;
import net.minecraft.world.level.ServerExplosion;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

import java.util.List;

/** Before an explosion breaks blocks: check which containers it destroys and who caused it. */
@Mixin(ServerExplosion.class)
public abstract class ExplosionMixin {
    @Inject(method = "interactWithBlocks", at = @At("HEAD"))
    private void playerLogger$beforeBlocks(List<BlockPos> blocks, CallbackInfo ci) {
        try {
            PlayerLogger.onExplosion((ServerExplosion) (Object) this, blocks);
        } catch (Throwable t) {
            PlayerLogger.LOGGER.warn("PlayLog: error while logging an explosion", t);
        }
    }
}
