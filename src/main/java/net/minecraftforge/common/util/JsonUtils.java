package net.minecraftforge.common.util;

import com.google.common.collect.ImmutableList;
import com.google.common.collect.ImmutableMap;
import com.google.common.reflect.TypeToken;
import com.google.gson.JsonDeserializationContext;
import com.google.gson.JsonDeserializer;
import com.google.gson.JsonElement;
import com.google.gson.JsonParseException;
import com.google.gson.JsonSerializationContext;
import com.google.gson.JsonSerializer;
import com.google.gson.JsonSyntaxException;
import com.mojang.brigadier.exceptions.CommandSyntaxException;
import java.lang.reflect.ParameterizedType;
import java.lang.reflect.Type;
import java.util.List;
import java.util.Map;
import net.minecraft.class_2487;
import net.minecraft.class_2522;
import net.minecraft.class_3518;

/**
 * JSON 与 NBT 的桥，以及两个「不可变集合」的 Gson 适配器
 * （对标 Forge 1.20.1 / 47.4.x 的 {@code net.minecraftforge.common.util.JsonUtils}）。
 *
 * <p>upstream: {@code forge-1.20.1-47.4.28-universal.jar}，
 * {@code javap -p -c '…JsonUtils'} 逐条对照。
 *
 * <p><b>上游语义与实现范围</b>
 * <ul>
 *   <li>{@link #readNBT} 照上游字节还原：键是字符串值时
 *       {@code TagParser.parseTag(GsonHelper.getAsString(json, key))}，捕捉
 *       {@code CommandSyntaxException} 并改抛 {@code JsonSyntaxException("Malformed NBT tag", cause)}；
 *       <b>键不是字符串值时返回 {@code null}（不抛）</b>——这是上游行为，不是我们的宽松。
 *       成员名走 SRG→intermediary 两跳：{@code m_13900_}→{@code class_3518.method_15294}（isStringValue）、
 *       {@code m_13906_}→{@code class_3518.method_15265}（getAsString）、
 *       {@code m_129359_}→{@code class_2522.method_10718}（parseTag）。</li>
 *   <li>两个适配器在上游<b>就是枚举</b>（{@code ImmutableListTypeAdapter extends java.lang.Enum<…>}，
 *       字节码里的超类是 {@code java.lang.Enum}，且带 {@code $VALUES} 与 {@code values()}/{@code valueOf}）。
 *       这里照上游写成只有一个常量的枚举：{@code INSTANCE}。</li>
 *   <li>{@code listOf}/{@code mapOf} 两个私有助手返回带元素类型的 {@code TypeToken}，
 *       让 Gson 按元素类型反序列化——上游同样只有 {@code (Ljava/lang/reflect/Type;)Lcom/google/common/reflect/TypeToken;}
 *       这一条私有方法。</li>
 * </ul>
 */
public class JsonUtils {

    private static <E> TypeToken<List<E>> listOf(Type element) {
        return of(parameterized(List.class, element));
    }

    private static <E> TypeToken<Map<String, E>> mapOf(Type element) {
        return of(parameterized(Map.class, String.class, element));
    }

    @SuppressWarnings("unchecked")
    private static <T> TypeToken<T> of(Type type) {
        return (TypeToken<T>) TypeToken.of(type);
    }

    private static Type parameterized(Type raw, Type... arguments) {
        return new ParameterizedType() {
            @Override
            public Type[] getActualTypeArguments() {
                return arguments.clone();
            }

            @Override
            public Type getRawType() {
                return raw;
            }

            @Override
            public Type getOwnerType() {
                return null;
            }
        };
    }

    /** 适配器收到的 {@code Type} 是 {@code ImmutableList<T>} 这一层，元素类型取它的第一个实参。 */
    private static Type elementOf(Type declared) {
        if (declared instanceof ParameterizedType parameterized && parameterized.getActualTypeArguments().length == 1) {
            return parameterized.getActualTypeArguments()[0];
        }
        return Object.class;
    }

    public static class_2487 readNBT(com.google.gson.JsonObject json, String key) {
        if (class_3518.method_15294(json, key)) {
            try {
                return class_2522.method_10718(class_3518.method_15265(json, key));
            } catch (CommandSyntaxException malformed) {
                throw new JsonSyntaxException("Malformed NBT tag", malformed);
            }
        }
        return null;
    }

    public enum ImmutableListTypeAdapter
            implements JsonDeserializer<ImmutableList<?>>, JsonSerializer<ImmutableList<?>> {

        INSTANCE;

        @Override
        public ImmutableList<?> deserialize(JsonElement json, Type type, JsonDeserializationContext context)
                throws JsonParseException {
            return ImmutableList.copyOf(context.<List<?>>deserialize(json, listOf(elementOf(type)).getType()));
        }

        @Override
        public JsonElement serialize(ImmutableList<?> source, Type type, JsonSerializationContext context) {
            return context.serialize(source, listOf(elementOf(type)).getType());
        }
    }

    public enum ImmutableMapTypeAdapter
            implements JsonDeserializer<ImmutableMap<String, ?>>, JsonSerializer<ImmutableMap<String, ?>> {

        INSTANCE;

        @Override
        public ImmutableMap<String, ?> deserialize(JsonElement json, Type type, JsonDeserializationContext context)
                throws JsonParseException {
            return ImmutableMap.copyOf(context.<Map<String, ?>>deserialize(json, mapOf(elementOf(type)).getType()));
        }

        @Override
        public JsonElement serialize(ImmutableMap<String, ?> source, Type type, JsonSerializationContext context) {
            return context.serialize(source, mapOf(elementOf(type)).getType());
        }
    }
}
