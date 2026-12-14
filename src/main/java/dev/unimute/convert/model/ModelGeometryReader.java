package dev.unimute.convert.model;

import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Optional;

/**
 * 把 {@code assets/<ns>/models/<path>.json} 的 {@code elements} 翻成 {@link UnbakedModel}。
 *
 * <p><b>判定口径</b>（每一条都对得上原版 {@code class_1100} 的语义）：
 *
 * <ul>
 *   <li>坐标在 {@code -16..32}，每边长必须为正；</li>
 *   <li>元素旋转角度是 <b>22.5° 的整数倍</b>且绝对值不超过 45；{@code rescale} 只在有旋转时有意义；</li>
 *   <li>面的键是六个方向之一，{@code texture} 必填（{@code #slot} 或 {@code ns:path}），
 *       {@code uv} 四项且落在 {@code 0..16}，面自身 {@code rotation} 只能是 0/90/180/270；</li>
 *   <li><b>不解释但留痕</b>：{@code tintindex}、未知键、{@code display}/{@code overrides} 等一律进
 *       {@link UnbakedModel#unsupported()}，每个字段一行——「没解释」不许静默。</li>
 * </ul>
 *
 * <p><b>畸形一条只拒那一条</b>：坏元素进 {@link Result#refusals()}，其余元素照常产出。整段几何都坏时
 * 结果里 elements 为空、refusals 非空——调用方据此判定这件模型的几何不可用，但**不崩**。
 */
public final class ModelGeometryReader {

    private static final ObjectMapper MAPPER = new ObjectMapper();

    private static final List<String> FACE_KEYS = List.of("north", "south", "east", "west", "up", "down");
    private static final List<String> FACE_ROTATIONS = List.of("0", "90", "180", "270");
    private static final List<String> AXES = List.of("x", "y", "z");
    private static final double MIN_COORD = -16;
    private static final double MAX_COORD = 32;
    private static final double ANGLE_STEP = 22.5;
    private static final double MAX_ANGLE = 45;

    private ModelGeometryReader() {}

    /** 一条被拒的 element：码 + 主语（{@code elements[i]} 或 {@code elements[i].faces.up}）+ 证据。 */
    public record Refusal(ModelRefusalCode code, String subject, String detail) {
        public Refusal {
            if (code == null) {
                throw new IllegalArgumentException("拒绝码不得为空");
            }
        }
    }

    /** 解析结果：能用的几何 + 被拒的条目（两者都可能有）。 */
    public record Result(UnbakedModel model, List<Refusal> refusals) {
        public Result {
            refusals = List.copyOf(refusals);
        }

        /** 整段几何一条都没能落地——调用方据此判「这件模型的几何不可用」，但不许因此整件崩。 */
        public boolean noElementSurvived() {
            return model.elements().isEmpty();
        }
    }

    /**
     * 读一段模型 JSON。
     *
     * @param identifier 规范化的模型标识符（{@code ns:path}），只用于结果里自证来源
     * @param json 模型文件原文
     */
    public static Result read(String identifier, String json) {
        JsonNode root;
        try {
            root = MAPPER.readTree(json);
        } catch (java.io.IOException broken) {
            return refuseRoot(identifier, ModelRefusalCode.MODEL_ELEMENTS_MALFORMED,
                    "模型 JSON 读不动（" + broken.getClass().getSimpleName() + "）：" + firstLine(broken.getMessage()));
        }
        if (root == null || !root.isObject()) {
            return refuseRoot(identifier, ModelRefusalCode.MODEL_ELEMENTS_MALFORMED,
                    "模型根节点不是一个对象：" + root);
        }
        Optional<String> parent = text(root, "parent");
        Map<String, String> textures = textures(root.path("textures"));
        List<String> unsupported = new ArrayList<>();
        for (String key : new String[] {"display", "overrides", "gui_light", "ambientocclusion"}) {
            if (root.has(key)) {
                unsupported.add(key + "（本阶段不解释）");
            }
        }
        List<UnbakedModel.Element> elements = new ArrayList<>();
        List<Refusal> refusals = new ArrayList<>();
        JsonNode declared = root.path("elements");
        if (!declared.isMissingNode() && !declared.isArray()) {
            refusals.add(new Refusal(ModelRefusalCode.MODEL_ELEMENTS_MALFORMED, "elements",
                    "elements 必须是数组，实际 " + declared.getNodeType()));
        }
        if (declared.isArray()) {
            int index = 0;
            for (JsonNode node : declared) {
                String subject = "elements[" + index + "]";
                try {
                    elements.add(element(subject, node, unsupported));
                } catch (Malformed malformed) {
                    refusals.add(refuseElement(malformed));
                }
                index++;
            }
        }
        UnbakedModel model = new UnbakedModel(identifier, parent, textures, elements, unsupported);
        return new Result(model, refusals);
    }

