package org.embeddedt.modernfix.common.mixin.perf.dynamic_resources.diagonalfences;

import net.minecraft.client.resources.model.ModelBakery;
import net.minecraft.client.resources.model.UnbakedModel;
import net.minecraft.resources.ResourceLocation;
import org.embeddedt.modernfix.annotation.ClientOnlyMixin;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.gen.Invoker;

/**
 * Accesses ModelBakery's dependency queue without depending on Diagonal Fences'
 * non-public accessor class, which is not present in every published artifact.
 */
@Mixin(ModelBakery.class)
@ClientOnlyMixin
public interface ModelBakeryAccessor {
    @Invoker("cacheAndQueueDependencies")
    void modernfix$callCacheAndQueueDependencies(ResourceLocation location, UnbakedModel model);
}
