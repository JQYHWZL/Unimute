package net.neoforged.neoforge.client.model.geometry;

/**
 * NeoForge 1.21.1 的 {@code net.neoforged.neoforge.client.model.geometry.IGeometryLoader}。
 *
 * <p>上游签名为 {@code IGeometryLoader<T extends IUnbakedGeometry<T>>}，方法 {@code T read(JsonObject,
 * JsonDeserializationContext)}。1.20.1 的几何体系没移植（{@code IUnbakedGeometry} 缺席），因此这里去掉泛型上界，
 * 只保留 {@code ModelEvent.RegisterGeometryLoaders} 引用它所需的类型与 {@code read} 方法。
 */
public interface IGeometryLoader<T> {

    T read(com.google.gson.JsonObject jsonObject, com.google.gson.JsonDeserializationContext deserializationContext)
            throws com.google.gson.JsonParseException;
}
