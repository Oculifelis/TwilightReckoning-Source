package dev.twilightreckoning.boss.newboss;

import dev.twilightreckoning.TwilightReckoning;
import dev.twilightreckoning.boss.BossTuning;
import dev.twilightreckoning.boss.keeper.KeeperEntity;
import net.minecraft.core.BlockPos;
import net.minecraft.core.registries.Registries;
import net.minecraft.resources.Identifier;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.tags.TagKey;
import net.minecraft.world.InteractionResult;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.Vec3;
import net.neoforged.bus.api.SubscribeEvent;
import net.neoforged.fml.common.EventBusSubscriber;
import net.neoforged.neoforge.event.entity.player.PlayerInteractEvent;

/** Game events of the new bosses: the Keeper's keepsake on its altar. */
@EventBusSubscriber(modid = TwilightReckoning.MOD_ID)
public final class NewBossEvents {
    public static final TagKey<Item> KEEPER_KEEPSAKES = TagKey.create(Registries.ITEM,
            Identifier.fromNamespaceAndPath(TwilightReckoning.MOD_ID, "keeper_keepsakes"));

    private NewBossEvents() {}

    @SubscribeEvent
    public static void onUseBlock(PlayerInteractEvent.RightClickBlock event) {
        if (event.getLevel() instanceof ServerLevel level && useKeepsake(level, event.getEntity(), event.getPos(), event.getItemStack())) {
            event.setCanceled(true);
            event.setCancellationResult(InteractionResult.SUCCESS);
        }
    }

    /** A keepsake used on or next to a living Keeper's altar ends its fight peacefully. True when it was used. */
    public static boolean useKeepsake(ServerLevel level, Player player, BlockPos clicked, ItemStack stack) {
        if (stack.isEmpty() || !stack.is(KEEPER_KEEPSAKES)) {
            return false;
        }
        Vec3 at = Vec3.atCenterOf(clicked);
        double reach = BossTuning.num(KeeperEntity.NAME, "altar_reach", 2.5);
        for (KeeperEntity keeper : level.getEntitiesOfClass(KeeperEntity.class, new AABB(clicked).inflate(64))) {
            Vec3 home = keeper.home();
            double dx = home.x - at.x;
            double dz = home.z - at.z;
            if (keeper.isAlive() && Math.sqrt(dx * dx + dz * dz) <= reach && Math.abs(home.y - at.y) <= 3) {
                if (!player.getAbilities().instabuild) {
                    stack.shrink(1);
                }
                keeper.endPeacefully(level, player);
                return true;
            }
        }
        return false;
    }
}
