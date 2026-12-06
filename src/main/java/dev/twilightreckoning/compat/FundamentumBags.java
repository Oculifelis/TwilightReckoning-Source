package dev.twilightreckoning.compat;

import com.fundamentum.bossbag.BagDef;
import com.fundamentum.bossbag.BossBags;
import dev.twilightreckoning.TwilightReckoning;
import java.lang.reflect.Method;
import java.util.List;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.resources.Identifier;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.item.ItemEntity;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.gamerules.GameRules;
import net.neoforged.bus.api.EventPriority;
import net.neoforged.neoforge.common.NeoForge;
import net.neoforged.neoforge.event.entity.living.LivingDropsEvent;
import twilightforest.entity.boss.BaseTFBoss;

/**
 * Boss bags through Fundamentum. Only loaded when Fundamentum is present; nothing else in the mod names this class's
 * imports.
 *
 * <p>Which bosses get a bag, the bag item and what it holds are data: {@code data/twilightreckoning/fundamentum/boss_bags/}
 * names each boss (Twilight Forest's and this mod's own) and its table under {@code data/twilightreckoning/loot_table/boss_bag/}. Fundamentum's own handling would
 * put the boss's loot into the bag; here the bag comes on top. The bags are left before Fundamentum looks at the drops, so
 * it sees them as already left and keeps its hands off Twilight Forest's loot and XP.
 */
public final class FundamentumBags {
    private static Method shouldSpawnLoot;

    private FundamentumBags() {}

    public static void register() {
        try {
            shouldSpawnLoot = BaseTFBoss.class.getDeclaredMethod("shouldSpawnLoot", ServerLevel.class);
            shouldSpawnLoot.setAccessible(true);
        } catch (ReflectiveOperationException | RuntimeException e) {
            shouldSpawnLoot = null;
            TwilightReckoning.LOG.warn("Boss bags: could not read Twilight Forest's loot check, every death counts", e);
        }
        NeoForge.EVENT_BUS.addListener(EventPriority.HIGHEST, FundamentumBags::onDrops);
        TwilightReckoning.LOG.info("Boss bags on (Fundamentum)");
    }

    private static boolean isOurs(Entity e) {
        Identifier id = BuiltInRegistries.ENTITY_TYPE.getKey(e.getType());
        return "twilightforest".equals(id.getNamespace()) || TwilightReckoning.MOD_ID.equals(id.getNamespace());
    }

    /** Whether Twilight Forest itself counts this death for loot (shadow clones and early Knight Phantoms do not). */
    private static boolean countsForLoot(ServerLevel level, LivingEntity boss) {
        if (!(boss instanceof BaseTFBoss) || shouldSpawnLoot == null) {
            return true;
        }
        try {
            return (Boolean) shouldSpawnLoot.invoke(boss, level);
        } catch (ReflectiveOperationException | RuntimeException e) {
            return true;
        }
    }

    private static void onDrops(LivingDropsEvent event) {
        LivingEntity boss = event.getEntity();
        if (!(boss.level() instanceof ServerLevel level) || !isOurs(boss) || BossBags.leftBags(boss)) {
            return;
        }
        BagDef def = BossBags.def(boss);
        if (def == null || !level.getGameRules().get(GameRules.MOB_DROPS) || !countsForLoot(level, boss)) {
            return;
        }
        Entity killer = event.getSource().getEntity();
        List<ServerPlayer> takers = BossBags.takers(level, boss, killer);
        // XP 0: the boss's own XP falls as usual, the bag only holds its table.
        if (!BossBags.leave(level, boss, takers, 0)) {
            // Nobody to own one: a single loose bag where the boss fell.
            ItemEntity loose = new ItemEntity(level, boss.getX(), boss.getY() + 0.5, boss.getZ(), BossBags.bag(boss.getType(), 0));
            loose.setUnlimitedLifetime();
            loose.setInvulnerable(true);
            level.addFreshEntity(loose);
        }
    }

    /** For the self test: whether this boss type has a bag entry. */
    public static boolean hasBag(EntityType<?> type) {
        return BossBags.def(type) != null;
    }

    /** For the self test: rolls a fresh bag of {@code type} for {@code player} without giving anything. */
    public static List<ItemStack> roll(ServerLevel level, ServerPlayer player, EntityType<?> type) {
        return BossBags.roll(level, player, BossBags.bag(type, 0));
    }

    /** For the self test: whether this stack is a Fundamentum boss bag of {@code type}. */
    public static boolean isBagOf(ItemStack stack, EntityType<?> type) {
        return BossBags.boss(stack) == type;
    }
}
