package dev.twilightreckoning.registry;

import dev.twilightreckoning.TwilightReckoning;
import dev.twilightreckoning.boss.dread.DreadEntity;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.entity.MobCategory;
import net.neoforged.bus.api.IEventBus;
import net.neoforged.neoforge.event.entity.EntityAttributeCreationEvent;
import net.neoforged.neoforge.registries.DeferredHolder;
import net.neoforged.neoforge.registries.DeferredRegister;

/** Entity types this mod adds: the new bosses. */
public final class TREntities {
    public static final DeferredRegister.Entities TYPES = DeferredRegister.createEntities(TwilightReckoning.MOD_ID);

    /** The Final Castle boss. Size matches the stand-in look; it changes with the real model. */
    public static final DeferredHolder<EntityType<?>, EntityType<DreadEntity>> DREAD = TYPES.registerEntityType("dread",
            DreadEntity::new, MobCategory.MONSTER, b -> b.sized(2.4f, 3.9f).eyeHeight(2.75f).fireImmune().clientTrackingRange(10));

    public static void register(IEventBus modBus) {
        TYPES.register(modBus);
        modBus.addListener(TREntities::attributes);
    }

    private static void attributes(EntityAttributeCreationEvent event) {
        event.put(DREAD.get(), DreadEntity.attributes().build());
    }

    private TREntities() {}
}
