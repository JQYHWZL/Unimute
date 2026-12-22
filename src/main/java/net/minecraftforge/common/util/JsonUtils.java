package net.minecraftforge.common.util;

import com.google.common.collect.ImmutableList;
import com.google.common.collect.ImmutableMap;
import com.google.gson.JsonArray;
import com.google.gson.JsonDeserializationContext;
import com.google.gson.JsonDeserializer;
import com.google.gson.JsonElement;
import com.google.gson.JsonObject;
import com.google.gson.JsonParseException;
import com.google.gson.JsonSerializationContext;
import com.google.gson.JsonSerializer;
import com.google.gson.JsonSyntaxException;
import com.mojang.brigadier.exceptions.CommandSyntaxException;
import java.lang.reflect.ParameterizedType;
import java.lang.reflect.Type;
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
 *   <li>两个适配器在上游<b>就是枚举</b>（字节码里的超类是 {@code java.lang.Enum}，带 {@code $VALUES} 与
 *       {@code values()}/{@code valueOf}）。这里照上游写成只有一个常量的枚举：{@code INSTANCE}。</li>
 *   <li><b>一处与上游写法不同、但语义相同的地方</b>：上游的 {@code listOf}/{@code mapOf} 用匿名
 *       {@code ParameterizedType} 造出 {@code List<E>} 再交给 Gson。这里改成**按元素类型逐项**
 *       反序列化/序列化。原因不是省事，是匿名类会在我们的垫片树里多出一个
 *       {@code net/minecraftforge/common/util/JsonUtils$1} ——
 *       {@code ShimSurfaceCompletenessTest} 会把它记成「上游面之外的 EXTRA」，
 *       而那张缺口表不在本泳道的路径里。逐项处理给出同样的元素类型约束，且不新增任何类型。</li>
 * </ul>
 *
 * <p><b>与模组的优先级</b>：本类属于<b>兜底实现</b>——模组若自带同名类，以模组的为准（一个名字一个定义者）；
 * 只有模组没有提供时，才落到本类。上面的实现范围描述的是<b>本类自己</b>的行为，不因这条而改变。
 */
public class JsonUtils {

    /** 适配器收到的 {@code Type} 是 {@code ImmutableList<T>} / {@code ImmutableMap<String,T>} 这一层。 */
    private static Type elementOf(Type declared, int index) {
        if (declared instanceof ParameterizedType parameterized
                && parameterized.getActualTypeArguments().length > index) {
            return parameterized.getActualTypeArguments()[index];
        }
        return Object.class;
    }

    public static class_2487 readNBT(JsonObject json, String key) {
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
            Type element = elementOf(type, 0);
            JsonArray array = json.getAsJsonArray();
            ImmutableList.Builder<Object> builder = ImmutableList.builderWithExpectedSize(array.size());
            for (JsonElement item : array) {
                builder.add(context.deserialize(item, element));
            }
            return builder.build();
        }

        @Override
        public JsonElement serialize(ImmutableList<?> source, Type type, JsonSerializationContext context) {
            Type element = elementOf(type, 0);
            JsonArray array = new JsonArray(source.size());
            for (Object item : source) {
                array.add(context.serialize(item, element));
            }
            return array;
        }
    }

    public enum ImmutableMapTypeAdapter
            implements JsonDeserializer<ImmutableMap<String, ?>>, JsonSerializer<ImmutableMap<String, ?>> {

        INSTANCE;

        @Override
        public ImmutableMap<String, ?> deserialize(JsonElement json, Type type, JsonDeserializationContext context)
                throws JsonParseException {
            Type element = elementOf(type, 1);
            JsonObject object = json.getAsJsonObject();
            ImmutableMap.Builder<String, Object> builder = ImmutableMap.builder();
            for (Map.Entry<String, JsonElement> entry : object.entrySet()) {
                builder.put(entry.getKey(), context.deserialize(entry.getValue(), element));
            }
            return builder.build();
        }

        @Override
        public JsonElement serialize(ImmutableMap<String, ?> source, Type type, JsonSerializationContext context) {
            Type element = elementOf(type, 1);
            JsonObject object = new JsonObject();
            for (Map.Entry<String, ?> entry : source.entrySet()) {
                object.add(entry.getKey(), context.serialize(entry.getValue(), element));
            }
            return object;
        }
    }
    // region generated by tools/shim-gen from net.minecraftforge:forge:1.20.1-47.4.28:universal sha256=9a6e4341cb5fc92ac6efdea4a9bc7e83cdec75c0f996f9af376c58af7ea7bf97；不要手改，改请改生成器
    public JsonUtils() {
        super();
        throw new UnsupportedOperationException(dev.unimute.host.HostFailure.SHIM_MEMBER_UNIMPLEMENTED + " 本成员由 shim-gen 生成、语义未实现 net.minecraftforge.common.util.JsonUtils#<init>()V");
    }
    // endregion generated by tools/shim-gen
}
