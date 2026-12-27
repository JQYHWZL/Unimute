package net.minecraftforge.registries;

import net.minecraft.class_2680;

/**
 * 上游 {@code GameData$BlockCallbacks$1}：方块状态 id 映射的查找实现。
 *
 * <p>上游在 {@code getId} 里先判 {@code Object2IntMap#containsKey}，命中给 id，否则给 {@code -1}；
 * 原版 {@code IdMapper#method_10206} 用同一个映射且其默认返回值就是 {@code -1}（{@code javap -c} 已核），
 * 因此直接转调父类即同一份语义，不另存一张表。
 */
class GameData$BlockCallbacks$1 extends GameData.ClearableObjectIntIdentityMap<class_2680> {

    @SuppressWarnings("unused")
    private final GameData.BlockCallbacks outer;

    GameData$BlockCallbacks$1(GameData.BlockCallbacks outer) {
        this.outer = outer;
    }

    /** 上游成员名是 {@code getId(BlockState)}（不是原版 {@code IdMapper#method_10206} 的覆盖）。 */
    public int getId(class_2680 state) {
        return super.method_10206(state);
    }
}
