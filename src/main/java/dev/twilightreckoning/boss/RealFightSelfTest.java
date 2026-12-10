package dev.twilightreckoning.boss;

import com.mojang.authlib.GameProfile;
import dev.twilightreckoning.TwilightReckoning;
import dev.twilightreckoning.boss.dread.DreadSpawner;
import dev.twilightreckoning.boss.lich.LichFightGoal;
import dev.twilightreckoning.boss.lich.LichRework;
import dev.twilightreckoning.boss.newboss.NewBossEntity;
import dev.twilightreckoning.boss.newboss.StructureBossSpawns;
import java.io.PrintWriter;
import java.lang.reflect.Field;
import java.lang.reflect.Method;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.Comparator;
import java.util.List;
import java.util.UUID;
import net.minecraft.core.BlockPos;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.resources.Identifier;
import net.minecraft.server.MinecraftServer;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.util.ProblemReporter;
import net.minecraft.world.Difficulty;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.EntitySpawnReason;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.Mob;
import net.minecraft.world.entity.ai.goal.WrappedGoal;
import net.minecraft.world.entity.boss.enderdragon.EndCrystal;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.levelgen.Heightmap;
import net.minecraft.world.level.levelgen.structure.BoundingBox;
import net.minecraft.world.level.storage.TagValueInput;
import net.minecraft.world.level.storage.TagValueOutput;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.Vec3;
import net.neoforged.bus.api.SubscribeEvent;
import net.neoforged.neoforge.common.util.FakePlayerFactory;
import net.neoforged.neoforge.event.tick.ServerTickEvent;
import dev.twilightreckoning.boss.snowqueen.SnowQueenFightGoal;
import dev.twilightreckoning.boss.snowqueen.SnowQueenRework;
import net.minecraft.world.entity.projectile.arrow.AbstractArrow;
import twilightforest.entity.boss.AlphaYeti;
import twilightforest.entity.boss.Hydra;
import twilightforest.entity.boss.HydraHeadContainer;
import twilightforest.entity.boss.SnowQueen;
import twilightforest.entity.boss.Lich;
import twilightforest.entity.projectile.LichBolt;

/**
 * Headless fight of every boss through its normal spawn path: Twilight Forest's own boss spawner (spawnMyBoss), the
 * Final Castle spawner hook for the Dread, and the structure spawn for the new bosses. A player stand-in that can be
 * hurt and targeted deals real player damage; for the Lich it breaks the shield with real player-owned Lich bolts.
 * Checks per boss: the fight goal runs, hits land in every health third (so phase changes never leave it
 * untouchable), and a forced untouchable tag is gone after a save and reload. Registered with TR_SELFTEST=real_fight
 * (all bosses) or real_fight:naga,lich (a list). Logs "SELFTEST PASS/FAIL" lines and writes realfight.log.
 */
public final class RealFightSelfTest {
    private static final String[] ALL = {"lich", "naga", "minoshroom", "hydra", "knight_phantom", "ur_ghast", "alpha_yeti",
            "snow_queen", "dread", "keeper", "thorn", "bog_brute"};
    private static final int R = 24;

    private final List<String> bosses;
    private int index = -1;
    private int tick;
    private int stageTick;
    private boolean done;
    private int passes;
    private int fails;
    private PrintWriter out;
    private ServerPlayer player;
    private BlockPos centre;
    private int floorY;

    // per-boss state
    private String name;
    private EntityType<?> type;
    private Mob boss;
    private int targetTicks;
    private int runningTicks;
    private boolean naturalTarget;
    private final boolean[] band = new boolean[3];
    private int hits;
    private int landed;
    private boolean reloaded;
    private int reloadAt = -1;
    private boolean guardChecked;
    private int guardAt = -1;
    private int guardTries;
    private int untouchRun;
    private int maxUntouchRun;
    private boolean ended;
    private int endedAt;
    private int seenAlive;
    // Lich only
    private LichBolt bolt;
    private int shieldBrokenAt = -1;
    private int boltsAfterShield;
    private int deflected;
    private int maxOurPhase;
    private final boolean[] landedInPhase = new boolean[5];
    private int tpInvisTicks;
    private int redBeforeP3;
    private int plainBeforeP3;
    private boolean redInP3;
    // Snow Queen only
    private int wardHits;
    private int wardLanded;
    private int afterWardLanded;
    // Alpha Yeti only
    private AbstractArrow arrow;
    private int arrowsFired;
    private int arrowsLanded;
    private boolean firstArrowLanded;
    private int diedAt = -1;
    private int lastJumps;
    private int ownFade;

    public RealFightSelfTest(List<String> bosses) {
        this.bosses = bosses;
    }

