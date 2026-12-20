package net.minecraftforge.client.model.generators;

import com.google.gson.JsonObject;

/**
 * 上游 Forge 47.4.28 的 {@code net.minecraftforge.client.model.generators.IGeneratedBlockState}：
 * 「能吐出一段 blockstate JSON」的东西（{@code BlockStateProvider} 的产物都要实现它）。
 *
 * <h2>语料引用</h2>
 *
 * <p>45 件语料里本接口是**类型引用**；形状按基线 MEMBER 行：只有 {@code toJson()Lcom/google/gson/JsonObject;}。
 *
 * <p><b>实现了</b>：接口本身。<b>没实现</b>：无（接口没有默认体）。
 */
public interface IGeneratedBlockState {

    JsonObject toJson();
}
