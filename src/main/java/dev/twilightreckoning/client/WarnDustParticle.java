package dev.twilightreckoning.client;

import dev.twilightreckoning.TwilightReckoning;
import dev.twilightreckoning.boss.WarnDust;
import net.minecraft.client.multiplayer.ClientLevel;
import net.minecraft.client.particle.DustParticle;
import net.minecraft.client.particle.SpriteSet;
import net.minecraft.core.particles.DustParticleOptions;
import net.minecraft.util.LightCoordsUtil;
import net.neoforged.api.distmarker.Dist;
import net.neoforged.bus.api.SubscribeEvent;
import net.neoforged.fml.common.EventBusSubscriber;
import net.neoforged.neoforge.client.event.RegisterParticleProvidersEvent;

/** Boss warning dot: vanilla dust, full glow, true colour, short life so a mark never lingers after its hit. */
@EventBusSubscriber(modid = TwilightReckoning.MOD_ID, value = Dist.CLIENT)
public final class WarnDustParticle extends DustParticle {
    private WarnDustParticle(ClientLevel level, double x, double y, double z, WarnDust options, SpriteSet sprites) {
        super(level, x, y, z, 0, 0, 0, new DustParticleOptions(options.color(), options.scale()), sprites);
        float shade = this.random.nextFloat() * 0.1F + 0.9F;
        this.rCol = ((options.color() >> 16) & 0xFF) / 255.0F * shade;
        this.gCol = ((options.color() >> 8) & 0xFF) / 255.0F * shade;
        this.bCol = (options.color() & 0xFF) / 255.0F * shade;
        this.xd = 0;
        this.yd = 0;
        this.zd = 0;
        this.lifetime = 9 + this.random.nextInt(4);
        this.setSpriteFromAge(sprites);
    }

    @Override
    public int getLightCoords(float partialTick) {
        return LightCoordsUtil.FULL_BRIGHT;
    }

    @SubscribeEvent
    public static void onProviders(RegisterParticleProvidersEvent event) {
        event.registerSpriteSet(WarnDust.TYPE.get(), sprites -> (options, level, x, y, z, xa, ya, za, random)
                -> new WarnDustParticle(level, x, y, z, options, sprites));
    }
}