    /** "real_fight" runs every boss; "real_fight:lich,naga" runs the named ones. */
    public static RealFightSelfTest of(String arg) {
        int colon = arg.indexOf(':');
        List<String> list = colon < 0 ? List.of(ALL) : List.of(arg.substring(colon + 1).split(","));
        return new RealFightSelfTest(list);
    }

    private void log(String s) {
        TwilightReckoning.LOG.info("REALFIGHT {}", s);
        if (out != null) {
            out.println("t=" + tick + " " + s);
            out.flush();
        }
    }

    private void check(boolean ok, String what, String detail) {
        if (ok) {
            passes++;
        } else {
            fails++;
        }
        TwilightReckoning.LOG.info("SELFTEST {} realfight {} {} {}", ok ? "PASS" : "FAIL", name, what, detail);
        if (out != null) {
            out.println("t=" + tick + " " + (ok ? "PASS " : "FAIL ") + name + " " + what + " " + detail);
            out.flush();
        }
    }

    @SubscribeEvent
    public void onTick(ServerTickEvent.Post event) {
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
        } catch (Exception e) {
            fails++;
            TwilightReckoning.LOG.error("SELFTEST FAIL realfight exception", e);
            log("FAIL exception " + e);
            finish(server);
        }
    }

    private void run(MinecraftServer server, ServerLevel level) throws Exception {
        if (tick < 60) {
            return;
        }
        if (tick == 60) {
            out = new PrintWriter(Files.newBufferedWriter(Path.of("realfight.log")));
            server.setDifficulty(Difficulty.HARD, true);
            centre = level.getRespawnData().pos();
            for (int dx = -4; dx <= 4; dx++) {
                for (int dz = -4; dz <= 4; dz++) {
                    level.setChunkForced((centre.getX() >> 4) + dx, (centre.getZ() >> 4) + dz, true);
                }
            }
            floorY = level.getHeight(Heightmap.Types.MOTION_BLOCKING_NO_LEAVES, centre.getX(), centre.getZ());
            player = FakePlayerFactory.get(level, new GameProfile(UUID.nameUUIDFromBytes(new byte[] {31}), "trfight"));
            // A FakePlayer starts invulnerable, and Mob.getTarget() drops invulnerable targets; a real player is not.
            player.setInvulnerable(false);
            player.getAbilities().invulnerable = false;
            // In the level, so boss attacks that look for nearby players find and hit it, as they would a real player.
            player.snapTo(centre.getX() + 0.5, floorY, centre.getZ() + 0.5, 0, 0);
            level.addNewPlayer(player);
            // a FakePlayer never ticks its connection, so mark its client loaded or every hit on it is refused
            player.connection.markClientLoaded();
            log("bosses=" + bosses);
            nextBoss(server, level);
            return;
        }
        stageTick++;
        if (boss == null) {
            nextBoss(server, level);
            return;
        }
        tickBoss(level);
        if (ended && stageTick - endedAt > 40 || stageTick > limit()) {
            if (!ended) {
                log(name + " time limit reached hp=" + boss.getHealth() + "/" + boss.getMaxHealth());
            }
            summarise();
            nextBoss(server, level);
        }
    }

    private int limit() {
        return switch (name) {
            case "hydra" -> 2100;
            case "knight_phantom", "ur_ghast", "lich" -> 4800;
            default -> 3600;
        };
    }

    // ---------------------------------------------------------------- stages

    private void nextBoss(MinecraftServer server, ServerLevel level) throws Exception {
        clearArena(level);
        index++;
        if (index >= bosses.size()) {
            finish(server);
            return;
        }
        name = bosses.get(index);
        stageTick = 0;
        targetTicks = runningTicks = hits = landed = 0;
        naturalTarget = reloaded = guardChecked = ended = false;
        bossHitsOnPlayer = unwarned = warnLogs = 0;
        shortestWarn = Integer.MAX_VALUE;
        reloadAt = guardAt = -1;
        guardTries = untouchRun = maxUntouchRun = endedAt = seenAlive = strayLogs = 0;
        java.util.Arrays.fill(band, false);
        java.util.Arrays.fill(landedInPhase, false);
        bolt = null;
        shieldBrokenAt = -1;
        boltsAfterShield = deflected = maxOurPhase = tpInvisTicks = lastJumps = ownFade = 0;
        redBeforeP3 = plainBeforeP3 = wardHits = wardLanded = afterWardLanded = arrowsFired = arrowsLanded = 0;
        redInP3 = firstArrowLanded = false;
        arrow = null;
        diedAt = -1;
        boss = spawn(level);
        check(boss != null, "spawned_by_normal_path", boss == null ? "nothing appeared" : "at " + boss.blockPosition()
                + " goals=" + boss.goalSelector.getAvailableGoals().stream().map(w -> w.getPriority() + ":" + w.getGoal().getClass().getSimpleName()).toList());
        if (boss != null) {
            type = boss.getType();
        }
    }

    private Mob spawn(ServerLevel level) throws Exception {
        BlockPos sp = new BlockPos(centre.getX(), floorY, centre.getZ());
        switch (name) {
            case "keeper", "thorn", "bog_brute" -> {
                StructureBossSpawns.Entry entry = StructureBossSpawns.ENTRIES.stream().filter(e -> e.name().equals(name)).findFirst().orElseThrow();
                Method m = StructureBossSpawns.class.getDeclaredMethod("spawn", ServerLevel.class, StructureBossSpawns.Entry.class, BoundingBox.class);
                m.setAccessible(true);
                return (Mob) m.invoke(null, level, entry, new BoundingBox(sp.getX() - 8, floorY - 2, sp.getZ() - 8, sp.getX() + 8, floorY + 6, sp.getZ() + 8));
            }
            case "dread" -> {
                level.setBlockAndUpdate(sp, block("twilightforest:final_boss_boss_spawner").defaultBlockState());
                int n = DreadSpawner.spawnNear(level, Vec3.atCenterOf(sp));
                level.setBlockAndUpdate(sp, Blocks.AIR.defaultBlockState());
                return n == 0 ? null : nearest(level, BuiltInRegistries.ENTITY_TYPE.getValue(Identifier.parse("twilightreckoning:dread")));
            }
            default -> {
                level.setBlockAndUpdate(sp, block("twilightforest:" + name + "_boss_spawner").defaultBlockState());
                Object be = level.getBlockEntity(sp);
                Method m = findMethod(be.getClass(), "spawnMyBoss");
                m.setAccessible(true);
                Object ok = m.invoke(be, level);
                if (!level.getBlockState(sp).isAir()) {
                    level.setBlockAndUpdate(sp, Blocks.AIR.defaultBlockState());
                }
                log(name + " spawnMyBoss returned " + ok);
                return nearest(level, BuiltInRegistries.ENTITY_TYPE.getValue(Identifier.parse("twilightforest:" + name)));
            }
        }
    }

    private static Block block(String id) {
        return BuiltInRegistries.BLOCK.getValue(Identifier.parse(id));
    }

    private static Method findMethod(Class<?> c, String n) throws NoSuchMethodException {
        for (Class<?> k = c; k != null; k = k.getSuperclass()) {
            for (Method m : k.getDeclaredMethods()) {
                if (m.getName().equals(n) && m.getParameterCount() == 1) {
                    return m;
                }
            }
        }
        throw new NoSuchMethodException(n);
    }

    private Mob nearest(ServerLevel level, EntityType<?> t) {
        Vec3 c = Vec3.atCenterOf(centre.atY(floorY));
        return level.getEntitiesOfClass(Mob.class, new AABB(c, c).inflate(64), m -> m.getType() == t && m.isAlive()
                        && !(m instanceof Lich l && l.isShadowClone()))
                .stream().min(Comparator.comparingDouble(m -> m.distanceToSqr(c))).orElse(null);
    }

    private void clearArena(ServerLevel level) {
        for (int dx = -R; dx <= R; dx++) {
            for (int dz = -R; dz <= R; dz++) {
                boolean wall = Math.max(Math.abs(dx), Math.abs(dz)) == R;
                for (int dy = 1; dy <= 3; dy++) {
                    level.setBlock(new BlockPos(centre.getX() + dx, floorY - dy, centre.getZ() + dz), Blocks.STONE.defaultBlockState(), 2);
                }
                for (int dy = 0; dy < 32; dy++) {
                    BlockState s = wall && dy < 3 ? Blocks.STONE_BRICKS.defaultBlockState() : Blocks.AIR.defaultBlockState();
                    level.setBlock(new BlockPos(centre.getX() + dx, floorY + dy, centre.getZ() + dz), s, 2);
                }
            }
        }
        Vec3 c = Vec3.atCenterOf(centre.atY(floorY));
        for (Entity e : level.getEntitiesOfClass(Entity.class, new AABB(c, c).inflate(80), e -> !(e instanceof Player))) {
            e.discard();
        }
    }

    // ---------------------------------------------------------------- one boss

    private void tickBoss(ServerLevel level) throws Exception {
        if (ended) {
            return;
        }
        if (boss.isRemoved() || boss.isDeadOrDying()) {
            Mob next = nearest(level, type);
            if (next != null && "knight_phantom".equals(name)) {
                log(name + " one down, next hp=" + next.getHealth());
                boss = next;
            } else {
                log(name + " fight over: " + (boss.isDeadOrDying() ? "died" : "removed") + " after " + stageTick + " ticks");
                if (boss.isDeadOrDying()) {
                    diedAt = stageTick;
                }
                ended = true;
                endedAt = stageTick;
                return;
            }
        }
        Vec3 bp = boss.position();
        double ang = stageTick * 0.01;
        double px = Math.max(centre.getX() - R + 2, Math.min(centre.getX() + R - 2, bp.x + Math.cos(ang) * 6));
        double pz = Math.max(centre.getZ() - R + 2, Math.min(centre.getZ() + R - 2, bp.z + Math.sin(ang) * 6));
        player.snapTo(px, floorY, pz, 0, 0);
        player.lookAt(net.minecraft.commands.arguments.EntityAnchorArgument.Anchor.EYES, boss.getEyePosition());
        player.setHealth(player.getMaxHealth());
        // a FakePlayer does not tick, so its hurt cooldown never runs out by itself
        player.invulnerableTime = 0;

        // Target: retaliation on a real hit first (as for a real player), then set it like a nearby-player scan would.
        LivingEntity target = boss.getTarget();
        if (target == player && !naturalTarget && stageTick < 60) {
            naturalTarget = true;
            log(name + " took the player as target after being hit (tick " + stageTick + ")");
        }
        if (target != player && stageTick >= 40) {
            boss.setTarget(player);
        }
        WrappedGoal fight = fightGoal(boss);
        if (boss.getTarget() == player) {
            targetTicks++;
            if (fight != null && fight.isRunning()) {
                runningTicks++;
            }
        }
        boolean untouch = boss.entityTags().contains(LichRework.TAG_UNTOUCHABLE);
        untouchRun = untouch ? untouchRun + 1 : 0;
        maxUntouchRun = Math.max(maxUntouchRun, untouchRun);
        if (untouchRun > 40 && untouchRun % 20 == 0) {
            hitCrystals(level);
        }
        if (stageTick % 50 == 0) {
            log(String.format("%s state hp=%.1f/%.0f target=%s goal=%s running=%s untouch=%s pos=%.1f,%.1f,%.1f%s", name, boss.getHealth(), boss.getMaxHealth(),
                    boss.getTarget() == player ? "player" : String.valueOf(boss.getTarget()), fight == null ? "none" : fight.getGoal().getClass().getSimpleName(),
                    fight != null && fight.isRunning(), untouch, bp.x, bp.y, bp.z, boss instanceof Lich l ? lichState(l)
                    : boss instanceof twilightforest.entity.boss.SnowQueen q ? " tfPhase=" + q.getCurrentPhase() + " summonsLeft=" + q.getSummonsRemaining() : ""));
        }
        if (boss instanceof Lich lich) {
            tickLich(level, lich);
        }
        if (boss instanceof AlphaYeti yeti) {
            tickArrow(level, yeti);
        }
        if (stageTick >= 20 && stageTick % 12 == 0 && !(boss instanceof Lich l && l.getShieldStrength() > 0)) {
            hit(level);
        }
        if (!reloaded && landed >= 2 && reloadAt < 0 && !untouch) {
            reload(level);
        }
        if (reloaded && reloadAt >= 0 && stageTick - reloadAt == 3) {
            check(!boss.entityTags().contains(LichRework.TAG_UNTOUCHABLE), "untouchable_cleared_on_reload", "tags=" + boss.entityTags());
            WrappedGoal g = fightGoal(boss);
            check(g != null, "fight_goal_back_after_reload", "");
        }
        if (reloaded && reloadAt >= 0 && stageTick - reloadAt == 60) {
            check(landed > landedAtReload, "damageable_after_reload", "landed since reload=" + (landed - landedAtReload));
        }
        if (boss instanceof NewBossEntity && reloaded && !guardChecked && stageTick - reloadAt > 80) {
            guardCheck();
        }
    }

    private int landedAtReload;
    private int strayLogs;

    // warning check: every boss hit on the player must follow a red warning of at least the minimum length
    private int bossHitsOnPlayer;
    private int unwarned;
    private int shortestWarn = Integer.MAX_VALUE;
    private int warnLogs;

    /** How long the attacker's red warning ran before this hit, or -1 if none was live within 40 ticks. */
    private static long warnedFor(Telegraph.Run r, long now) {
        if (r == null) {
            return -1;
        }
        long best = -1;
        long[][] runs = {{r.start, r.last}, {r.prevStart, r.prevLast}};
        for (long[] run : runs) {
            if (run[0] == Long.MIN_VALUE || run[0] > now || now - run[1] > 40) {
                continue;
            }
            best = Math.max(best, Math.min(now, run[1] + 3) - run[0]);
        }
        return best;
    }

    private Entity bossOf(Entity attacker) {
        if (attacker instanceof net.neoforged.neoforge.entity.PartEntity<?> part) {
            attacker = part.getParent();
        }
        if (attacker == null || boss == null) {
            return null;
        }
        return attacker == boss || attacker.getType() == boss.getType() ? attacker : null;
    }

    /** The mod or Twilight Forest code that dealt the hit, for the log. */
    private static String origin() {
        StringBuilder b = new StringBuilder();
        int n = 0;
        for (StackTraceElement f : Thread.currentThread().getStackTrace()) {
            String c = f.getClassName();
            if ((c.startsWith("twilightforest.") || c.startsWith("dev.twilightreckoning.")) && !c.contains("RealFightSelfTest") && n++ < 5) {
                b.append(c.substring(c.lastIndexOf('.') + 1)).append('.').append(f.getMethodName()).append(':').append(f.getLineNumber()).append(' ');
            }
        }
        return b.toString();
    }

    private void checkWarned(net.neoforged.neoforge.event.entity.living.LivingIncomingDamageEvent e) {
        net.minecraft.world.damagesource.DamageSource src = e.getSource();
        Entity attacker = bossOf(src.getEntity());
        if (attacker == null) {
            attacker = bossOf(src.getDirectEntity());
        }
        if (attacker == null) {
            return;
        }
        ServerLevel level = (ServerLevel) player.level();
        long now = level.getGameTime();
        long warned = Math.max(warnedFor(Telegraph.run(attacker), now), warnedFor(Telegraph.run(level), now));
        double raw = e.getAmount() / (src.scalesWithDifficulty() ? 1.5 : 1.0);
        int min = raw >= Telegraph.bigHitDamage(name) ? Telegraph.minBigWarn(name) : Telegraph.minWarn(name);
        bossHitsOnPlayer++;
        shortestWarn = (int) Math.min(shortestWarn, warned);
        if (warned < min) {
            unwarned++;
            if (warnLogs++ < 12) {
                log(name + " UNWARNED hit " + src.getMsgId() + " raw=" + String.format("%.1f", raw) + " warned=" + warned + " min=" + min
                        + " from=" + src.getEntity() + " direct=" + src.getDirectEntity() + " via " + origin());
            }
        }
    }

    /** Runs last, after every handler that cancels hits the fight does not deal, so only hits that land are judged. */
    @SubscribeEvent(priority = net.neoforged.bus.api.EventPriority.LOWEST)
    public void onPlayerHurt(net.neoforged.neoforge.event.entity.living.LivingIncomingDamageEvent e) {
        if (player != null && e.getEntity() == player && boss != null) {
            checkWarned(e);
        }
    }

    @SubscribeEvent
    public void onIncoming(net.neoforged.neoforge.event.entity.living.LivingIncomingDamageEvent e) {
        if (boss != null && e.getEntity() == boss && e.getSource().getEntity() != player && strayLogs++ < 40) {
            log(name + " hurt by " + e.getSource().getMsgId() + " from " + e.getSource().getEntity() + " amount=" + e.getAmount()
                    + " at " + boss.blockPosition() + " block=" + boss.level().getBlockState(boss.blockPosition()));
        }
    }

    /** Counts real arrow damage on the Alpha Yeti. */
    @SubscribeEvent
    public void onDamaged(net.neoforged.neoforge.event.entity.living.LivingDamageEvent.Post e) {
        if (boss != null && e.getEntity() == boss && arrow != null && e.getSource().getDirectEntity() == arrow && e.getHealthDamage() > 0) {
            arrowsLanded++;
            if (arrowsFired == 1) {
                firstArrowLanded = true;
            }
            log(name + " arrow " + arrowsFired + " landed for " + e.getHealthDamage() + " hp=" + boss.getHealth());
            arrow.discard();
            arrow = null;
        }
    }

    /**
     * Fires a real player-owned arrow at the Alpha Yeti from 3 blocks off. The first one flies before any other hit,
     * which is when Twilight Forest's yeti would shrug it off.
     */
    private void tickArrow(ServerLevel level, AlphaYeti yeti) {
        if (arrow != null && (arrow.isRemoved() || arrow.tickCount > 30)) {
            log(name + " arrow " + arrowsFired + " missed or was shrugged off");
            arrow.discard();
            arrow = null;
        }
        if (arrow != null || arrowsFired >= 6 || stageTick < 10 || (stageTick - 10) % 40 != 0) {
            return;
        }
        Vec3 c = yeti.getBoundingBox().getCenter();
        Vec3 from = c.add(3.5, 0.5, 0);
        AbstractArrow a = (AbstractArrow) EntityType.ARROW.create(level, EntitySpawnReason.TRIGGERED);
        if (a == null) {
            return;
        }
        a.setOwner(player);
        a.setPos(from.x, from.y, from.z);
        Vec3 d = c.subtract(from);
        a.shoot(d.x, d.y, d.z, 2.5f, 0f);
        yeti.invulnerableTime = 0;
        level.addFreshEntity(a);
        arrow = a;
        arrowsFired++;
        log(name + " arrow " + arrowsFired + " fired, tired=" + yeti.isTired() + " hp=" + yeti.getHealth());
    }

    private void hit(ServerLevel level) {
        float before = boss.getHealth();
        float frac = before / boss.getMaxHealth();
        float amount = Math.max(4.0f, boss.getMaxHealth() * 0.04f);
        boss.invulnerableTime = 0;
        hits++;
        boolean warded = boss.entityTags().contains(SnowQueenRework.TAG_WARD);
        if (boss instanceof Hydra h) {
            // A player goes for the heads; with no head up, the body.
            Entity part = h.body;
            for (HydraHeadContainer c : h.hc) {
                if (!c.isDead() && c.headEntity != null) {
                    part = c.headEntity;
                    break;
                }
            }
            player.lookAt(net.minecraft.commands.arguments.EntityAnchorArgument.Anchor.EYES, part.getBoundingBox().getCenter());
            part.hurtServer(level, level.damageSources().playerAttack(player), amount);
        } else {
            boss.hurtServer(level, level.damageSources().playerAttack(player), amount);
        }
        if (boss instanceof Lich) {
            log("lich hit ourPhase=" + ourPhase() + " before=" + before + " after=" + boss.getHealth() + " tags=" + boss.entityTags());
        }
        if (boss instanceof SnowQueen) {
            if (warded) {
                wardHits++;
                if (boss.getHealth() < before) {
                    wardLanded++;
                }
            } else if (wardHits > 0 && boss.getHealth() < before) {
                afterWardLanded++;
            }
        }
        if (boss.getHealth() < before) {
            landed++;
            band[frac > 0.66f ? 0 : frac > 0.33f ? 1 : 2] = true;
            if (boss instanceof Lich) {
                int p = ourPhase();
                if (p >= 0 && p < landedInPhase.length) {
                    landedInPhase[p] = true;
                }
            }
        }
    }

    private void hitCrystals(ServerLevel level) {
        Vec3 c = boss.position();
        for (EndCrystal crystal : level.getEntitiesOfClass(EndCrystal.class, new AABB(c, c).inflate(48))) {
            log(name + " untouchable for " + untouchRun + " ticks, player hits crystal at " + crystal.blockPosition() + " tags=" + crystal.entityTags());
            crystal.hurtServer(level, level.damageSources().playerAttack(player), 6.0f);
        }
    }

    /** Save the boss (with the untouchable tag forced on where the boss uses it), drop it, and load it back the way a chunk load does. */
    private void reload(ServerLevel level) {
        // The Hydra never uses the untouchable tag, so it is reloaded as it stands.
        if (!"hydra".equals(name)) {
            boss.addTag(LichRework.TAG_UNTOUCHABLE);
        }
        TagValueOutput output = TagValueOutput.createWithContext(ProblemReporter.DISCARDING, level.registryAccess());
        boolean saved = boss.save(output);
        CompoundTag tag = output.buildResult();
        boss.discard();
        Entity loaded = EntityType.create(TagValueInput.create(ProblemReporter.DISCARDING, level.registryAccess(), tag), level, EntitySpawnReason.LOAD).orElse(null);
        boolean added = loaded != null && level.addFreshEntity(loaded);
        check(saved && added && loaded instanceof Mob, "reloaded", "saved=" + saved + " added=" + added);
        reloaded = true;
        reloadAt = stageTick;
        landedAtReload = landed;
        if (loaded instanceof Mob m) {
            boss = m;
        }
    }

    /** New bosses drop the untouchable tag by themselves whenever their fight is not in a move that holds it. */
    private void guardCheck() {
        if (guardAt < 0) {
            boss.addTag(LichRework.TAG_UNTOUCHABLE);
            guardAt = stageTick;
            guardTries++;
            return;
        }
        if (stageTick - guardAt < 3) {
            return;
        }
        boolean cleared = !boss.entityTags().contains(LichRework.TAG_UNTOUCHABLE);
        if (cleared || guardTries >= 5) {
            check(cleared, "stray_untouchable_tag_dropped", "tries=" + guardTries);
            guardChecked = true;
        }
        guardAt = -1;
    }

    // ---------------------------------------------------------------- Lich

    private String lichState(Lich l) {
        return " ourPhase=" + ourPhase() + " tfPhase=" + l.getPhase() + " shield=" + l.getShieldStrength() + " minions=" + l.getMinionsToSummon()
                + " tpInvis=" + l.getTeleportInvisibility() + " stats=" + LichFightGoal.STATS;
    }

    private int ourPhase() {
        WrappedGoal g = fightGoal(boss);
        if (g == null) {
            return -1;
        }
        try {
            Field f = LichFightGoal.class.getDeclaredField("phase");
            f.setAccessible(true);
            return f.getInt(g.getGoal());
        } catch (ReflectiveOperationException e) {
            return -1;
        }
    }

    private void tickLich(ServerLevel level, Lich lich) {
        int op = ourPhase();
        maxOurPhase = Math.max(maxOurPhase, op);
        // Twilight Forest's phase 3 is what turns its boss bar red and starts the angry particles.
        if (op >= 1 && op < 3 && lich.getShieldStrength() <= 0 && !lich.isDeadOrDying()) {
            if (lich.getPhase() == 3) {
                if (redBeforeP3++ < 5) {
                    log("lich TF phase 3 (red bar) in our phase " + op);
                }
            } else {
                plainBeforeP3++;
            }
        }
        if (op == 3 && lich.getPhase() == 3) {
            redInP3 = true;
        }
        // The fight's own jump also fades the Lich for 12 ticks; only fades outside a jump count as TF teleports.
        int jumps = LichFightGoal.STATS.getOrDefault("jump", 0);
        if (jumps != lastJumps) {
            lastJumps = jumps;
            ownFade = 13;
        }
        if (ownFade > 0) {
            ownFade--;
        } else if (lich.getTeleportInvisibility() > 0) {
            tpInvisTicks++;
            log(String.format("lich teleport fade %d at %.1f,%.1f,%.1f home=%s target=%s stats=%s", lich.getTeleportInvisibility(), lich.getX(), lich.getY(), lich.getZ(),
                    lich.getRestrictionPoint() == null ? null : lich.getRestrictionPoint().pos(), lich.getTarget(), LichFightGoal.STATS));
        }
        if (shieldBrokenAt < 0 && lich.getShieldStrength() <= 0) {
            shieldBrokenAt = stageTick;
            log("lich shield broken by player bolts at " + stageTick);
        }
        if (bolt != null) {
            if (bolt.getOwner() instanceof Lich) {
                if (shieldBrokenAt >= 0) {
                    deflected++;
                    log("lich bolt deflected back after the shield (tfPhase=" + lich.getPhase() + ")");
                }
                bolt.discard();
                bolt = null;
            } else if (bolt.isRemoved() || bolt.tickCount > 40) {
                bolt.discard();
                bolt = null;
            }
        }
        boolean shielded = lich.getShieldStrength() > 0;
        if (bolt == null && stageTick > 30 && (shielded ? stageTick % 15 == 0 : stageTick % 50 == 0)) {
            Vec3 eye = lich.getEyePosition();
            Vec3 from = eye.add(3, 0, 0);
            bolt = new LichBolt(level, player);
            bolt.setPos(from.x, from.y, from.z);
            Vec3 d = eye.subtract(from);
            bolt.shoot(d.x, d.y, d.z, 0.8f, 0f);
            level.addFreshEntity(bolt);
            if (!shielded) {
                boltsAfterShield++;
            }
        }
    }

    // ---------------------------------------------------------------- results

    private static WrappedGoal fightGoal(Mob m) {
        for (WrappedGoal w : m.goalSelector.getAvailableGoals()) {
            Class<?> c = w.getGoal().getClass();
            if (c.getName().startsWith("dev.twilightreckoning.") && c.getSimpleName().endsWith("FightGoal")) {
                return w;
            }
        }
        return null;
    }

    private void summarise() {
        if (boss == null) {
            return;
        }
        log(name + " summary: targetTicks=" + targetTicks + " goalRunning=" + runningTicks + " naturalTarget=" + naturalTarget + " hits=" + hits
                + " landed=" + landed + " bands=" + band[0] + "/" + band[1] + "/" + band[2] + " maxUntouchRun=" + maxUntouchRun
                + " hp=" + boss.getHealth() + "/" + boss.getMaxHealth());
        boolean lich = "lich".equals(name);
        double share = targetTicks == 0 ? 0 : (double) runningTicks / targetTicks;
        check(runningTicks > 0 && (!lich || share > 0.9), "fight_goal_runs", String.format("running %d of %d targeted ticks (%.0f%%)", runningTicks, targetTicks, share * 100));
        check(landed > 0, "player_damage_lands", "landed " + landed + " of " + hits);
        if (!"hydra".equals(name) && !"knight_phantom".equals(name)) {
            check(band[0] && band[1] && band[2], "damageable_in_every_health_third", "bands=" + band[0] + "/" + band[1] + "/" + band[2]);
        }
        check(maxUntouchRun <= 600, "never_stuck_untouchable", "longest untouchable run " + maxUntouchRun + " ticks");
        check(reloaded, "reload_done", "");
        check(unwarned == 0, "warned_before_every_hit", "boss hits on player=" + bossHitsOnPlayer + " unwarned=" + unwarned
                + " shortest warning=" + (bossHitsOnPlayer == 0 ? "-" : String.valueOf(shortestWarn)) + " min=" + Telegraph.minWarn(name) + "/" + Telegraph.minBigWarn(name));
        if (lich) {
            check(shieldBrokenAt >= 0, "lich_shield_broken_by_player_bolts", "at " + shieldBrokenAt);
            check(maxOurPhase >= 3, "lich_reaches_phase_3", "max phase " + maxOurPhase);
            // The skull is unhurtable by design while its phylactery stands; the player ends it by breaking the phylactery.
            boolean skullEnded = LichFightGoal.STATS.getOrDefault("phylactery_broken", 0) > 0;
            check(landedInPhase[1] && landedInPhase[2] && landedInPhase[3] && skullEnded, "lich_damageable_in_each_phase",
                    "p1=" + landedInPhase[1] + " p2=" + landedInPhase[2] + " p3=" + landedInPhase[3] + " skullEndedByPhylactery=" + skullEnded);
            check(boss.isDeadOrDying() || boss.isRemoved(), "lich_killed", "hp=" + boss.getHealth());
            check(deflected == 0 && boltsAfterShield > 0, "lich_no_deflection_after_shield", "bolts=" + boltsAfterShield + " deflected=" + deflected);
            check(tpInvisTicks <= 10, "lich_no_tf_teleports", "teleport fade ticks=" + tpInvisTicks + " stats=" + LichFightGoal.STATS);
            check(redBeforeP3 == 0 && plainBeforeP3 > 0, "lich_bar_not_red_before_phase_3", "red ticks=" + redBeforeP3 + " plain ticks=" + plainBeforeP3);
            check(redInP3, "lich_bar_red_in_phase_3", "");
        }
        if ("hydra".equals(name)) {
            check(dev.twilightreckoning.boss.hydra.HydraFightGoal.STATS.getOrDefault("stay_down", 0) > 0, "hydra_low_heads_stay_down",
                    "stay_down=" + dev.twilightreckoning.boss.hydra.HydraFightGoal.STATS.getOrDefault("stay_down", 0));
            check(diedAt > 0 && diedAt <= 1800, "hydra_killed_in_target", "died at " + diedAt + " (target 1800) stats=" + dev.twilightreckoning.boss.hydra.HydraFightGoal.STATS);
        }
        if ("snow_queen".equals(name)) {
            int up = SnowQueenFightGoal.STATS.getOrDefault("ward_up", 0);
            check(up > 0 && wardHits > 0 && wardLanded == 0, "snow_queen_summon_ward_blocks_hits",
                    "ward_up=" + up + " hits in ward=" + wardHits + " landed in ward=" + wardLanded);
            check(SnowQueenFightGoal.STATS.getOrDefault("ward_down", 0) > 0 && afterWardLanded > 0, "snow_queen_vulnerable_after_ward",
                    "landed after ward=" + afterWardLanded);
            int starts = SnowQueenFightGoal.STATS.entrySet().stream().filter(en -> en.getKey().startsWith("start_")).mapToInt(java.util.Map.Entry::getValue).sum();
            check(starts > 0, "snow_queen_rework_attacks_seen", "stats=" + SnowQueenFightGoal.STATS);
        }
        if ("alpha_yeti".equals(name)) {
            check(arrowsLanded > 0 && firstArrowLanded, "alpha_yeti_arrows_hurt", "fired=" + arrowsFired + " landed=" + arrowsLanded + " first landed=" + firstArrowLanded);
        }
    }

    private void finish(MinecraftServer server) {
        if (done) {
            return;
        }
        done = true;
        TwilightReckoning.LOG.info("REALFIGHT DONE passes={} fails={}", passes, fails);
        if (out != null) {
            out.println("DONE passes=" + passes + " fails=" + fails);
            out.close();
        }
        server.halt(false);
    }
}
