package dev.twilightreckoning.boss.newboss;

import dev.twilightreckoning.TwilightReckoning;
import dev.twilightreckoning.boss.bogbrute.BogBruteEntity;
import dev.twilightreckoning.boss.keeper.KeeperEntity;
import dev.twilightreckoning.boss.thorn.ThornEntity;
import net.minecraft.core.registries.Registries;
import net.minecraft.resources.Identifier;
import net.minecraft.resources.ResourceKey;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.entity.MobCategory;
import dev.twilightreckoning.TRConfig;
import net.neoforged.bus.api.IEventBus;
import net.neoforged.neoforge.event.entity.EntityAttributeCreationEvent;
import net.neoforged.neoforge.registries.RegisterEvent;

/** Entity types of the new bosses. Each one is registered only while its config switch is on. */
public final class TRNewBosses {
    public static EntityType<KeeperEntity> KEEPER;
    public static EntityType<ThornEntity> THORN;
    public static EntityType<BogBruteEntity> BOG_BRUTE;

    private TRNewBosses() {}

    private static <T extends net.minecraft.world.entity.Entity> ResourceKey<EntityType<?>> key(String name) {
        return ResourceKey.create(Registries.ENTITY_TYPE, Identifier.fromNamespaceAndPath(TwilightReckoning.MOD_ID, name));
    }

    public static void register(IEventBus modBus) {
        modBus.addListener(TRNewBosses::registerTypes);
        modBus.addListener(TRNewBosses::attributes);
    }

    private static void registerTypes(RegisterEvent event) {
        event.register(Registries.ENTITY_TYPE, helper -> {
            if (TRConfig.KEEPER.getAsBoolean()) {
                ResourceKey<EntityType<?>> keeper = key("keeper");
                KEEPER = EntityType.Builder.of(KeeperEntity::new, MobCategory.MONSTER)
                        .sized(0.9f, 2.7f).eyeHeight(2.3f).clientTrackingRange(10).build(keeper);
                helper.register(keeper.identifier(), KEEPER);
            }
            if (TRConfig.THORN.getAsBoolean()) {
                ResourceKey<EntityType<?>> thorn = key("thorn");
                THORN = EntityType.Builder.of(ThornEntity::new, MobCategory.MONSTER)
                        .sized(1.0f, 2.8f).eyeHeight(2.55f).clientTrackingRange(10).fireImmune().build(thorn);
                helper.register(thorn.identifier(), THORN);
            }
            if (TRConfig.BOG_BRUTE.getAsBoolean()) {
                ResourceKey<EntityType<?>> brute = key("bog_brute");
                BOG_BRUTE = EntityType.Builder.of(BogBruteEntity::new, MobCategory.MONSTER)
                        .sized(2.2f, 3.4f).eyeHeight(3.1f).clientTrackingRange(10).fireImmune().build(brute);
                helper.register(brute.identifier(), BOG_BRUTE);
            }
        });
    }

    private static void attributes(EntityAttributeCreationEvent event) {
        if (KEEPER != null) {
            event.put(KEEPER, KeeperEntity.attributes().build());
        }
        if (THORN != null) {
            event.put(THORN, ThornEntity.attributes().build());
        }
        if (BOG_BRUTE != null) {
            event.put(BOG_BRUTE, BogBruteEntity.attributes().build());
        }
    }
}
