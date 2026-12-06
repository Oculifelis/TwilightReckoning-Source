package dev.twilightreckoning.boss.newboss;

import dev.twilightreckoning.TwilightReckoning;
import dev.twilightreckoning.boss.keeper.KeeperEntity;
import dev.twilightreckoning.boss.thorn.ThornEntity;
import net.minecraft.core.registries.Registries;
import net.minecraft.resources.Identifier;
import net.minecraft.resources.ResourceKey;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.entity.MobCategory;
import net.neoforged.bus.api.SubscribeEvent;
import net.neoforged.fml.common.EventBusSubscriber;
import net.neoforged.neoforge.event.entity.EntityAttributeCreationEvent;
import net.neoforged.neoforge.registries.RegisterEvent;

/** Entity types of the new bosses. Registered from here so the mod's main class stays untouched. */
@EventBusSubscriber(modid = TwilightReckoning.MOD_ID)
public final class TRNewBosses {
    public static EntityType<KeeperEntity> KEEPER;
    public static EntityType<ThornEntity> THORN;

    private TRNewBosses() {}

    private static <T extends net.minecraft.world.entity.Entity> ResourceKey<EntityType<?>> key(String name) {
        return ResourceKey.create(Registries.ENTITY_TYPE, Identifier.fromNamespaceAndPath(TwilightReckoning.MOD_ID, name));
    }

    @SubscribeEvent
    public static void register(RegisterEvent event) {
        event.register(Registries.ENTITY_TYPE, helper -> {
            ResourceKey<EntityType<?>> keeper = key("keeper");
            KEEPER = EntityType.Builder.of(KeeperEntity::new, MobCategory.MONSTER)
                    .sized(0.9f, 2.7f).eyeHeight(2.3f).clientTrackingRange(10).build(keeper);
            helper.register(keeper.identifier(), KEEPER);
            ResourceKey<EntityType<?>> thorn = key("thorn");
            THORN = EntityType.Builder.of(ThornEntity::new, MobCategory.MONSTER)
                    .sized(0.8f, 2.2f).eyeHeight(1.9f).clientTrackingRange(10).fireImmune().build(thorn);
            helper.register(thorn.identifier(), THORN);
        });
    }

    @SubscribeEvent
    public static void attributes(EntityAttributeCreationEvent event) {
        event.put(KEEPER, KeeperEntity.attributes().build());
        event.put(THORN, ThornEntity.attributes().build());
    }
}