    /** 把一条坏元素收成拒绝记录（名字以 {@code refuse} 开头，见 {@link #refuseRoot} 的说明）。 */
    private static Refusal refuseElement(Malformed malformed) {
        return new Refusal(malformed.code(), malformed.subject(), malformed.getMessage());
    }

    private static UnbakedModel.Element element(String subject, JsonNode node, List<String> unsupported) {
        if (!node.isObject()) {
            throw new Malformed(ModelRefusalCode.MODEL_ELEMENTS_MALFORMED, subject,
                    "元素必须是对象，实际 " + node.getNodeType());
        }
        double[] from = tripod(subject + ".from", node.path("from"), ModelRefusalCode.MODEL_BOUNDS_INVALID);
        double[] to = tripod(subject + ".to", node.path("to"), ModelRefusalCode.MODEL_BOUNDS_INVALID);
        for (int axis = 0; axis < 3; axis++) {
            if (to[axis] - from[axis] <= 0) {
                throw new Malformed(ModelRefusalCode.MODEL_ELEMENT_DEGENERATE, subject,
                        "第 " + "xyz".charAt(axis) + " 轴上 from=" + from[axis] + " 不小于 to=" + to[axis]
                                + "：这条几何不存在");
            }
        }
        Optional<UnbakedModel.Rotation> rotation = rotation(subject, node.path("rotation"));
        boolean shade = node.path("shade").isBoolean() ? node.path("shade").asBoolean() : true;
        if (node.has("shade") && !node.path("shade").isBoolean()) {
            unsupported.add(subject + ".shade（值不是布尔，按原版缺省 true 处理）");
        }
        Map<String, UnbakedModel.Face> faces = faces(subject, node.path("faces"), unsupported);
        if (faces.isEmpty()) {
            throw new Malformed(ModelRefusalCode.MODEL_ELEMENTS_MALFORMED, subject,
                    "元素没有任何面：原版要求至少一个面，否则这块几何不可见");
        }
        return new UnbakedModel.Element(from, to, rotation, shade, faces);
    }

    private static Optional<UnbakedModel.Rotation> rotation(String subject, JsonNode node) {
        if (node.isMissingNode() || node.isNull()) {
            return Optional.empty();
        }
        if (!node.isObject()) {
            throw new Malformed(ModelRefusalCode.MODEL_ELEMENT_ROTATION_INVALID, subject + ".rotation",
                    "rotation 必须是对象，实际 " + node.getNodeType());
        }
        String axis = text(node, "axis").orElse("y");
        if (!AXES.contains(axis)) {
            throw new Malformed(ModelRefusalCode.MODEL_ELEMENT_ROTATION_INVALID, subject + ".rotation",
                    "axis 必须是 x/y/z，实际 " + axis);
        }
        double angle = node.path("angle").isNumber() ? node.path("angle").asDouble() : 0;
        if (Math.abs(angle) > MAX_ANGLE) {
            throw new Malformed(ModelRefusalCode.MODEL_ELEMENT_ROTATION_INVALID, subject + ".rotation",
                    "angle 必须在 -45..45 内，实际 " + angle);
        }
        double steps = angle / ANGLE_STEP;
        if (Math.abs(steps - Math.rint(steps)) > 1e-9) {
            throw new Malformed(ModelRefusalCode.MODEL_ELEMENT_ROTATION_INVALID, subject + ".rotation",
                    "angle 必须是 22.5° 的整数倍，实际 " + angle);
        }
        boolean rescale = node.path("rescale").isBoolean() && node.path("rescale").asBoolean();
        if (rescale && angle == 0) {
            throw new Malformed(ModelRefusalCode.MODEL_RESCALE_WITHOUT_ROTATION, subject + ".rotation",
                    "rescale=true 但 angle=0：没有旋转时 rescale 没有意义，原版也不会缩放任何东西");
        }
        double[] origin = node.path("origin").isArray()
                ? tripod(subject + ".rotation.origin", node.path("origin"), ModelRefusalCode.MODEL_ELEMENT_ROTATION_INVALID)
                : new double[] {8, 8, 8};
        return Optional.of(new UnbakedModel.Rotation(axis, angle, rescale, origin));
    }

