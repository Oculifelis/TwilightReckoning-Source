package dev.twilightreckoning.boss;

import com.mojang.serialization.Codec;
import com.mojang.serialization.MapCodec;
import com.mojang.serialization.codecs.RecordCodecBuilder;
import dev.twilightreckoning.TwilightReckoning;
import io.netty.buffer.ByteBuf;
import net.minecraft.core.particles.ParticleOptions;
import net.minecraft.core.particles.ParticleType;
import net.minecraft.core.registries.Registries;
import net.minecraft.network.RegistryFriendlyByteBuf;
import net.minecraft.network.codec.ByteBufCodecs;
import net.minecraft.network.codec.StreamCodec;
import net.neoforged.bus.api.IEventBus;
import net.neoforged.neoforge.registries.DeferredHolder;
import net.neoforged.neoforge.registries.DeferredRegister;

/**
 * Warning marker particle: vanilla's dust sprite drawn at full brightness, so warnings read the same in a dark hall as
 * in daylight. The particle type ignores the client's reduced-particle setting. No texture of its own.
 */
public record WarnDust(int color, float scale) implements ParticleOptions {
    public static final MapCodec<WarnDust> CODEC = RecordCodecBuilder.mapCodec(i -> i.group(
            Codec.INT.fieldOf("color").forGetter(WarnDust::color),
            Codec.FLOAT.fieldOf("scale").forGetter(WarnDust::scale)).apply(i, WarnDust::new));
    public static final StreamCodec<ByteBuf, WarnDust> STREAM_CODEC = StreamCodec.composite(
            ByteBufCodecs.INT, WarnDust::color, ByteBufCodecs.FLOAT, WarnDust::scale, WarnDust::new);

    public static final DeferredRegister<ParticleType<?>> TYPES = DeferredRegister.create(Registries.PARTICLE_TYPE, TwilightReckoning.MOD_ID);
    public static final DeferredHolder<ParticleType<?>, ParticleType<WarnDust>> TYPE = TYPES.register("warn_dust", () -> new ParticleType<WarnDust>(true) {
        @Override
        public MapCodec<WarnDust> codec() {
            return CODEC;
        }

        @Override
        public StreamCodec<? super RegistryFriendlyByteBuf, WarnDust> streamCodec() {
            return STREAM_CODEC;
        }
    });

    public WarnDust {
        scale = Math.max(0.01f, Math.min(4.0f, scale));
    }

    public static void register(IEventBus modBus) {
        TYPES.register(modBus);
    }

    @Override
    public ParticleType<WarnDust> getType() {
        return TYPE.get();
    }
}
