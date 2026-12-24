package org.embeddedt.modernfix.common.mixin.perf.dynamic_resources.diagonalfences;

import fuzs.diagonalfences.api.world.level.block.DiagonalBlock;
import fuzs.diagonalfences.client.DiagonalFencesFabricClient;
import fuzs.diagonalfences.client.model.MultipartAppender;
import net.minecraft.client.resources.model.BakedModel;
import net.minecraft.client.resources.model.ModelBakery;
import net.minecraft.client.resources.model.ModelResourceLocation;
import net.minecraft.client.resources.model.ModelState;
import net.minecraft.client.resources.model.MultiPartBakedModel;
import net.minecraft.client.resources.model.UnbakedModel;
import net.minecraft.core.Direction;
import net.minecraft.core.Registry;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.FenceBlock;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.block.state.properties.BlockStateProperties;
import org.embeddedt.modernfix.ModernFixClient;
import org.embeddedt.modernfix.annotation.ClientOnlyMixin;
import org.embeddedt.modernfix.annotation.RequiresMod;
import org.embeddedt.modernfix.api.entrypoint.ModernFixClientIntegration;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

import java.util.Collections;
import java.util.HashMap;
import java.util.Map;
import java.util.concurrent.ConcurrentHashMap;

/**
 * Diagonal Fences 4.0.1 (Minecraft 1.19.0) performs its diagonal-model work
 * from a post-bake event. Replace that eager event with ModernFix's per-model
 * bake callback so models can stay lazy when dynamic resources are enabled.
 */
@Mixin(value = DiagonalFencesFabricClient.class, remap = false)
@ClientOnlyMixin
@RequiresMod("diagonalfences")
public abstract class MultipartAppenderMixin {
    private static final Map<Block, Map<BlockState, Direction>> MODERNFIX$STATE_MAPS = new ConcurrentHashMap<>();

    @Inject(method = "onInitializeClient", at = @At("HEAD"), cancellable = true, remap = false)
    private void modernfix$registerDynamicBakingHook(CallbackInfo ci) {
        // The original initializer only registers DiagonalFencesClient's
        // BAKING_COMPLETED listener. ModernFix now performs the same transform
        // lazily as each multipart block model is baked.
        ci.cancel();

        ModernFixClient.CLIENT_INTEGRATIONS.add(new ModernFixClientIntegration() {
            @Override
            public BakedModel onBakedModelLoad(ResourceLocation location, UnbakedModel baseModel,
                                               BakedModel originalModel, ModelState state, ModelBakery bakery) {
                if (!(location instanceof ModelResourceLocation modelLocation)
                        || "inventory".equals(modelLocation.getVariant())
                        || !(originalModel instanceof MultiPartBakedModel multipart)) {
                    return originalModel;
                }

                ResourceLocation blockId = new ResourceLocation(location.getNamespace(), location.getPath());
                Block block = Registry.BLOCK.get(blockId);
                if (!(block instanceof FenceBlock) || !(block instanceof DiagonalBlock diagonalBlock)
                        || !diagonalBlock.hasProperties()) {
                    return originalModel;
                }

                Map<BlockState, Direction> stateMap = MODERNFIX$STATE_MAPS.computeIfAbsent(block, key -> {
                    BlockState defaultState = key.defaultBlockState();
                    Map<BlockState, Direction> directions = new HashMap<>(4);
                    directions.put(defaultState.setValue(BlockStateProperties.NORTH, true), Direction.NORTH);
                    directions.put(defaultState.setValue(BlockStateProperties.EAST, true), Direction.EAST);
                    directions.put(defaultState.setValue(BlockStateProperties.SOUTH, true), Direction.SOUTH);
                    directions.put(defaultState.setValue(BlockStateProperties.WEST, true), Direction.WEST);
                    return Collections.unmodifiableMap(directions);
                });

                return MultipartAppender.appendDiagonalSelectors(block, stateMap, multipart);
            }
        });
    }
}
