package dev.twilightreckoning.world;

import dev.twilightreckoning.TwilightReckoning;
import java.lang.reflect.InvocationTargetException;
import java.lang.reflect.Method;
import java.lang.reflect.Proxy;
import net.minecraft.core.BlockPos;
import net.minecraft.core.registries.Registries;
import net.minecraft.resources.Identifier;
import net.minecraft.resources.ResourceKey;
import net.minecraft.world.level.ChunkPos;
import net.minecraft.world.level.WorldGenLevel;
import net.minecraft.world.level.levelgen.feature.Feature;
import net.minecraft.world.level.levelgen.feature.FeaturePlaceContext;
import net.minecraft.world.level.levelgen.structure.Structure;
import twilightforest.world.components.feature.ThornFeature;
import twilightforest.world.components.feature.config.ThornsConfig;

/**
 * Twilight Forest's thorns, kept from spreading into a Thorn Arena chunk from a neighbouring chunk.
 * A chunk's own thorns grow before its structure is placed, so the arena's designed air clears them.
 * Thorns from a neighbour can run after the arena is already built and fill its paths, depending on
 * the order chunks are decorated in. Those cross-chunk writes are dropped here.
 */
public class ArenaSafeThornFeature extends Feature<ThornsConfig> {
    private static final ResourceKey<Structure> ARENA =
        ResourceKey.create(Registries.STRUCTURE, Identifier.fromNamespaceAndPath(TwilightReckoning.MOD_ID, "thorn_arena"));
    private final ThornFeature thorns = new ThornFeature(ThornsConfig.CODEC);

    public ArenaSafeThornFeature() {
        super(ThornsConfig.CODEC);
    }

    @Override
    public boolean place(FeaturePlaceContext<ThornsConfig> ctx) {
        WorldGenLevel real = ctx.level();
        Structure arena = real.registryAccess().lookupOrThrow(Registries.STRUCTURE).getValue(ARENA);
        if (arena == null) {
            return thorns.place(ctx);
        }
        ChunkPos home = ChunkPos.containing(ctx.origin());
        WorldGenLevel guarded = (WorldGenLevel) Proxy.newProxyInstance(WorldGenLevel.class.getClassLoader(),
            new Class<?>[] {WorldGenLevel.class}, (proxy, method, args) -> {
                if (isSetBlock(method) && intoForeignArena(real, (BlockPos) args[0], home, arena)) {
                    return false;
                }
                try {
                    return method.invoke(real, args);
                } catch (InvocationTargetException e) {
                    throw e.getCause();
                }
            });
        return thorns.place(new FeaturePlaceContext<>(ctx.topFeature(), guarded, ctx.chunkGenerator(),
            ctx.random(), ctx.origin(), ctx.config()));
    }

    private static boolean isSetBlock(Method method) {
        return method.getName().equals("setBlock") && method.getParameterCount() >= 2;
    }

    private static boolean intoForeignArena(WorldGenLevel level, BlockPos pos, ChunkPos home, Structure arena) {
        int cx = pos.getX() >> 4;
        int cz = pos.getZ() >> 4;
        if (cx == home.x() && cz == home.z()) {
            return false;
        }
        return level.hasChunk(cx, cz) && !level.getChunk(cx, cz).getReferencesForStructure(arena).isEmpty();
    }
}