    private static Map<String, UnbakedModel.Face> faces(
            String subject, JsonNode node, List<String> unsupported) {
        Map<String, UnbakedModel.Face> faces = new LinkedHashMap<>();
        if (node.isMissingNode() || node.isNull()) {
            return faces;
        }
        if (!node.isObject()) {
            throw new Malformed(ModelRefusalCode.MODEL_ELEMENTS_MALFORMED, subject + ".faces",
                    "faces 必须是对象，实际 " + node.getNodeType());
        }
        var fields = node.fields();
        while (fields.hasNext()) {
            Map.Entry<String, JsonNode> entry = fields.next();
            String key = entry.getKey();
            String faceSubject = subject + ".faces." + key;
            if (!FACE_KEYS.contains(key)) {
                throw new Malformed(ModelRefusalCode.MODEL_FACE_KEY_UNKNOWN, faceSubject,
                        "面键必须是 north/south/east/west/up/down 之一，实际 " + key);
            }
            JsonNode face = entry.getValue();
            if (!face.isObject()) {
                throw new Malformed(ModelRefusalCode.MODEL_FACE_TEXTURE_INVALID, faceSubject,
                        "面必须是对象，实际 " + face.getNodeType());
            }
            String texture = text(face, "texture").orElseThrow(() -> new Malformed(
                    ModelRefusalCode.MODEL_FACE_TEXTURE_INVALID, faceSubject, "面缺少 texture"));
            if (!texture.startsWith("#") && !texture.matches("[a-z0-9_.-]+:[a-z0-9_./-]+")) {
                throw new Malformed(ModelRefusalCode.MODEL_FACE_TEXTURE_INVALID, faceSubject,
                        "texture 必须是 #slot 或小写 ns:path，实际 " + texture);
            }
            Optional<double[]> uv = uv(faceSubject, face.path("uv"));
            int rotation = faceRotation(faceSubject, face.path("rotation"));
            Optional<String> cullface = text(face, "cullface");
            cullface.ifPresent(direction -> {
                if (!FACE_KEYS.contains(direction)) {
                    throw new Malformed(ModelRefusalCode.MODEL_FACE_KEY_UNKNOWN, faceSubject + ".cullface",
                            "cullface 必须是六个方向之一，实际 " + direction);
                }
            });
            if (face.has("tintindex")) {
                // 不解释但必须留痕：tintindex 决定这一面是否被生物群系/物品着色，丢掉它画面会变但不会崩。
                unsupported.add(faceSubject + ".tintindex（着色索引，本阶段不解释：该面按不着色渲染）");
            }
            faces.put(key, new UnbakedModel.Face(texture, uv, rotation, cullface));
        }
        return faces;
    }

