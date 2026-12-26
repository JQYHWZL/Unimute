package net.minecraftforge.common;

import net.minecraft.class_1922;
import net.minecraft.class_2246;
import net.minecraft.class_2266;
import net.minecraft.class_2302;
import net.minecraft.class_2338;
import net.minecraft.class_2356;
import net.minecraft.class_2473;
import net.minecraft.class_2523;
import net.minecraft.class_2680;

/**
 * 「这个方块是植物」的接口（对标 {@code net.minecraftforge:forge:1.20.1-47.4.28} 里同名接口）。
 *
 * <p>默认实现里的每一条 {@code instanceof} 与 {@code == Blocks.X} 都按 {@code javap -p -c} 抄。
 * 上游 jar 的字节里这些字段是 SRG 名（{@code f_276665_} 这类），先用 {@code libs/maps/mojmap-srg}
 * 折回 mojmap、再用 {@code mojmap-intermediary} 折到运行期名，得到下面的 {@code field_XXXXX}。
 *
 * <p>默认判据（与上游同序，顺序影响结果，所以不重排）：
 * <ol>
 *   <li>{@code CropBlock} 或 {@code Blocks.PITCHER_CROP} → {@link PlantType#CROP}；</li>
 *   <li>{@code SaplingBlock} 或 {@code FlowerBlock} → {@link PlantType#PLAINS}；</li>
 *   <li>{@code Blocks.DEAD_BUSH} → {@link PlantType#DESERT}；</li>
 *   <li>{@code Blocks.LILY_PAD} → {@link PlantType#WATER}；</li>
 *   <li>{@code Blocks.RED_MUSHROOM} 或 {@code Blocks.BROWN_MUSHROOM} → {@link PlantType#CAVE}；</li>
 *   <li>{@code Blocks.NETHER_WART} → {@link PlantType#NETHER}；</li>
 *   <li>其余（含 {@code Blocks.TALL_GRASS}）→ {@link PlantType#PLAINS}。</li>
 * </ol>
 *
 * <p>为什么这些 {@code ==} 值得逐条抄：模组的作物方块通常不覆写 {@code getPlantType}，直接吃这里的默认值；
 * 少一条就有一个原版植物被判成 {@code PLAINS}，种植/骨粉的判定跟着错，而且不崩、不报错。
 *
 * <p>{@link #getPlant} 是上游的抽象方法，形状原样保留：返回这个方块自己该被种出来的 {@code BlockState}。
 */
public interface IPlantable {

    default PlantType getPlantType(class_1922 level, class_2338 pos) {
        if (this instanceof class_2302 || this == class_2246.field_43228) {
            return PlantType.CROP;
        }
        if (this instanceof class_2473 || this instanceof class_2356) {
            return PlantType.PLAINS;
        }
        if (this == class_2246.field_10428) {
            return PlantType.DESERT;
        }
        if (this == class_2246.field_10588) {
            return PlantType.WATER;
        }
        if (this == class_2246.field_10559 || this == class_2246.field_10251) {
            return PlantType.CAVE;
        }
        if (this == class_2246.field_9974) {
            return PlantType.NETHER;
        }
        return PlantType.PLAINS;
    }

    /**
     * 这个方块该被种出来的形态（上游在补丁后的原版方块里实现，这里按字节码逐类推回同一行为）。
     *
     * <p>上游 47.4.28 把五个方块接上本接口各自的 {@code getPlant} 体是：
     * <ul>
     *   <li>{@code CactusBlock}（{@code class_2266}）与 {@code SugarCaneBlock}（{@code class_2523}）：
     *       {@code return this.defaultBlockState()}；</li>
     *   <li>{@code BambooStalkBlock}/{@code BushBlock}/{@code StemGrownBlock}：
     *       {@code BlockState state = level.getBlockState(pos); return state.getBlock() != this ?
     *       this.defaultBlockState() : state}。</li>
     * </ul>
     * 两条字节码只差「是否读当前位置的方块状态」这一档，所以 default 按类分两支写回同一条判据，
     * 不是另发明一套。
     */
    default class_2680 getPlant(class_1922 level, class_2338 pos) {
        if (this instanceof class_2266 || this instanceof class_2523) {
            return ((net.minecraft.class_2248) this).method_9564();
        }
        class_2680 state = level.method_8320(pos);
        if (state.method_26204() != (Object) this) {
            return ((net.minecraft.class_2248) this).method_9564();
        }
        return state;
    }
}
