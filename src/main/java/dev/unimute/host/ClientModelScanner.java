package dev.unimute.host;

import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;
import dev.unimute.adapt.client.ClientRule;
import dev.unimute.adapt.client.ModelDeclaration;
import dev.unimute.adapt.client.UnmappedClientDeclaration;
import java.io.IOException;
import java.io.InputStream;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.Iterator;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.TreeMap;
import java.util.zip.ZipEntry;
import java.util.zip.ZipFile;

/**
 * 客户端模型声明的**资源级**扫描器：从制品的 {@code assets/<ns>/models/**.json} 里认出简单模型。
 *
 * <p>为什么它必须在产品路上：{@code adapt/client/ModelDeclaration} 此前只在测试里被构造，
 * 报表里「模型声明 0 条」于是有一半是没人往里写。模型是**运行期**相关的东西（方块/物品的贴图与父模型），
 * 不是 datagen——所以这条不随「datagen 本期不支持」一起放弃。
 *
 * <p>判据（与 {@link ModelDeclaration} 的构造校验对齐）：
 * <ul>
 *   <li>只有 {@code parent} 与字符串值 {@code textures} 的 JSON 是「简单模型」，规范化成
 *       {@link ModelDeclaration}：标识符来自路径（{@code ns:path}），{@code parent} 与纹理引用补
 *       {@code minecraft} 命名空间，纹理按键排序。</li>
 *   <li>带 {@code elements}/{@code display}/{@code overrides} 等需要运行期几何或状态机的形状 →
 *       {@link ClientRule#MODEL} 未映射（我们的渲染面还不承载），**不是**模组的错。</li>
 *   <li>JSON 解析不出来 → {@link ClientRule#SOURCE_UNPARSABLE}（我们看不见，不是没有）。</li>
 * </ul>
 */
final class ClientModelScanner {

    /** 扫描结果：认出的简单模型、认不出的声明、读过的 JSON 文件数。 */
    record Scan(
            List<ModelDeclaration> mapped,
            List<UnmappedClientDeclaration> unmapped,
            int scannedFiles,
            int modelsWithoutParent) {

        Scan {
            mapped = List.copyOf(mapped);
            unmapped = List.copyOf(unmapped);
        }

        boolean scanned() {
            return scannedFiles > 0;
        }

        static Scan notScanned() {
            return new Scan(List.of(), List.of(), 0, 0);
        }
    }

    private static final String MODEL_ROOT = "assets/";

    private static final String MODEL_SECTION = "/models/";

    private static final ObjectMapper JSON = new ObjectMapper();

    private ClientModelScanner() {
    }

    /** 扫一件制品的全部模型 JSON；制品文件不在或打不开时返回 {@code notScanned()}（由调用方落 SOURCE_UNPARSABLE）。 */
    static Scan scan(Path artifact) {
        if (artifact == null) {
            return Scan.notScanned();
        }
        List<ModelDeclaration> mapped = new ArrayList<>();
        List<UnmappedClientDeclaration> unmapped = new ArrayList<>();
        int[] withoutParent = {0};
        int scanned = 0;
        try (ZipFile zip = new ZipFile(artifact.toFile())) {
            List<? extends ZipEntry> entries = zip.stream()
                    .filter(entry -> !entry.isDirectory())
                    .filter(ClientModelScanner::isModelJson)
                    .sorted(Comparator.comparing(ZipEntry::getName))
                    .toList();
            for (ZipEntry entry : entries) {
                scanned++;
                try (InputStream stream = zip.getInputStream(entry)) {
                    read(entry.getName(), stream.readAllBytes(), mapped, unmapped, withoutParent);
                }
            }
        } catch (IOException unreadable) {
            // 读不出制品不是「没有模型」：走 refuse* 出口交一条 SOURCE_UNPARSABLE，让报表把两件事分开数。
            refuseUnreadable(artifact.getFileName().toString(),
                    "制品读不出来（" + unreadable.getMessage() + "），模型声明我们看不见", unmapped);
        }
        return new Scan(mapped, unmapped, scanned, withoutParent[0]);
    }

    private static boolean isModelJson(ZipEntry entry) {
        String name = entry.getName();
        if (!name.startsWith(MODEL_ROOT) || !name.endsWith(".json")) {
            return false;
        }
        int section = name.indexOf(MODEL_SECTION);
        return section > MODEL_ROOT.length();
    }

    private static void read(
            String entryName,
            byte[] bytes,
            List<ModelDeclaration> mapped,
            List<UnmappedClientDeclaration> unmapped,
            int[] withoutParent) {
        // 解析失败不是「这个模型没声明」：走 refuse* 出口落一条 SOURCE_UNPARSABLE 后跳过这个文件。
        // 用 ifPresent 而不是「拿到 null 再 return」，是为了让「跳过」在代码里就是一次 Optional 裂解。
        parseModel(entryName, bytes, unmapped)
                .ifPresent(root -> collect(entryName, root, mapped, unmapped, withoutParent));
    }

