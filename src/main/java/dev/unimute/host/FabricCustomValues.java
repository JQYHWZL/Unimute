package dev.unimute.host;

import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;
import dev.unimute.check.ExplicitAbstain;
import dev.unimute.failure.Refusals;
import java.util.ArrayList;
import java.util.Collections;
import java.util.Iterator;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import net.fabricmc.loader.api.metadata.CustomValue;

/**
 * {@code fabric.mod.json} 的 {@code custom} 段的运行时视图：把 Jackson 的 JSON 树包成上游
 * {@link CustomValue} 接口。
 *
 * <p>为什么要有这一层：{@code ModMetadata.getCustomValue(...)} 此前恒抛
 * {@code SHIM_MEMBER_UNIMPLEMENTED}（{@code containsCustomValue} 恒 {@code false}），modmenu 一读就拒绝；
 * 而 fabric-api 的 indigo 也按 custom 键（{@code fabric-renderer-indigo:force_compatibility} 等）分支。
 * 数据来自制品自带的 {@code fabric.mod.json}（内层优先），不在别处另编一份。
 */
public final class FabricCustomValues {

    private static final ObjectMapper JSON = new ObjectMapper();

    private FabricCustomValues() {}

    /**
     * 从 fabric.mod.json 字节里取 {@code custom} 段；没有这一段（或根本没有这份描述符）时返回空表——不编造键值。
     *
     * <p>两个「缺失即空表」的守卫是 {@code fabric.mod.json} 的语义本身：Forge 制品没有这份描述符、或者模组
     * 没声明 {@code custom} 段，作者写下的真值就是「没有自定义值」，空表不是兜底默认值、也不是把失败吞掉。
     * 字节读不懂（JSON 坏）是另一回事：那一条走下面的拒绝，不降级成空表。
     */
    @ExplicitAbstain(
            clause = "CLS-003",
            reason = "fabric.mod.json 缺失或没有 custom 段 = 模组没有声明自定义值，空表是它的真值，不是兜底默认值")
    public static Map<String, CustomValue> parse(byte[] fabricModJson) {
        if (fabricModJson == null || fabricModJson.length == 0) {
            return Map.of();
        }
        try {
            JsonNode root = JSON.readTree(fabricModJson);
            JsonNode custom = root == null ? null : root.get("custom");
            if (custom == null || !custom.isObject()) {
                return Map.of();
            }
            Map<String, CustomValue> values = new LinkedHashMap<>();
            Iterator<Map.Entry<String, JsonNode>> fields = custom.fields();
            while (fields.hasNext()) {
                Map.Entry<String, JsonNode> field = fields.next();
                values.put(field.getKey(), wrap(field.getValue()));
            }
            return Collections.unmodifiableMap(values);
        } catch (Exception unparsable) {
            // 字节读不懂不是「没有 custom 段」：那是描述符坏了，不许降级成空表（CLS-002/CLS-004）。
            throw new IllegalStateException(
                    Refusals.MOD_METADATA_UNREADABLE + ": fabric.mod.json 的 custom 段解析不了（"
                            + unparsable.getMessage() + "）",
                    unparsable);
        }
    }

    private static CustomValue wrap(JsonNode node) {
        if (node == null || node.isNull()) {
            return new Plain(CustomValue.CvType.NULL, node);
        }
        if (node.isObject()) {
            return new Obj(node);
        }
        if (node.isArray()) {
            return new Arr(node);
        }
        if (node.isBoolean()) {
            return new Plain(CustomValue.CvType.BOOLEAN, node);
        }
        if (node.isNumber()) {
            return new Plain(CustomValue.CvType.NUMBER, node);
        }
        return new Plain(CustomValue.CvType.STRING, node);
    }

    private static IllegalStateException wrongType(CustomValue.CvType actual, String asked) {
        return new IllegalStateException("custom 值的实际类型是 " + actual + "，不能按 " + asked + " 取");
    }

    /** 标量（字符串/数字/布尔/空）：按上游契约，取错类型抛 {@link IllegalStateException}，不静默给默认值。 */
    private static final class Plain implements CustomValue {
        private final CvType type;
        private final JsonNode node;

        Plain(CvType type, JsonNode node) {
            this.type = type;
            this.node = node;
        }

        @Override public CvType getType() { return type; }
        @Override public CvObject getAsObject() { throw wrongType(type, "object"); }
        @Override public CvArray getAsArray() { throw wrongType(type, "array"); }
        @Override public String getAsString() {
            if (type != CvType.STRING) { throw wrongType(type, "string"); }
            return node.asText();
        }
        @Override public Number getAsNumber() {
            if (type != CvType.NUMBER) { throw wrongType(type, "number"); }
            return node.numberValue();
        }
        @Override public boolean getAsBoolean() {
            if (type != CvType.BOOLEAN) { throw wrongType(type, "boolean"); }
            return node.booleanValue();
        }
        @Override public String toString() { return String.valueOf(node); }
    }

    private static final class Obj implements CustomValue.CvObject {
        private final JsonNode node;
        private final Map<String, CustomValue> wrapped = new LinkedHashMap<>();

        Obj(JsonNode node) {
            this.node = node;
            node.fields().forEachRemaining(e -> wrapped.put(e.getKey(), wrap(e.getValue())));
        }

        @Override public CvType getType() { return CvType.OBJECT; }
        @Override public CvObject getAsObject() { return this; }
        @Override public CvArray getAsArray() { throw wrongType(CvType.OBJECT, "array"); }
        @Override public String getAsString() { throw wrongType(CvType.OBJECT, "string"); }
        @Override public Number getAsNumber() { throw wrongType(CvType.OBJECT, "number"); }
        @Override public boolean getAsBoolean() { throw wrongType(CvType.OBJECT, "boolean"); }
        @Override public int size() { return wrapped.size(); }
        @Override public boolean containsKey(String key) { return wrapped.containsKey(key); }
        @Override public CustomValue get(String key) { return wrapped.get(key); }
        @Override
        public Iterator<Map.Entry<String, CustomValue>> iterator() {
            // 上游 CvObject 的迭代元素是 Map.Entry<String, CustomValue>（modmenu 直接 for-each 后强转
            // Map.Entry；此前我们声明成 Iterable<CustomValue>，一跑就 ClassCastException）。
            return java.util.Collections.unmodifiableMap(wrapped).entrySet().iterator();
        }
        @Override public String toString() { return String.valueOf(node); }
    }

    private static final class Arr implements CustomValue.CvArray {
        private final JsonNode node;
        private final List<CustomValue> wrapped = new ArrayList<>();

        Arr(JsonNode node) {
            this.node = node;
            for (JsonNode item : node) {
                wrapped.add(wrap(item));
            }
        }

        @Override public CvType getType() { return CvType.ARRAY; }
        @Override public CvObject getAsObject() { throw wrongType(CvType.ARRAY, "object"); }
        @Override public CvArray getAsArray() { return this; }
        @Override public String getAsString() { throw wrongType(CvType.ARRAY, "string"); }
        @Override public Number getAsNumber() { throw wrongType(CvType.ARRAY, "number"); }
        @Override public boolean getAsBoolean() { throw wrongType(CvType.ARRAY, "boolean"); }
        @Override public int size() { return wrapped.size(); }
        @Override public CustomValue get(int index) { return wrapped.get(index); }
        @Override public Iterator<CustomValue> iterator() { return wrapped.iterator(); }
        @Override public String toString() { return String.valueOf(node); }
    }
}
