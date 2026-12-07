package dev.twilightreckoning.boss.dread;

import dev.twilightreckoning.TwilightReckoning;
import java.util.List;
import net.minecraft.core.BlockPos;
import net.minecraft.resources.Identifier;
import net.minecraft.server.MinecraftServer;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.Difficulty;
import net.minecraft.world.entity.Display;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.Interaction;
import net.minecraft.world.entity.Mob;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.levelgen.Heightmap;
import net.minecraft.world.level.levelgen.structure.templatesystem.StructurePlaceSettings;
import net.minecraft.world.level.levelgen.structure.templatesystem.StructureTemplate;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.Vec3;
import net.neoforged.bus.api.SubscribeEvent;
import net.neoforged.neoforge.event.tick.ServerTickEvent;

/**
 * Headless check that the Dread comes out of Twilight Forest's Final Castle boss spawner. Only registered with
 * TR_SELFTEST=dread_spawn. Logs "DREADSPAWN" lines. The whole Final Castle is not built here: the test places
 * the boss terrace template at Twilight Forest's gazebo key (with the castle's stand-in entity) on a stone floor, checks the
 * stand-in turns into Twilight Forest's Final Castle boss spawner, and lets Twilight Forest tick it. A headless server has
 * no real player in the level's player list, so the trigger is called with a stand-in position, the same call the
 * tick hook makes for each player.
 */
public final class DreadSpawnSelfTest {
    private static int tick;
    private static boolean done;
    private static BlockPos spawner;
    private static BlockPos gazebo;
    private static int passes;
    private static int fails;

    private DreadSpawnSelfTest() {}

    private static void log(String s) {
        TwilightReckoning.LOG.info("DREADSPAWN {}", s);
    }

    private static void check(String what, boolean ok, String detail) {
        if (ok) {
            passes++;
        } else {
            fails++;
        }
        log((ok ? "PASS " : "FAIL ") + what + " " + detail);
    }

    private static List<Interaction> standIns(ServerLevel level) {
        return level.getEntitiesOfClass(Interaction.class, new AABB(gazebo).inflate(24), e -> e.entityTags().contains("final_castle_wip"));
    }

    private static List<DreadEntity> dreads(ServerLevel level) {
        return level.getEntitiesOfClass(DreadEntity.class, new AABB(spawner).inflate(48));
    }

    @SubscribeEvent
    public static void onTick(ServerTickEvent.Post event) {
        if (done) {
            return;
        }
        MinecraftServer server = event.getServer();
        ServerLevel level = server.getLevel(Level.OVERWORLD);
        if (level == null) {
            return;
        }
        tick++;
        try {
            run(server, level);
        } catch (RuntimeException e) {
            fails++;
            log("FAIL exception " + e);
            TwilightReckoning.LOG.error("DREADSPAWN exception", e);
            finish(server);
        }
    }