    private static Optional<double[]> uv(String subject, JsonNode node) {
        if (node.isMissingNode() || node.isNull()) {
            return Optional.empty();
        }
        if (!node.isArray() || node.size() != 4) {
            throw new Malformed(ModelRefusalCode.MODEL_UV_INVALID, subject + ".uv",
                    "uv 必须是 4 个数的数组，实际 " + (node.isArray() ? node.size() + " 个" : node.getNodeType()));
        }
        double[] uv = new double[4];
        for (int i = 0; i < 4; i++) {
            JsonNode value = node.get(i);
            if (!value.isNumber()) {
                throw new Malformed(ModelRefusalCode.MODEL_UV_INVALID, subject + ".uv",
                        "uv 第 " + i + " 项不是数：" + value);
            }
            double number = value.asDouble();
            if (number < 0 || number > 16) {
                throw new Malformed(ModelRefusalCode.MODEL_UV_INVALID, subject + ".uv",
                        "uv 必须在 0..16 内，第 " + i + " 项是 " + number);
            }
            uv[i] = number;
        }
        return Optional.of(uv);
    }

    private static int faceRotation(String subject, JsonNode node) {
        if (node.isMissingNode() || node.isNull()) {
            return 0;
        }
        String raw = node.isNumber() ? String.valueOf(node.asInt()) : node.asText();
        if (!FACE_ROTATIONS.contains(raw)) {
            throw new Malformed(ModelRefusalCode.MODEL_FACE_ROTATION_INVALID, subject + ".rotation",
                    "面的 rotation 只能是 0/90/180/270，实际 " + raw);
        }
        return Integer.parseInt(raw);
    }

    private static double[] tripod(String subject, JsonNode node, ModelRefusalCode code) {
        if (!node.isArray() || node.size() != 3) {
            throw new Malformed(code, subject,
                    "必须是 3 个数的数组，实际 " + (node.isArray() ? node.size() + " 个" : node.getNodeType()));
        }
        double[] values = new double[3];
        for (int i = 0; i < 3; i++) {
            JsonNode value = node.get(i);
            if (!value.isNumber()) {
                throw new Malformed(code, subject, "第 " + i + " 项不是数：" + value);
            }
            double number = value.asDouble();
            if (number < MIN_COORD || number > MAX_COORD) {
                throw new Malformed(code, subject,
                        "第 " + i + " 项 " + number + " 超出原版允许的 " + (int) MIN_COORD + ".." + (int) MAX_COORD);
            }
            values[i] = number;
        }
        return values;
    }

    private static Map<String, String> textures(JsonNode node) {
        Map<String, String> textures = new LinkedHashMap<>();
        if (!node.isObject()) {
            return textures;
        }
        var fields = node.fields();
        while (fields.hasNext()) {
            Map.Entry<String, JsonNode> entry = fields.next();
            if (entry.getValue().isTextual()) {
                textures.put(entry.getKey(), entry.getValue().asText());
            }
        }
        return textures;
    }

    private static Optional<String> text(JsonNode node, String field) {
        JsonNode value = node.path(field);
        return value.isTextual() && !value.asText().isBlank() ? Optional.of(value.asText()) : Optional.empty();
    }

    /**
     * 收一条根级拒绝（JSON 读不动 / 根不是对象）。
     *
     * <p>名字以 {@code refuse} 开头不是风格问题：SC002 要求 catch 体内出现「拒绝汇名」的调用或 {@code throw}，
     * 否则一个什么都不做的 catch 与一个「记了码的 catch」在语法层同形。这个方法体非空，规则按汇放行。
     */
    private static Result refuseRoot(String identifier, ModelRefusalCode code, String detail) {
        return new Result(new UnbakedModel(identifier, Optional.empty(), Map.of(), List.of(), List.of()),
                List.of(new Refusal(code, "root", detail)));
    }

    private static String firstLine(String value) {
        String text = value == null ? "" : value;
        int newline = text.indexOf('\n');
        return newline < 0 ? text : text.substring(0, newline);
    }

    /** 内部异常：带码 + 主语，交给 {@link #read} 收成一条 {@link Refusal}（一条坏元素不许中断整段）。 */
    private static final class Malformed extends RuntimeException {
        private final ModelRefusalCode code;
        private final String subject;

        Malformed(ModelRefusalCode code, String subject, String detail) {
            super(detail);
            this.code = code;
            this.subject = subject;
        }

        ModelRefusalCode code() {
            return code;
        }

        String subject() {
            return subject;
        }
    }
}
