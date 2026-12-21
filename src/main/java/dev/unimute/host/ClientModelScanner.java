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
 *   <li>原版 {@code BlockModel$Deserializer} 自己读的键（{@code elements} / {@code display} /
 *       {@code overrides} / {@code gui_light} / 布尔 {@code ambientocclusion}）**收下**，但**按原版的类型与取值校验**：
 *       它们是 {@code getAsJsonArray} / {@code getAsJsonObject} 强类型，{@code gui_light} 走
 *       {@code GuiLight.getByName} 只认 {@code front}/{@code side}。原版会抛的输入我们**不许**记成已承载
 *       ——判据可以比原版严，不许比原版宽。</li>
 *   <li>三族我们没实现的几何来源仍落 {@link ClientRule#MODEL} 缺口：{@code render_type}（渲染分层）、
 *       {@code minecraft:geometry}（基岩几何）、{@code loader}（obj 等外部几何）。</li>
 *   <li>JSON 解析不出来 → {@link ClientRule#SOURCE_UNPARSABLE}（我们看不见，不是没有）。</li>
 * </ul>
 */
final class ClientModelScanner {

    /**
     * 扫描结果：认出的简单模型、认不出的声明、读过的模型 JSON 文件数、缺省 parent 数、
     * 以及**不被引用闭包覆盖**的模型数（这些原版 {@code ModelBakery} 根本不会加载）。
     *
     * <p>闭包的可见性也在这张结果里：{@code blockstatesPresent} 与 {@code nestedJars} 决定
     * {@link #closure()} 的取值——这两个值由扫描器算出并带出去，摘要行不许自己重算一遍。
     */
    record Scan(
            List<ModelDeclaration> mapped,
            List<UnmappedClientDeclaration> unmapped,
            int scannedFiles,
            int modelsWithoutParent,
            int unreferencedModels,
            boolean blockstatesPresent,
            int nestedJars) {

        Scan {
            mapped = List.copyOf(mapped);
            unmapped = List.copyOf(unmapped);
        }

        boolean scanned() {
            return scannedFiles > 0;
        }

        /**
         * 闭包的可见性，四态互斥：
         * {@code complete}（全读了、有 blockstates）/ {@code none}（全读了、确实没有 blockstates）/
         * {@code partial,nested-unscanned=N}（外层读了、N 件嵌套 jar 没看）/
         * {@code unscanned}（整个扫描没做）。
         *
         * <p>{@code nested-unscanned>0} 时状态只能是 {@code partial}：{@code none} 断言的是「确实没有」，
         * 而嵌套层我们根本没看——没看过就说没有，正是这个项目反复栽的那条线。
         */
        String closure() {
            if (!scanned()) {
                return "unscanned";
            }
            // 有没看过的嵌套 jar 时，状态只能是 partial：不许说 none（那是断言「确实没有 blockstates」，
            // 而嵌套层我们根本没看），也不许说 complete。
            if (nestedJars > 0) {
                return "partial,nested-unscanned=" + nestedJars;
            }
            return blockstatesPresent ? "complete" : "none";
        }

        static Scan notScanned() {
            return new Scan(List.of(), List.of(), 0, 0, 0, false, 0);
        }
    }

    private static final String MODEL_ROOT = "assets/";

    private static final String MODEL_SECTION = "/models/";

    private static final String BLOCKSTATE_SECTION = "/blockstates/";

    private static final String ITEM_MODEL_SECTION = "/models/item/";

    private static final ObjectMapper JSON = new ObjectMapper();

    private ClientModelScanner() {
    }

    /**
     * 扫一件制品的模型 JSON；制品文件不在或打不开时返回 {@code notScanned()}（由调用方落 SOURCE_UNPARSABLE）。
     *
     * <p><b>扫描面 = 被引用闭包覆盖的模型。</b>原版 {@code ModelBakery} 只烘焙被 {@code blockstates} 与
     * {@code models/item} 入口引用到的模型（再顺着 {@code parent} 往上走）。不被引用的模型文件永远不会被请求
     * （实测：maid 的 17 个 blockstates 里 0 个引用 {@code bedrock/} 那一族），把它们记成缺口是替原版操没人问的心。
     * 那一部分**只计数、不进缺口也不进已承载**，并打一行自证（不许静默丢掉）。
     *
     * <p>看不见闭包时不猜：只要有一份 blockstates 读不出来，就退回「全部模型都算被引用」的保守口径，
     * 并打一行 {@code closure=incomplete}——宁可多报，也不许把缺口藏掉。
     */
    static Scan scan(Path artifact) {
        if (artifact == null) {
            return Scan.notScanned();
        }
        List<ModelDeclaration> mapped = new ArrayList<>();
        List<UnmappedClientDeclaration> unmapped = new ArrayList<>();
        List<ModelJson> models = new ArrayList<>();
        java.util.Set<String> blockstateReferences = new java.util.HashSet<>();
        int[] withoutParent = {0};
        int scanned = 0;
        boolean closureIncomplete = false;
        boolean anyBlockstateEntry = false;
        int nestedJars = 0;
        try (ZipFile zip = new ZipFile(artifact.toFile())) {
            List<? extends ZipEntry> entries = zip.stream()
                    .filter(entry -> !entry.isDirectory())
                    .sorted(Comparator.comparing(ZipEntry::getName))
                    .toList();
            for (ZipEntry entry : entries) {
                if (isNestedJar(entry)) {
                    nestedJars++;
                }
                if (isModelJson(entry)) {
                    scanned++;
                    try (InputStream stream = zip.getInputStream(entry)) {
                        parseModel(entry.getName(), stream.readAllBytes(), unmapped)
                                .ifPresent(root -> models.add(
                                        new ModelJson(entry.getName(), identifierOf(entry.getName()), root)));
                    }
                } else if (isBlockstateJson(entry)) {
                    anyBlockstateEntry = true;
                    try (InputStream stream = zip.getInputStream(entry)) {
                        java.util.Optional<JsonNode> root = parseModel(entry.getName(), stream.readAllBytes(), unmapped);
                        if (root.isEmpty()) {
                            closureIncomplete = true;
                        } else {
                            collectModelReferences(root.get(), blockstateReferences);
                        }
                    }
                }
            }
        } catch (IOException unreadable) {
            // 读不出制品不是「没有模型」：走 refuse* 出口交一条 SOURCE_UNPARSABLE，让报表把两件事分开数。
            refuseUnreadable(artifact.getFileName().toString(),
                    "制品读不出来（" + unreadable.getMessage() + "），模型声明加载器看不见", unmapped);
            return new Scan(mapped, unmapped, scanned, 0, 0, anyBlockstateEntry, nestedJars);
        }
        java.util.Set<String> reachable = closure(models, blockstateReferences);
        int unreferenced = 0;
        for (ModelJson model : models) {
            if (!closureIncomplete && !reachable.contains(model.identifier())) {
                unreferenced++;
                continue;
            }
            collect(model.entryName(), model.root(), mapped, unmapped, withoutParent);
        }
        if (closureIncomplete) {
            HostJournal.out().println("client-model closure=incomplete"
                    + "（有一份 blockstates 读不出来，本次按「全部模型都算被引用」保守处理，缺口不会被藏起来）");
        }
        if (!anyBlockstateEntry && scanned > 0) {
            HostJournal.out().println("client-model closure=none reason=no-blockstates-entry"
                    + "（这一件没有任何 assets/*/blockstates/*.json：除 models/item 入口外没有东西会被请求，"
                    + "闭包外的模型只计数、不进缺口）");
        }
        if (nestedJars > 0) {
            HostJournal.out().println("client-model closure=nested-unscanned=" + nestedJars
                    + "（嵌套 jar 里的 blockstates 未纳入闭包：加载器只解外层 zip，它们的模型也没有被扫描）");
        }
        if (unreferenced > 0) {
            HostJournal.out().println("client-model unreferenced models=" + unreferenced
                    + "（这些模型不在 blockstates/item 的引用闭包里，原版 ModelBakery 不会加载它们；"
                    + "不进缺口、也不进已承载）");
        }
        return new Scan(mapped, unmapped, scanned, withoutParent[0], unreferenced, anyBlockstateEntry, nestedJars);
    }

    /** 一份已解析的模型文件：路径、标识符、JSON 根。 */
    private record ModelJson(String entryName, String identifier, JsonNode root) {}

    private static boolean isModelJson(ZipEntry entry) {
        String name = entry.getName();
        if (!name.startsWith(MODEL_ROOT) || !name.endsWith(".json")) {
            return false;
        }
        int section = name.indexOf(MODEL_SECTION);
        return section > MODEL_ROOT.length();
    }

    private static boolean isBlockstateJson(ZipEntry entry) {
        String name = entry.getName();
        return name.startsWith(MODEL_ROOT) && name.contains(BLOCKSTATE_SECTION) && name.endsWith(".json");
    }

    /** 嵌套 jar（Fabric JiJ / Forge jarjar）：里面的 blockstates 与模型都不在我们这一遍的视野里。 */
    private static boolean isNestedJar(ZipEntry entry) {
        String name = entry.getName();
        if (!name.endsWith(".jar")) {
            return false;
        }
        return name.startsWith("META-INF/jars/") || name.startsWith("META-INF/jarjar/");
    }

    /**
     * 引用闭包：入口 = {@code blockstates} 里 {@code "model"} 引用的模型 + 全部 {@code models/item/**}
     * （物品模型由物品注册名直接请求，我们没有那张名单，所以整族当入口——宁可多报）。
     * 再顺着 {@code parent} 往上走。
     */
    private static java.util.Set<String> closure(List<ModelJson> models, java.util.Set<String> blockstateReferences) {
        Map<String, ModelJson> byId = new LinkedHashMap<>();
        for (ModelJson model : models) {
            byId.putIfAbsent(model.identifier(), model);
        }
        java.util.Set<String> reachable = new java.util.HashSet<>();
        java.util.ArrayDeque<String> queue = new java.util.ArrayDeque<>(blockstateReferences);
        for (ModelJson model : models) {
            if (model.identifier().startsWith("minecraft:item/")
                    || model.entryName().contains(ITEM_MODEL_SECTION)) {
                queue.add(model.identifier());
            }
        }
        while (!queue.isEmpty()) {
            String id = queue.removeFirst();
            if (!reachable.add(id)) {
                continue;
            }
            java.util.Optional.ofNullable(byId.get(id)).ifPresent(model -> {
                String parent = model.root().path("parent").asText("");
                if (!parent.isBlank()) {
                    queue.add(normalizeReference(parent));
                }
            });
        }
        return reachable;
    }

    /** 递归收集 blockstates 里所有 {@code "model": "…"} 引用（variants 与 multipart 两种形状都在其中）。 */
    private static void collectModelReferences(JsonNode node, java.util.Set<String> out) {
        if (node.isArray()) {
            node.forEach(child -> collectModelReferences(child, out));
        } else if (node.isObject()) {
            Iterator<Map.Entry<String, JsonNode>> fields = node.fields();
            while (fields.hasNext()) {
                Map.Entry<String, JsonNode> field = fields.next();
                if ("model".equals(field.getKey()) && field.getValue().isTextual()) {
                    out.add(normalizeReference(field.getValue().asText()));
                }
                collectModelReferences(field.getValue(), out);
            }
        }
    }

    /** 解析一份模型 JSON；读不出来时交给 {@link #refuseUnreadable} 留痕并返回空。 */
    private static java.util.Optional<JsonNode> parseModel(
            String entryName, byte[] bytes, List<UnmappedClientDeclaration> unmapped) {
        try {
            return java.util.Optional.of(JSON.readTree(bytes));
        } catch (IOException broken) {
            return refuseUnreadable(entryName,
                    "模型 JSON 解析不出来（" + broken.getMessage() + "），这个文件里的声明加载器看不见", unmapped);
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
                    "这个模型声明了 render_type / minecraft:geometry / loader 里的某一族（加载器的渲染面还没实现"
                            + "渲染分层与外部几何）；原版反序列化器会忽略未知键、按 parent/textures 把它当普通模型画，"
                            + "所以后果是**几何缺失或画错**，不是这个模型加载不了",
                    entryName));
            return;
        }
        String parent = root.path("parent").asText("");
        // 这一格从缺口记录表里消失了，必须留下它去哪了的证据（与 no-parent 同一约定）：
        // ambientocclusion 由原版反序列化器读、真实渲染器兑现，收下它不改变任何观感。
        JsonNode ambientOcclusion = root.get("ambientocclusion");
        if (ambientOcclusion != null && ambientOcclusion.isBoolean()) {
            HostJournal.out().println("client-model ambient-occlusion model=" + identifier
                    + " value=" + ambientOcclusion.booleanValue() + " source=" + entryName);
        }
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
            // 并打一行可 grep 的自证（这一格从缺口记录表里消失了，必须留下它去哪了的证据）。
            withoutParent[0]++;
            HostJournal.out().println("client-model no-parent model=" + identifier + " source=" + entryName);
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
                "这个模型的标识符/父模型/纹理引用不合加载器的规范化前提（" + notNormalizable.getMessage() + "）；"
                        + "原版只是加载不了这一个模型，加载器也不许因此拒绝整个制品",
                entryName));
    }

    /**
     * 判据改成「**原版能反序列化的键集**」，而不是「我们描述得了的键集」。
     *
     * <p>依据（原始客户端 jar 常量池）：{@code BlockModel$Deserializer} 读
     * {@code parent}/{@code textures}/{@code elements}/{@code display}/{@code overrides}/{@code gui_light}/
     * {@code ambientocclusion}；{@code BlockElement$Deserializer} 读
     * {@code from}/{@code to}/{@code faces}/{@code rotation}/{@code origin}/{@code angle}/{@code axis}；
     * {@code BlockElementFace$Deserializer} 读 {@code cullface}/{@code texture}/{@code tintindex}；
     * {@code BlockFaceUV$Deserializer} 读 {@code uv}/{@code rotation}。
     * 这些模型原版会画，而且模组 jar 已由 {@code host/builtin/PackRepositoryHook} 挂成资源包 ——
     * 把它们记成「我们承载不了」是我们自己的记录错。
     *
     * <p><b>真正没实现的只有三族</b>（仍逐条记缺口，见 {@link #UNIMPLEMENTED_GEOMETRY_KEYS}）：
     * {@code render_type}（渲染分层）、{@code minecraft:geometry}（基岩几何）、{@code loader}（obj 等外部几何）。
     * 原版反序列化器按已知键取值、**遇未知键不报错**、只当普通模型画（用 {@code parent}/{@code textures}），
     * 所以带这三族的模型后果是**几何缺失或画错**，不是「原版读不了」。
     *
     * <p>其余未知键（{@code credit} / {@code format_version} / {@code __comment} / {@code texture_size} /
     * {@code base} 等）原版一律忽略：它们不改变任何一个字节的几何。
     */
    private static final java.util.Set<String> UNIMPLEMENTED_GEOMETRY_KEYS =
            java.util.Set.of("render_type", "minecraft:geometry", "loader");

    /**
     * {@code null} 表示可以规范化；否则是**全部**未实现族的描述（首个 + 还有哪些）。
     *
     * <p>以前这里按字段顺序返回遇到的第一个非法键，于是报表里看到 {@code <credit>} 会以为原因是署名——
     * 同一份 JSON 里其实还带 {@code elements}。只报首键会让人按错误的键去分桶，所以这里把全部缺口键写出来。
     *
     * <p>键集口径见 {@link #UNIMPLEMENTED_GEOMETRY_KEYS}：只有三族算缺口，其余键原版本来就忽略或读取。
     * 类型错了（{@code textures} 不是对象、{@code parent} 不是字符串、{@code ambientocclusion} 不是布尔）
     * 仍然落缺口——那是原版也读不出来的形态，不替模组猜一个缺省值。
     */
    private static String structuralProblem(JsonNode root) {
        if (root == null || !root.isObject()) {
            return "<root 不是对象>";
        }
        JsonNode textures = root.get("textures");
        if (textures != null) {
            if (!textures.isObject()) {
                return "<textures 不是对象>";
            }
            Iterator<JsonNode> values = textures.elements();
            while (values.hasNext()) {
                if (!values.next().isTextual()) {
                    return "<textures 里有非字符串值>";
                }
            }
        }
        JsonNode parent = root.get("parent");
        if (parent != null && !parent.isTextual()) {
            return "<parent 不是字符串>";
        }
        JsonNode ambientOcclusion = root.get("ambientocclusion");
        if (ambientOcclusion != null && !ambientOcclusion.isBoolean()) {
            return "<ambientocclusion 不是布尔值>";
        }
        // 原版读得出来的键，取值/形态也必须与原版一致：GuLight.getByName 只认 front/side，
        // elements/overrides 是数组、display 是对象（getAsJsonArray / getAsJsonObject 强类型）。
        // 原版会抛的输入我们不许记成已承载——判据可以更严，不许比原版宽。
        JsonNode guiLight = root.get("gui_light");
        if (guiLight != null) {
            String light = guiLight.isTextual() ? guiLight.asText() : "";
            if (!"front".equals(light) && !"side".equals(light)) {
                return "<gui_light 只认 front/side>";
            }
        }
        JsonNode elements = root.get("elements");
        if (elements != null && !elements.isArray()) {
            return "<elements 不是数组>";
        }
        JsonNode display = root.get("display");
        if (display != null && !display.isObject()) {
            return "<display 不是对象>";
        }
        JsonNode overrides = root.get("overrides");
        if (overrides != null && !overrides.isArray()) {
            return "<overrides 不是数组>";
        }
        java.util.List<String> gapKeys = new java.util.ArrayList<>();
        Iterator<String> names = root.fieldNames();
        while (names.hasNext()) {
            String name = names.next();
            if (UNIMPLEMENTED_GEOMETRY_KEYS.contains(name)) {
                gapKeys.add(name);
            }
        }
        if (gapKeys.isEmpty()) {
            return null;
        }
        java.util.List<String> rest = gapKeys.subList(1, gapKeys.size());
        return "<" + gapKeys.get(0) + ">"
                + (rest.isEmpty()
                        ? "（唯一的缺口键）"
                        : "（另有 " + rest.size() + " 个缺口键：" + String.join("、", rest) + "）");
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
