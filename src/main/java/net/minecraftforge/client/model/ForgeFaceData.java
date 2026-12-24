package net.minecraftforge.client.model;

import com.google.gson.JsonElement;
import com.google.gson.JsonParseException;
import com.mojang.datafixers.util.Either;
import com.mojang.serialization.Codec;
import com.mojang.serialization.JsonOps;
import com.mojang.serialization.codecs.RecordCodecBuilder;
import java.util.function.Function;
import net.minecraft.class_5699;

/**
 * 烘焙模型的面额外数据（对标 Forge 1.20.1 / 47.4.28 {@code net.minecraftforge.client.model.ForgeFaceData}，
 * 成员按 {@code javap -p -c} 逐条对齐）。
 *
 * <p>上游是 {@code record ForgeFaceData(int color, int blockLight, int skyLight, boolean ambientOcclusion,
 * boolean calculateNormals)}。{@code DEFAULT} 为 {@code (-1, 0, 0, true, false)}；{@code COLOR} 是
 * 「整数或十六进制串」二选一的 codec（串按 16 进制 {@code Long.parseLong} 再截成 int）；{@code CODEC} 用
 * {@code RecordCodecBuilder} 把五个字段按上游的键名与默认值组装；{@code read(JsonElement, ForgeFaceData)}
 * 在 null 时返回兜底值、否则按 {@code CODEC} 解析。
 *
 * <p><b>实现了</b>：整份数据面 + 三个静态成员 + {@code read}（与上游字节逐条对上）。
 * <b>没实现</b>：无。
 *
 * <p><b>与模组的优先级</b>：本类属于<b>兜底实现</b>——模组若自带同名类，以模组的为准（一个名字一个定义者）；
 * 只有模组没有提供时，才落到本类。
 */
public record ForgeFaceData(int color, int blockLight, int skyLight, boolean ambientOcclusion,
        boolean calculateNormals) {

    public static final ForgeFaceData DEFAULT = new ForgeFaceData(-1, 0, 0, true, false);

    public static final Codec<Integer> COLOR = new class_5699.class_6495<>(Codec.INT, Codec.STRING)
            .xmap(either -> either.map(Function.identity(), string -> (int) Long.parseLong(string, 16)),
                    value -> Either.right(Integer.toHexString(value)));

    public static final Codec<ForgeFaceData> CODEC = RecordCodecBuilder.create(instance -> instance.group(
            COLOR.optionalFieldOf("color", -1).forGetter(ForgeFaceData::color),
            Codec.intRange(0, 15).optionalFieldOf("block_light", 0).forGetter(ForgeFaceData::blockLight),
            Codec.intRange(0, 15).optionalFieldOf("sky_light", 0).forGetter(ForgeFaceData::skyLight),
            Codec.BOOL.optionalFieldOf("ambient_occlusion", true).forGetter(ForgeFaceData::ambientOcclusion),
            Codec.BOOL.optionalFieldOf("calculate_normals", false).forGetter(ForgeFaceData::calculateNormals))
            .apply(instance, ForgeFaceData::new));

    public ForgeFaceData(int color, int blockLight, int skyLight, boolean ambientOcclusion) {
        this(color, blockLight, skyLight, ambientOcclusion, false);
    }

    public static ForgeFaceData read(JsonElement json, ForgeFaceData defaultValue) throws JsonParseException {
        if (json == null) {
            return defaultValue;
        }
        return CODEC.parse(JsonOps.INSTANCE, json).getOrThrow(false, error -> {
        });
    }
}
