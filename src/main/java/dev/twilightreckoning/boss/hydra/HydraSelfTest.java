package dev.twilightreckoning.boss.hydra;

import com.mojang.authlib.GameProfile;
import dev.twilightreckoning.TwilightReckoning;
import java.util.ArrayList;
import java.util.List;
import java.util.UUID;
import net.minecraft.core.BlockPos;
import net.minecraft.core.registries.Registries;
import net.minecraft.server.MinecraftServer;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.Difficulty;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.entity.EntitySpawnReason;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.item.enchantment.Enchantments;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.levelgen.Heightmap;
import net.neoforged.bus.api.SubscribeEvent;
import net.neoforged.neoforge.common.util.FakePlayerFactory;
import net.neoforged.neoforge.event.tick.ServerTickEvent;
import twilightforest.entity.boss.Hydra;
import twilightforest.entity.boss.HydraHeadContainer;
import twilightforest.init.TFEntities;

/** Headless run of the Hydra fight. Only registered with TR_SELFTEST=hydra. Logs "HYDRATEST" lines. */
public final class HydraSelfTest {
    private static int tick;
    private static Hydra boss;
    private static ServerPlayer player;
    private static boolean done;
    private static double px;
    private static double pz;
    private static double py;
    private static int ringIndex;
    private static boolean ringOn;
    private static int ringHitsBefore;

    private HydraSelfTest() {}

    private static void log(String s) {
        TwilightReckoning.LOG.info("HYDRATEST {}", s);
    }

    private static String stats() {
        return HydraFightGoal.STATS.toString();
    }

    private static HydraFightGoal goal() {
        return boss.goalSelector.getAvailableGoals().stream()
                .filter(w -> w.getGoal() instanceof HydraFightGoal)
                .map(w -> (HydraFightGoal) w.getGoal())
                .findFirst().orElse(null);
    }

    private static String heads() {
        List<String> out = new ArrayList<>();
        for (int i = 0; i < 7; i++) {
            HydraHeadContainer h = boss.hc[i];
            out.add(i + ":" + (h.isDead() ? "dead" : h.isIdle() ? "idle" : h.isAttacking() ? "atk" : "on") + "/" + h.getDamageTaken());
        }
        return String.join(" ", out);
    }

    private static void hitBody(ServerLevel level, float amount) {
        boss.invulnerableTime = 0;
        boss.body.hurtServer(level, level.damageSources().playerAttack(player), amount);
    }

