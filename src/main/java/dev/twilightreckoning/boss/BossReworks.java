package dev.twilightreckoning.boss;

import dev.twilightreckoning.TwilightReckoning;
import dev.twilightreckoning.boss.lich.LichRework;
import dev.twilightreckoning.boss.naga.NagaRework;
import java.util.ArrayList;
import java.util.List;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.resources.Identifier;
import net.minecraft.tags.DamageTypeTags;
import net.minecraft.world.entity.Mob;
import net.neoforged.bus.api.SubscribeEvent;
import net.neoforged.neoforge.event.AddServerReloadListenersEvent;
import net.neoforged.neoforge.event.entity.EntityJoinLevelEvent;
import net.neoforged.neoforge.event.entity.living.LivingIncomingDamageEvent;
import net.neoforged.neoforge.event.level.ExplosionEvent;

/** Hub for every boss rework: swaps goals when a boss joins a level, gates damage, loads tuning. */
public final class BossReworks {
    private static final List<BossRework<?>> ALL = new ArrayList<>();

    static {
        ALL.add(new LichRework());
        ALL.add(new NagaRework());
        ALL.add(new dev.twilightreckoning.boss.minoshroom.MinoshroomRework());
        ALL.add(new dev.twilightreckoning.boss.hydra.HydraRework());
        ALL.add(new dev.twilightreckoning.boss.knightphantom.KnightPhantomRework());
        ALL.add(new dev.twilightreckoning.boss.urghast.UrGhastRework());
        ALL.add(new dev.twilightreckoning.boss.alphayeti.AlphaYetiRework());
        ALL.add(new dev.twilightreckoning.boss.snowqueen.SnowQueenRework());
    }

    private BossReworks() {}

    public static void add(BossRework<?> rework) {
        ALL.add(rework);
    }

    @SuppressWarnings({"unchecked", "rawtypes"})
    @SubscribeEvent
    public static void onJoin(EntityJoinLevelEvent event) {
        if (event.getLevel().isClientSide() || !(event.getEntity() instanceof Mob mob)) {
            return;
        }
        Identifier id = BuiltInRegistries.ENTITY_TYPE.getKey(mob.getType());
        for (BossRework rework : ALL) {
            if (rework.target().equals(id)) {
                rework.apply(mob);
            }
        }
    }

    @SubscribeEvent
    public static void onDamage(LivingIncomingDamageEvent event) {
        if (event.getSource().is(DamageTypeTags.BYPASSES_INVULNERABILITY)) {
            return;
        }
        if (event.getEntity().entityTags().contains(LichRework.TAG_UNTOUCHABLE)) {
            event.setCanceled(true);
        }
    }

    /** The phylactery is a tagged end crystal; it breaks without blowing up the tower. */
    @SubscribeEvent
    public static void onExplosion(ExplosionEvent.Start event) {
        if (event.getExplosion().getDirectSourceEntity() != null
                && event.getExplosion().getDirectSourceEntity().entityTags().contains(LichRework.TAG_PHYLACTERY)) {
            event.setCanceled(true);
        }
    }

    @SubscribeEvent
    public static void onReload(AddServerReloadListenersEvent event) {
        event.addListener(BossTuning.ID, new BossTuning());
        event.addListener(dev.twilightreckoning.world.PaletteManager.ID, new dev.twilightreckoning.world.PaletteManager());
        TwilightReckoning.LOG.debug("Boss tuning listener added");
    }
}
