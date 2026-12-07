package dev.twilightreckoning.boss.dread;

import dev.twilightreckoning.TwilightReckoning;
import dev.twilightreckoning.boss.BossTuning;
import dev.twilightreckoning.registry.TREntities;
import java.util.ArrayList;
import java.util.List;
import java.util.Queue;
import java.util.concurrent.ConcurrentLinkedQueue;
import net.minecraft.core.BlockPos;
import net.minecraft.core.GlobalPos;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.core.registries.Registries;
import net.minecraft.resources.Identifier;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.tags.TagKey;
import net.minecraft.world.Difficulty;
import net.minecraft.world.entity.Display;
import net.minecraft.world.entity.EntitySpawnReason;
import net.minecraft.world.entity.Interaction;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.entity.BlockEntity;
import net.minecraft.world.level.chunk.LevelChunk;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.Vec3;
import net.neoforged.bus.api.SubscribeEvent;
import net.neoforged.fml.common.EventBusSubscriber;
import net.neoforged.neoforge.event.EventHooks;
import net.neoforged.neoforge.event.entity.EntityJoinLevelEvent;
import net.neoforged.neoforge.event.tick.ServerTickEvent;

/**
 * Puts the Dread in the Final Castle. The castle's boss terrace (the template at Twilight Forest's gazebo key) carries a
 * stand-in: an interaction entity tagged {@code final_castle_wip}, as Twilight Forest's own gazebo did. When that stand-in loads it is swapped for
 * Twilight Forest's own Final Castle boss spawner block, which on its own never spawns anything. Players near any block
 * in the {@code twilightreckoning:dread_spawners} tag then get what Twilight Forest's other boss spawners do: the boss
 * appears on the spawner with its home there, and the spawner breaks. The rest of the castle is left as built.
 */
@EventBusSubscriber(modid = TwilightReckoning.MOD_ID)
public final class DreadSpawner {
    public static final TagKey<Block> DREAD_SPAWNERS = TagKey.create(Registries.BLOCK,
            Identifier.fromNamespaceAndPath(TwilightReckoning.MOD_ID, "dread_spawners"));

    private record StandIn(ServerLevel level, Interaction marker) {}

    private static final Queue<StandIn> STAND_INS = new ConcurrentLinkedQueue<>();

    private DreadSpawner() {}

    /** The castle's stand-in is swapped on the next server tick, not while its chunk is still loading entities. */
    @SubscribeEvent
    public static void onJoin(EntityJoinLevelEvent event) {
        if (event.getLevel() instanceof ServerLevel level && event.getEntity() instanceof Interaction marker
                && marker.entityTags().contains(BossTuning.text(DreadRework.NAME, "stand_in_tag", "final_castle_wip"))) {
            STAND_INS.add(new StandIn(level, marker));
        }
    }

    /** Removes the stand-in and its sign and puts the boss spawner where it stood. False when it was already gone. */
    public static boolean replaceStandIn(ServerLevel level, Interaction marker) {
        if (marker.isRemoved()) {
            return false;
        }
        AABB box = marker.getBoundingBox().inflate(0.5);
        for (Display.TextDisplay sign : level.getEntitiesOfClass(Display.TextDisplay.class, box)) {
            sign.discard();
        }
        BlockPos at = marker.blockPosition();
        marker.discard();
        Identifier id = Identifier.tryParse(BossTuning.text(DreadRework.NAME, "spawner_block", "twilightforest:final_boss_boss_spawner"));
        Block spawner = id == null ? null : BuiltInRegistries.BLOCK.getValue(id);
        if (spawner == null || spawner == Blocks.AIR) {
            TwilightReckoning.LOG.warn("Dread spawner block {} not found; Final Castle stand-in at {} removed with no spawner", id, at);
            return true;
        }
        level.setBlockAndUpdate(at, spawner.defaultBlockState());
        TwilightReckoning.LOG.info("Final Castle stand-in at {} replaced with the Dread's spawner", at);
        return true;
    }

    @SubscribeEvent
    public static void onTick(ServerTickEvent.Post event) {
        for (StandIn s = STAND_INS.poll(); s != null; s = STAND_INS.poll()) {
            replaceStandIn(s.level(), s.marker());
        }
        if (event.getServer().getTickCount() % 10 != 0) {
            return;
        }
        for (ServerLevel level : event.getServer().getAllLevels()) {
            for (ServerPlayer player : level.players()) {
                if (player.isAlive() && !player.isSpectator()) {
                    spawnNear(level, player.position());
                }
            }
        }
    }

    /** Spawns a Dread from every tagged spawner within spawner range of {@code at}. Returns how many appeared. */
    public static int spawnNear(ServerLevel level, Vec3 at) {
        if (level.getDifficulty() == Difficulty.PEACEFUL) {
            return 0;
        }
        double range = BossTuning.num(DreadRework.NAME, "spawner_range", 9);
        int r = (int) Math.ceil(range);
        int x0 = (int) Math.floor(at.x) - r >> 4;
        int x1 = (int) Math.floor(at.x) + r >> 4;
        int z0 = (int) Math.floor(at.z) - r >> 4;
        int z1 = (int) Math.floor(at.z) + r >> 4;
        List<BlockPos> found = new ArrayList<>();
        for (int cx = x0; cx <= x1; cx++) {
            for (int cz = z0; cz <= z1; cz++) {
                LevelChunk chunk = level.getChunkSource().getChunkNow(cx, cz);
                if (chunk == null) {
                    continue;
                }
                for (BlockEntity be : chunk.getBlockEntities().values()) {
                    BlockPos p = be.getBlockPos();
                    if (be.getBlockState().is(DREAD_SPAWNERS) && Vec3.atCenterOf(p).distanceToSqr(at) <= range * range) {
                        found.add(p.immutable());
                    }
                }
            }
        }
        int spawned = 0;
        for (BlockPos p : found) {
            if (spawnAt(level, p)) {
                spawned++;
            }
        }
        return spawned;
    }

    /** One Dread on the spawner at {@code spawner}, homed there; the spawner breaks. Same steps as Twilight Forest's spawners. */
    static boolean spawnAt(ServerLevel level, BlockPos spawner) {
        DreadEntity dread = TREntities.DREAD.get().create(level, EntitySpawnReason.SPAWNER);
        if (dread == null) {
            return false;
        }
        BlockPos below = spawner.below();
        BlockPos stand = level.getBlockState(below).getCollisionShape(level, below).isEmpty() ? below : spawner;
        dread.snapTo(stand, level.getRandom().nextFloat() * 360.0f, 0.0f);
        EventHooks.finalizeMobSpawn(dread, level, level.getCurrentDifficultyAt(stand), EntitySpawnReason.SPAWNER, null);
        dread.setRestrictionPoint(GlobalPos.of(level.dimension(), spawner));
        if (!level.addFreshEntity(dread)) {
            return false;
        }
        level.destroyBlock(spawner, false);
        TwilightReckoning.LOG.info("Dread spawned from the Final Castle spawner at {}", spawner);
        return true;
    }
}