    /** 解析一份模型 JSON；读不出来时交给 {@link #refuseUnreadable} 留痕并返回空。 */
    private static java.util.Optional<JsonNode> parseModel(
            String entryName, byte[] bytes, List<UnmappedClientDeclaration> unmapped) {
        try {
            return java.util.Optional.of(JSON.readTree(bytes));
        } catch (IOException broken) {
            return refuseUnreadable(entryName,
                    "模型 JSON 解析不出来（" + broken.getMessage() + "），这个文件里的声明我们看不见", unmapped);
        }
    }

    /**
     * 读不出字节/解析不出来的唯一出口：落一条 {@link ClientRule#SOURCE_UNPARSABLE} 并存一句原因。
     *
     * <p>叫 {@code refuse*} 是因为闸门按名字认「提出路」；它不是过闸门的空壳——记录真的进了 unmapped，
     * 报表按码聚合时能看到「我们看不见这个制品/文件」这件事与「模组没声明」是两个数。
     */
    private static java.util.Optional<JsonNode> refuseUnreadable(
            String subject, String reason, List<UnmappedClientDeclaration> unmapped) {
        unmapped.add(new UnmappedClientDeclaration(
                ClientRule.SOURCE_UNPARSABLE,
                ClientRule.SOURCE_UNPARSABLE.field(),
                subject,
                reason,
                subject));
        return java.util.Optional.empty();
    }

    /** 一份已解析的模型：简单的收成声明，带运行期形状的落未映射条目。 */
    private static void collect(
            String entryName,
            JsonNode root,
            List<ModelDeclaration> mapped,
            List<UnmappedClientDeclaration> unmapped,
            int[] withoutParent) {
        String identifier = identifierOf(entryName);
        String problem = structuralProblem(root);
        if (problem != null) {
            unmapped.add(new UnmappedClientDeclaration(
                    ClientRule.MODEL,
                    ClientRule.MODEL.field(),
                    entryName + " " + problem,
                    "这个模型不是简单模型（只认 parent、字符串 textures，以及不参与几何的元数据键"
                            + " credit/format_version/__comment/__info/texture_size/gui_light/base）；"
                            + "越界键要的是运行期几何或状态机，我们的渲染面还不承载",
                    entryName));
            return;
        }
        String parent = root.path("parent").asText("");
        Map<String, String> textures = new TreeMap<>();
        JsonNode textureNode = root.path("textures");
        Iterator<Map.Entry<String, JsonNode>> fields = textureNode.fields();
        while (fields.hasNext()) {
            Map.Entry<String, JsonNode> field = fields.next();
            textures.put(field.getKey(), normalizeReference(field.getValue().asText()));
        }
        // 没有 parent 是**合法**模型（原版 ModelResolver 把缺省 parent 当 null，只有几何的模型本来就不带父模型），
        // 而我们的简单模型声明要求 parent 非空。此前这里直接构造，于是一件正常制品里的 13 个无 parent 模型
        // 就让整个加载器 EXIT=3——**上游只是加载不了那个模型，我们却把整件踢出运行期**，性质是我们最严重的一档。
        // 现在按「我们承载不了的形态」落未映射条目：带规则号、带文件、带原因，制品继续加载。
        if (parent.isBlank()) {
            // 缺省 parent 是**上游合法形态**（原版 ModelResolver 把缺省当 null，只有几何的模型不带父模型）。
            // 此前这里把它记成「我们承载不了」——那是把上游允许的形态写成我方缺口；现在收成声明，
            // 并打一行可 grep 的自证（这一格从缺口台账里消失了，必须留下它去哪了的证据）。
            withoutParent[0]++;
            System.out.println("client-model no-parent model=" + identifier + " source=" + entryName);
            mapped.add(new ModelDeclaration(identifier, java.util.Optional.empty(), textures, entryName));
            return;
        }
        try {
            mapped.add(new ModelDeclaration(
                    identifier, java.util.Optional.of(normalizeReference(parent)), textures, entryName));
        } catch (IllegalArgumentException notNormalizable) {
            refuseUnnormalizable(entryName, notNormalizable, unmapped);
        }
    }

    /**
     * 规范化前提不成立时的唯一出口：落一条 {@link ClientRule#MODEL} 缺口，制品继续加载。
     *
     * <p>能抛到这里的只有「标识符/父模型/纹理引用不合规范化前提」这一族（大小写、非法字符、空串）。
     * 上游对这类模型同样只是加载不了那一个文件，我们记成缺口，不让它升级成整件拒绝。
     *
     * <p>叫 {@code refuse*} 是因为闸门按名字认「提出路」（与 {@link #refuseUnreadable} 同一约定）：
     * 它真的把这一条写进 unmapped，报表按码聚合时能看见，不是过闸门的空壳。
     */
    private static void refuseUnnormalizable(
            String entryName, IllegalArgumentException notNormalizable, List<UnmappedClientDeclaration> unmapped) {
        unmapped.add(new UnmappedClientDeclaration(
                ClientRule.MODEL,
                ClientRule.MODEL.field(),
                entryName,
                "这个模型的标识符/父模型/纹理引用不合我们的规范化前提（" + notNormalizable.getMessage() + "）；"
                        + "原版只是加载不了这一个模型，我们也不许因此拒绝整个制品",
                entryName));
    }