    private static void run(MinecraftServer server, ServerLevel level) {
        if (tick == 60) {
            server.setDifficulty(Difficulty.HARD, true);
            BlockPos at = level.getRespawnData().pos();
            for (int dx = -2; dx <= 2; dx++) {
                for (int dz = -2; dz <= 2; dz++) {
                    level.setChunkForced((at.getX() >> 4) + dx, (at.getZ() >> 4) + dz, true);
                }
            }
            int fy = level.getHeight(Heightmap.Types.MOTION_BLOCKING_NO_LEAVES, at.getX(), at.getZ());
            for (Entity e : level.getEntitiesOfClass(Entity.class, new AABB(at).inflate(64))) {
                if (e instanceof Mob) {
                    e.discard();
                }
            }
            for (int dx = -20; dx <= 20; dx++) {
                for (int dz = -20; dz <= 20; dz++) {
                    level.setBlockAndUpdate(new BlockPos(at.getX() + dx, fy - 1, at.getZ() + dz), Blocks.STONE.defaultBlockState());
                    for (int dy = 0; dy < 24; dy++) {
                        level.setBlockAndUpdate(new BlockPos(at.getX() + dx, fy + dy, at.getZ() + dz), Blocks.AIR.defaultBlockState());
                    }
                }
            }
            // The boss terrace template at Twilight Forest's gazebo key, with the stand-in entity the castle places.
            gazebo = new BlockPos(at.getX() - 4, fy, at.getZ() - 4);
            StructureTemplate template = level.getStructureManager().getOrCreate(Identifier.fromNamespaceAndPath("twilightforest", "final_castle/temp/gazebo"));
            boolean placed = template.placeInWorld(level, gazebo, gazebo, new StructurePlaceSettings(), level.getRandom(), 2);
            List<Interaction> marks = standIns(level);
            int signs = level.getEntitiesOfClass(Display.TextDisplay.class, new AABB(gazebo).inflate(24)).size();
            check("terrace_replaces_gazebo", template.getSize().getX() == 31 && template.getSize().getZ() == 31, "size=" + template.getSize());
            check("tf_stand_in_placed", placed && marks.size() == 1,
                    "placed=" + placed + " size=" + template.getSize() + " standIns=" + marks.size() + " signs=" + signs);
            if (marks.size() == 1) {
                spawner = marks.get(0).blockPosition();
            }
        }
        if (tick == 70) {
            if (spawner == null) {
                finish(server);
                return;
            }
            var be = level.getBlockEntity(spawner);
            int signs = level.getEntitiesOfClass(Display.TextDisplay.class, new AABB(gazebo).inflate(24)).size();
            check("stand_in_swapped", standIns(level).isEmpty() && signs == 0, "standIns=" + standIns(level).size() + " signs=" + signs);
            check("tf_spawner_placed", be != null && be.getClass().getSimpleName().equals("FinalBossSpawnerBlockEntity")
                    && level.getBlockState(spawner).is(DreadSpawner.DREAD_SPAWNERS), "block=" + level.getBlockState(spawner) + " be=" + be);
        }
        if (tick == 100 && spawner != null) {
            // Twilight Forest ticked its spawner for 40 ticks with nobody near; nothing may have come out.
            check("no_spawn_without_player", dreads(level).isEmpty(), "dreads=" + dreads(level).size());
            int far = DreadSpawner.spawnNear(level, Vec3.atCenterOf(spawner).add(20, 0, 0));
            check("no_spawn_out_of_range", far == 0 && dreads(level).isEmpty() && level.getBlockState(spawner).is(DreadSpawner.DREAD_SPAWNERS),
                    "spawned=" + far + " dreads=" + dreads(level).size());
            int near = DreadSpawner.spawnNear(level, Vec3.atCenterOf(spawner).add(5, -1, 3));
            List<DreadEntity> ds = dreads(level);
            check("spawn_in_range", near == 1 && ds.size() == 1, "spawned=" + near + " dreads=" + ds.size());
            check("spawner_broken", level.getBlockState(spawner).isAir(), "block=" + level.getBlockState(spawner));
            if (ds.size() == 1) {
                DreadEntity d = ds.get(0);
                check("home_on_spawner", d.getRestrictionPoint() != null && d.getRestrictionPoint().pos().equals(spawner)
                        && d.isRestrictionPointValid(level.dimension()), "home=" + d.getRestrictionPoint() + " spawner=" + spawner);
                check("stands_on_floor", Math.abs(d.getY() - spawner.getY()) <= 1.01 && d.position().distanceTo(Vec3.atBottomCenterOf(spawner)) < 1.5,
                        "pos=" + d.position());
            }
            int again = DreadSpawner.spawnNear(level, Vec3.atCenterOf(spawner));
            check("only_once", again == 0 && dreads(level).size() == 1, "again=" + again + " dreads=" + dreads(level).size());
        }
        if (tick == 120 || tick > 200) {
            List<DreadEntity> ds = dreads(level);
            boolean fight = ds.size() == 1 && DreadRework.goal(ds.get(0)) != null;
            check("fight_goal_on", fight, "dreads=" + ds.size());
            check("alive_after_ticks", ds.size() == 1 && ds.get(0).isAlive(), "dreads=" + ds.size());
            finish(server);
        }
    }

    private static void finish(MinecraftServer server) {
        done = true;
        log("END passes=" + passes + " fails=" + fails);
        server.halt(false);
    }
}