    private static void placeAlongFacing(double dist) {
        double yaw = Math.toRadians(boss.getYRot());
        player.snapTo(boss.getX() - Math.sin(yaw) * dist, py, boss.getZ() + Math.cos(yaw) * dist, 0, 0);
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
        if (tick == 60) {
            server.setDifficulty(Difficulty.HARD, true);
            BlockPos at = level.getRespawnData().pos();
            level.getChunk(at);
            for (int dx = -3; dx <= 3; dx++) {
                for (int dz = -3; dz <= 3; dz++) {
                    level.setChunkForced((at.getX() >> 4) + dx, (at.getZ() >> 4) + dz, true);
                }
            }
            py = level.getHeight(Heightmap.Types.MOTION_BLOCKING_NO_LEAVES, at.getX(), at.getZ());
            px = at.getX() + 0.5;
            pz = at.getZ() + 0.5;
            int fy = (int) py;
            // Stone floor with a low wall ring at radius 22 and open air above for the necks.
            for (int dx = -23; dx <= 23; dx++) {
                for (int dz = -23; dz <= 23; dz++) {
                    boolean wall = Math.max(Math.abs(dx), Math.abs(dz)) >= 22;
                    level.setBlock(new BlockPos(at.getX() + dx, fy - 1, at.getZ() + dz), Blocks.STONE.defaultBlockState(), 2);
                    for (int dy = 0; dy < 18; dy++) {
                        level.setBlock(new BlockPos(at.getX() + dx, fy + dy, at.getZ() + dz),
                                wall && dy < 4 ? Blocks.STONE_BRICKS.defaultBlockState() : Blocks.AIR.defaultBlockState(), 2);
                    }
                }
            }
            boss = TFEntities.HYDRA.get().create(level, EntitySpawnReason.COMMAND);
            boss.snapTo(px, py, pz, 0, 0);
            boss.finalizeSpawn(level, level.getCurrentDifficultyAt(at), EntitySpawnReason.COMMAND, null);
            level.addFreshEntity(boss);
            player = FakePlayerFactory.get(level, new GameProfile(UUID.nameUUIDFromBytes(new byte[] {12}), "trhydra"));
            player.snapTo(px, py, pz + 12, 0, 0);
            log("spawned hydra y=" + py + " health=" + boss.getHealth() + " tags=" + boss.entityTags());
        }
        if (boss == null) {
            return;
        }
        int t = tick - 60;
        HydraFightGoal g = goal();
        if (player != null && !boss.isDeadOrDying()) {
            player.setHealth(player.getMaxHealth());
            player.getAbilities().invulnerable = false;
            player.setInvulnerable(false);
            player.clearFire();
            if (g != null && g.bodyPhase() && t < 4950) {
                if (t >= 3700 && t < 4300) {
                    placeAlongFacing(-8);
                } else {
                    // Front of the body; hop over the first lava ring only.
                    double r = g.ringRadius();
                    if (r > 0 && !ringOn) {
                        ringOn = true;
                        ringIndex++;
                        ringHitsBefore = HydraFightGoal.STATS.getOrDefault("hit_ring", 0);
                    } else if (r < 0 && ringOn) {
                        ringOn = false;
                        log("ring " + ringIndex + " jumped=" + (ringIndex == 1) + " hits=" + (HydraFightGoal.STATS.getOrDefault("hit_ring", 0) - ringHitsBefore));
                    }
                    placeAlongFacing(8);
                    if (ringIndex == 1 && ringOn && Math.abs(r - 8) < 2.0) {
                        player.snapTo(player.getX(), py + 1.0, player.getZ(), 0, 0);
                    }
                }
            } else {
                player.snapTo(px, py, pz + 12, 0, 0);
            }
            try {
                java.lang.reflect.Field f = net.minecraft.world.entity.Mob.class.getDeclaredField("target");
                f.setAccessible(true);
                f.set(boss, player);
            } catch (ReflectiveOperationException e) {
                boss.setTarget(player);
            }
        }
        if (t == 100) {
            log("diag goals=" + boss.goalSelector.getAvailableGoals().stream().map(w -> w.getGoal().getClass().getSimpleName() + (w.isRunning() ? "*" : "")).toList()
                    + " heads=" + heads());
        }
        if (t == 700) {
            float before = boss.getHealth();
            boss.invulnerableTime = 0;
            boss.hc[1].headEntity.hurtServer(level, level.damageSources().playerAttack(player), 16.0f);
            log("head hit: before=" + before + " after=" + boss.getHealth() + " heads=" + heads());
        }
        if (t == 1300) {
            log("phase1 stats=" + stats() + " health=" + boss.getHealth() + " heads=" + heads());
            boss.hc[2].addDamage(130);
        }
        if (t == 1320) {
            player.setItemInHand(InteractionHand.MAIN_HAND, new ItemStack(Items.DIAMOND_SWORD));
            player.getMainHandItem().enchant(level.registryAccess().lookupOrThrow(Registries.ENCHANTMENT).getOrThrow(Enchantments.FIRE_ASPECT), 2);
            float before = boss.getHealth();
            hitBody(level, 7.0f);
            log("fire hit: before=" + before + " after=" + boss.getHealth() + " burn=" + HydraFightGoal.STATS.getOrDefault("burn", 0));
            player.setItemInHand(InteractionHand.MAIN_HAND, ItemStack.EMPTY);
        }
        if (t == 1340) {
            boss.hc[0].addDamage(130);
        }
        if (t == 1500) {
            log("stumps heads=" + heads() + " stats=" + stats());
        }
        if (t == 1800) {
            log("regrow check heads=" + heads() + " regrow=" + HydraFightGoal.STATS.getOrDefault("regrow", 0)
                    + " head0Alive=" + !boss.hc[0].isDead() + " head2Dead=" + boss.hc[2].isDead() + " head0Damage=" + boss.hc[0].getDamageTaken());
            boss.setHealth(boss.getMaxHealth() * 0.48f);
        }
        if (t == 1950) {
            log("phase2 joined heads=" + heads() + " stats=" + stats());
        }
        if (t == 3000) {
            log("phase2 stats=" + stats() + " health=" + boss.getHealth() + " heads=" + heads());
            boss.setHealth(boss.getMaxHealth() * 0.32f);
            hitBody(level, 400.0f);
            log("floor probe: health=" + boss.getHealth() + " floor=" + boss.getMaxHealth() * 0.3f);
        }
        if (t == 3050) {
            for (int i = 0; i < 5; i++) {
                if (!boss.hc[i].isDead()) {
                    boss.hc[i].addDamage(400);
                }
            }
        }
        if (t >= 3060 && t < 3066) {
            player.setItemInHand(InteractionHand.MAIN_HAND, new ItemStack(Items.DIAMOND_SWORD));
            player.getMainHandItem().enchant(level.registryAccess().lookupOrThrow(Registries.ENCHANTMENT).getOrThrow(Enchantments.FIRE_ASPECT), 2);
            hitBody(level, 7.0f);
            player.setItemInHand(InteractionHand.MAIN_HAND, ItemStack.EMPTY);
        }
        if (t == 3100) {
            log("body phase=" + (g != null && g.bodyPhase()) + " heads=" + heads() + " health=" + boss.getHealth() + " stats=" + stats());
            float before = boss.getHealth();
            hitBody(level, 7.0f);
            log("body hit: before=" + before + " after=" + boss.getHealth());
        }
        if (t == 4300) {
            log("body stats=" + stats() + " health=" + boss.getHealth());
            boss.setHealth(boss.getMaxHealth() * 0.09f);
        }
        if (t == 4400) {
            log("last head: heads=" + heads() + " stats=" + stats());
        }
        if (t == 4900) {
            boss.setHealth(boss.getMaxHealth() * 0.05f);
            hitBody(level, 400.0f);
            log("last floor probe: health=" + boss.getHealth() + " floor=" + boss.getMaxHealth() * 0.03f + " stats=" + stats());
        }
        if (t == 4950) {
            boss.hc[0].addDamage(400);
        }
        if (t >= 5000 && t < 5010 && boss.isAlive()) {
            hitBody(level, 400.0f);
        }
        if (t == 5020) {
            log("END stats=" + stats() + " heads=" + heads() + " dead=" + boss.isDeadOrDying() + " health=" + boss.getHealth());
            done = true;
            server.halt(false);
        }
    }
}