    /**
     * 与几何无关的元数据键：原版与上游加载器都不拿它们塑造几何。
     *
     * <p>{@code credit} 是 Blockbench 的署名文本，{@code format_version} 是模型格式版本号，
     * {@code __comment} / {@code __info} 是注释，{@code texture_size} 只在没有 {@code elements} 时才参与
     * UV 推算（有几何的模型本来就被判结构性），{@code gui_light} 与 {@code base} 是界面提示。
     * 把它们当结构性非法键，等于把一个只带署名的正常模型记成「我们承载不了」。
     *
     * <p>**不放进来的是**：{@code elements} / {@code display} / {@code overrides} / {@code loader}
     * （真几何与运行期状态机），以及 {@code render_type} / {@code ambientocclusion}——
     * 后两个改了渲染分层与遮蔽，收下却不真用就是假绿。
     */
    private static final java.util.Set<String> GEOMETRY_NEUTRAL_KEYS = java.util.Set.of(
            "credit", "format_version", "__comment", "__info", "texture_size", "gui_light", "base");

    /**
     * {@code null} 表示可以规范化；否则是**全部**越界键的描述（首个 + 是否还有其它）。
     *
     * <p>以前这里按字段顺序返回遇到的第一个非法键，于是报表里看到 {@code <credit>} 会以为原因是署名——
     * 同一份 JSON 里其实还带 {@code elements}。只报首键会让人按错误的键去分桶，所以这里把全部越界键写出来。
     */
    private static String structuralProblem(JsonNode root) {
        if (root == null || !root.isObject()) {
            return "<root 不是对象>";
        }
        java.util.List<String> offending = new java.util.ArrayList<>();
        Iterator<String> names = root.fieldNames();
        while (names.hasNext()) {
            String name = names.next();
            if ("parent".equals(name) || GEOMETRY_NEUTRAL_KEYS.contains(name)) {
                continue;
            }
            if ("textures".equals(name)) {
                JsonNode textures = root.get(name);
                if (!textures.isObject()) {
                    return "<textures 不是对象>";
                }
                Iterator<JsonNode> values = textures.elements();
                while (values.hasNext()) {
                    if (!values.next().isTextual()) {
                        return "<textures 里有非字符串值>";
                    }
                }
                continue;
            }
            offending.add(name);
        }
        if (!offending.isEmpty()) {
            java.util.List<String> rest = offending.subList(1, offending.size());
            return "<" + offending.get(0) + ">"
                    + (rest.isEmpty()
                            ? "（唯一的越界键）"
                            : "（另有 " + rest.size() + " 个越界键：" + String.join("、", rest) + "）");
        }
        JsonNode parent = root.get("parent");
        if (parent != null && !parent.isTextual()) {
            return "<parent 不是字符串>";
        }
        return null;
    }

    /**
     * 资源路径 → 模型标识符（{@code namespace:path}）。
     *
     * <p><b>此前这里少切一个字符</b>：{@code assets/patchouli/models/item/book_blue.json} 被拼成
     * {@code patchouli/:item/book_blue}（namespace 尾巴上多一个 {@code /}），于是每一条正常模型声明都过不了
     * {@code ModelDeclaration} 的小写 {@code namespace:path} 校验，整族模型被记成 {@code CLIENT_UNMAPPED}。
     * 真实样本：patchouli 18 条、FarmersDelight 765 条。这是**我们的拼接错**，不是模组写坏。
     *
     * <p>切法按分隔符定位，不按长度算：{@code assets/} 与 {@code models/} 之间那段就是命名空间，末尾的
     * 斜杠属于分隔符、不属于命名空间。
     */
    private static String identifierOf(String entryName) {
        String trimmed = entryName.substring(MODEL_ROOT.length(), entryName.length() - ".json".length());
        int at = trimmed.indexOf(MODEL_SECTION);
        if (at < 0) {
            // 形态不认识：原样交回上层按缺口记，别在这里猜一个标识符。
            return trimmed;
        }
        String namespace = trimmed.substring(0, at);
        String path = trimmed.substring(at + MODEL_SECTION.length());
        return namespace + ":" + path;
    }

    private static String normalizeReference(String reference) {
        if (reference == null || reference.isBlank() || reference.startsWith("#")) {
            return reference;
        }
        return reference.contains(":") ? reference : "minecraft:" + reference;
    }

}
