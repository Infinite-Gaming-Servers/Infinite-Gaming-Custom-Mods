package com.infinitecommunications.bridge.tabs;

import java.util.ArrayList;
import java.util.List;
import java.util.function.BiConsumer;
import java.util.function.Function;

import net.minecraft.network.FriendlyByteBuf;
import net.minecraft.network.chat.Component;

public record PacketCodec<T>(BiConsumer<FriendlyByteBuf, T> encoder, Function<FriendlyByteBuf, T> decoder) {
    public static final PacketCodec<Integer> VAR_INT = of(FriendlyByteBuf::writeVarInt, FriendlyByteBuf::readVarInt);
    public static final PacketCodec<Long> VAR_LONG = of(FriendlyByteBuf::writeVarLong, FriendlyByteBuf::readVarLong);
    public static final PacketCodec<Boolean> BOOL = of(FriendlyByteBuf::writeBoolean, FriendlyByteBuf::readBoolean);
    public static final PacketCodec<String> STRING_UTF8 = of(FriendlyByteBuf::writeUtf, FriendlyByteBuf::readUtf);
    public static final PacketCodec<Component> COMPONENT = of(FriendlyByteBuf::writeComponent, FriendlyByteBuf::readComponent);

    public static <T> PacketCodec<T> of(BiConsumer<FriendlyByteBuf, T> encoder, Function<FriendlyByteBuf, T> decoder) {
        return new PacketCodec<>(encoder, decoder);
    }

    public static <T> PacketCodec<T> unit(T value) {
        return of((buffer, unused) -> {}, buffer -> value);
    }

    public static PacketCodec<String> stringUtf8(int maximumLength) {
        return of((buffer, value) -> buffer.writeUtf(value, maximumLength), buffer -> buffer.readUtf(maximumLength));
    }

    public void encode(FriendlyByteBuf buffer, T value) {
        encoder.accept(buffer, value);
    }

    public T decode(FriendlyByteBuf buffer) {
        return decoder.apply(buffer);
    }

    public PacketCodec<List<T>> list(int maximumSize) {
        return of((buffer, values) -> {
            if (values.size() > maximumSize) {
                throw new IllegalArgumentException("Packet list exceeds its size limit");
            }
            buffer.writeVarInt(values.size());
            values.forEach(value -> encode(buffer, value));
        }, buffer -> {
            int count = buffer.readVarInt();
            if (count < 0 || count > maximumSize) {
                throw new IllegalArgumentException("Invalid packet list size");
            }
            List<T> values = new ArrayList<>(count);
            for (int i = 0; i < count; i++) {
                values.add(decode(buffer));
            }
            return values;
        });
    }
}
