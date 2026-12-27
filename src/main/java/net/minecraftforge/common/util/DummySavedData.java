package net.minecraftforge.common.util;

import net.minecraft.class_18;
import net.minecraft.class_2487;

/**
 * 上游 Forge 47.4.28 的 {@code net.minecraftforge.common.util.DummySavedData}：
 * 一个「不写盘」的 {@code SavedData} 占位实例（上游单例 {@code DUMMY}，{@code save} 返回 null，
 * 表示没有内容要落到 {@code data/} 里）。
 */
public class DummySavedData extends class_18 {

    public static final DummySavedData DUMMY = new DummySavedData();

    private DummySavedData() {
    }

    @Override
    public class_2487 method_75(class_2487 compound) {
        return null;
    }
}
