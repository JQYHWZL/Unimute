package dev.unimute.convert;

import com.fasterxml.jackson.databind.JsonNode;
import dev.unimute.preflight.host.MappingProfile;
import com.fasterxml.jackson.databind.ObjectMapper;
import java.io.IOException;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Optional;

/**
 * Mixin 的 {@code refmap}：把混合类里写的<em>命名成员</em>换成宿主索引里的 intermediary 成员。
 *
 * <h2>为什么必须消费它</h2>
 *
 * <p>refmap 格式是 {@code {"mappings": {"<mixin 类内部名>": {"<原名+描述符>": "L<class_xxx>;method_yyy(...)"}}}}。
 * 以前这里把 {@code refmap} 放进「已识别但对 v1 无影响」的白名单，理由写的是「v1 已把解析后的名称写死」——
 * 审查员在四件真实制品上核过，那句话不成立：sodium 36 条、lithium 209 条、iris 66 条、create 57 条注入目标
 * 以命名成员下发，而宿主索引里只有 intermediary 名，于是解析率被压到 2–11%。
 *
 * <p>白名单的理由必须能被验证：这条理由验不过，就改成真的消费 refmap。
 */
public final class RefMap {


    /** 一个混合类自己的映射表：原名选择器 → {@code L<class>;member}。 */
    private record Entry(String targetClass, String member) {}

    private final Map<String, Map<String, Entry>> byMixinClass = new LinkedHashMap<>();

    /**
     * 类映射：混合类 → （原始类名 → 映射后类名），键值都是点分名。
     *
     * <p>refmap 里有一类条目<b>没有描述符、没有成员名</b>，值也不是 {@code L<class>;member} 而是裸类名：
     * {@code "net.minecraft.block.ComposterBlock$ComposterInventory": "net/minecraft/class_3962$class_3963"}。
     * 这是 <b>类级重命名</b>，不是成员映射。真实制品（lithium 0.11.4 等）的 {@code @Mixin} 目标写的是
     * yarn 名，只有套上这张表才落到 intermediary，索引才找得到——漏掉它，目标会停在 yarn 名上，
     * 预检报「vanilla 类解析不到」，看起来像索引缺类，其实是我们的转换没贴映射。
     */
    private final Map<String, Map<String, String>> classRenames = new LinkedHashMap<>();
    private final Map<MemberNamespace, Integer> namespaceCounts = new LinkedHashMap<>();

    /**
     * 值形态读不懂的条目（{@code <mixin 类> <键> -> <值>}，按字典序）。
     *
     * <p>留着是为了不静默丢：一份表里有 N 条我们读不懂，就必须出现在报表里，而不是让那些选择器
     * 悄悄退回原始名、再由预检报成「目标不存在」。
     */
    private final java.util.TreeSet<String> unreadableValues = new java.util.TreeSet<>();

    /**
     * 落在 SRG、且投影表里查不到的成员条目（{@code <目标类> <成员>}，按字典序）。
     *
     * <p>它们留在表里但保持 SRG 形态，下游按命名空间记录——每条都有自己的原文，
     * 而不是把整张表笼统地说成「SRG 表我们不认」。投影成功的条目不会进这里：
     * 那些已经变成官方名，交给索引侧的官方名↔intermediary 投影，不再是我们的债。
     */
    private final java.util.TreeSet<String> unprojectedSrg = new java.util.TreeSet<>();

    /** 这一份表用的 SRG 投影（调用方给；为空表示映射表不在，SRG 条目只能逐条记缺口）。 */
    private java.util.Optional<SrgMapping> srgMapping = java.util.Optional.empty();

    private RefMap() {}

    /**
     * 没有 {@code refmap} 键时按约定找文件名。
     *
     * <p>Forge / MixinGradle 的约定是「配置名去掉 {@code .mixins} 再加 {@code .refmap.json}」，
     * create 就是这样：{@code create.mixins.json} 旁边放着 {@code create.refmap.json}，配置里一个字都不提。
     * 只认声明不看约定，等于让这类制品的命名成员永远解析不到。
     */
    public static List<String> conventionalCandidates(String configEntry) {
        String base = configEntry.endsWith(".json")
                ? configEntry.substring(0, configEntry.length() - ".json".length())
                : configEntry;
        int slash = base.lastIndexOf('/');
        String directory = slash < 0 ? "" : base.substring(0, slash + 1);
        String name = slash < 0 ? base : base.substring(slash + 1);
        List<String> candidates = new ArrayList<>();
        if (name.endsWith(".mixins")) {
            candidates.add(directory + name.substring(0, name.length() - ".mixins".length()) + ".refmap.json");
        }
        candidates.add(base + ".refmap.json");
        if (name.startsWith("mixins.")) {
            candidates.add(directory + "mixin." + name.substring("mixins.".length()) + ".json");
        }
        return List.copyOf(candidates);
    }

    /** 空表：制品没声明 refmap，或声明的文件不在制品里。 */
    public static RefMap empty() {
        return new RefMap();
    }

    /** 解析一份 refmap 文本；形态不对时返回空表（形态问题在别处报，这里不重复拒绝）。 */
    public static RefMap parse(byte[] json) throws IOException {
        return parse(json, SrgMapping.shared());
    }

    /**
     * 解析一份 refmap 文本，SRG 投影表由调用方给出。
     *
     * <p>为什么要显式传：映射表读不出来是<b>加载器</b>的问题，而调用方那个
     * 「refmap 解析失败 → 制品缺陷」的 try 块紧贴着这里。表在加载处就显式失败（见 {@link SrgMapping}），
     * 不能让它落进制品缺陷那条通道。
     */
    public static RefMap parse(byte[] json, java.util.Optional<SrgMapping> srgMapping) throws IOException {
        return parse(json, srgMapping, MappingProfile.minecraft1201());
    }

    /**
     * 同 {@link #parse(byte[], java.util.Optional)}，但「哪张表是运行期那张」由版本档案给出。
     *
     * <p>为什么不能写死一张表名：{@code data} 的键是「源:运行期」两个命名空间，运行期那一侧随版本变
     * （1.20.1 是 intermediary，去混淆期就是 official 真名）。写死 {@code named:intermediary} 等于把
     * 「哪个版本」钉在转换层里，加一个版本就得改这里。
     *
     * <p>多张表都声称产出运行期名时，先用档案声明的<b>制品侧命名空间</b>收窄（{@code named} 是 Mixin
     * 自己的标签，不在档案里）；收窄后仍不唯一就抛——猜一个的后果是整批目标名按另一套空间解析，
     * 而报错会指向模组。
     */
    public static RefMap parse(byte[] json, java.util.Optional<SrgMapping> srgMapping, MappingProfile profile)
            throws IOException {
        JsonNode root = new ObjectMapper().readTree(json);
        RefMap refMap = new RefMap();
        refMap.srgMapping = srgMapping;
        JsonNode mappings = root.path("mappings");
        if (!mappings.isObject()) {
            return refMap;
        }
        java.util.Optional<JsonNode> runtimeTable = runtimeTable(root.path("data"), profile);
        boolean hasNamedTable = runtimeTable.isPresent();
        JsonNode table = hasNamedTable ? runtimeTable.get() : root.path("data");
        for (Map.Entry<String, JsonNode> mixin : sorted(mappings)) {
            Map<String, Entry> entries = new LinkedHashMap<>();
            JsonNode named = hasNamedTable ? table.path(mixin.getKey()) : null;
            for (Map.Entry<String, JsonNode> item : sorted(mixin.getValue())) {
                JsonNode value = named != null && named.has(item.getKey()) ? named.get(item.getKey()) : item.getValue();
                if (!value.isTextual()) {
                    continue;
                }
                Optional<String> renamed = classTarget(item.getKey(), value.asText());
                if (renamed.isPresent()) {
                    refMap.classRenames
                            .computeIfAbsent(dotted(mixin.getKey()), key -> new LinkedHashMap<>())
                            .put(dotted(item.getKey()), renamed.get());
                    continue;
                }
                Optional<String> constructor = constructorAlias(item.getKey(), value.asText());
                if (constructor.isPresent()) {
                    // 构造器别名：键与值都是描述符本身（`"(Ljava/util/Map;)L…;"`），意思是「这个构造器存在」。
                    // 它是 identity，不是「读不懂」——记成缺口会让 modernfix / Steam_Rails 这类正常制品
                    // 无端背一条永远清不掉的债，也会让 `<init>(…)` 选择器查不到自己。
                    entries.put(constructor.get(), new Entry(null, constructor.get()));
                    continue;
                }
                Optional<NewTargetRename> newTarget = newTargetRename(item.getKey(), value.asText());
                if (newTarget.isPresent()) {
                    // `@At("NEW")` 落点的类级映射（上游 ReferenceManager#addClassMapping 的 remapNewTarget 那一支）：
                    // 键不是成员选择器、值也不长成 `L<class>;member`，它携带的事实只有「哪个类改名成哪个类」。
                    // 记成「读不懂」会把资源加载器这种制品的一族正常条目变成永久债务。
                    NewTargetRename rename = newTarget.get();
                    refMap.classRenames
                            .computeIfAbsent(dotted(mixin.getKey()), key -> new LinkedHashMap<>())
                            .putIfAbsent(rename.fromClass(), rename.toClass());
                    if (rename.descriptorText()) {
                        // 描述符写法（`(<args>)L<class>;`）在运行期是被**整串替换**的（NEW 落点要按返回类型认类），
                        // 所以原文也进成员表：`translateMember` 的原样键命中会把它换成宿主侧那一串。
                        entries.put(item.getKey(), new Entry(null, value.asText()));
                    }
                    continue;
                }
                Entry entry = split(value.asText());
                // 类名与成员必须来自同一侧：成员条目的**键**里带着源侧 owner、**值**里带着靶侧 owner。
                // 只认「裸类名条目」来建类改名表是不够的 —— fabric-rendering-v1 这类 refmap 只有成员条目
                // （`Lnet/minecraft/client/render/WorldRenderer;reload()V` -> `Lnet/minecraft/class_761;method_3279()V`），
                // 于是类名停在 yarn 拼写上、成员却是 intermediary，最后报出 `WorldRenderer#method_3279` 这种
                // 两边各取一半的目标（锚是 fabric-rendering-v1-0.92.12 的 refmap 原文）。
                // 显式的裸类名条目优先：这里只在还没有该 owner 的映射时补一条。
                if (entry != null && entry.targetClass() != null) {
                    ownerOf(item.getKey()).ifPresent(sourceOwner -> refMap.classRenames
                            .computeIfAbsent(dotted(mixin.getKey()), key -> new LinkedHashMap<>())
                            .putIfAbsent(sourceOwner, dotted(entry.targetClass())));
                }
                if (entry != null) {
                    // 命名空间按**原文**统计：{@link #mapsToSrgOnly()} 说的是「这张表本身写的是 SRG」，
                    // 投影之后每条都变成官方名，用投影后的形态统计会让那个判据永远为假。
                    refMap.namespaceCounts.merge(
                            MemberNamespace.classify(entry.member(), List.of()), 1, Integer::sum);
                    entries.put(item.getKey(), refMap.projectSrg(entry));
                } else {
                    refMap.unreadableValues.add(mixin.getKey() + " " + item.getKey() + " -> " + value.asText());
                }
            }
            if (!entries.isEmpty()) {
                refMap.byMixinClass.put(mixin.getKey(), entries);
            }
        }
        return refMap;
    }

    /**
     * {@code data} 里「运行期那一侧等于本档案」的那张表。
     *
     * <p>三种结局分明：没有 {@code data} → 空（退回顶层 {@code mappings}，那是真实 refmap 的常规形态）；
     * 恰好一张 → 用它；两张以上都声称产出运行期名 → 先用档案声明的制品侧命名空间收窄，
     * 仍不唯一就<b>抛</b>，不猜。
     */
    private static java.util.Optional<JsonNode> runtimeTable(JsonNode data, MappingProfile profile) {
        if (!data.isObject()) {
            return java.util.Optional.empty();
        }
        java.util.List<String> matching = new java.util.ArrayList<>();
        java.util.Iterator<String> names = data.fieldNames();
        while (names.hasNext()) {
            String key = names.next();
            int colon = key.lastIndexOf(':');
            if (colon > 0 && key.substring(colon + 1).equals(profile.runtimeNamespace())) {
                matching.add(key);
            }
        }
        java.util.Collections.sort(matching);
        if (matching.size() > 1) {
            java.util.Set<String> artifactSides = new java.util.HashSet<>(profile.artifactNamespaces().values());
            java.util.List<String> narrowed = new java.util.ArrayList<>();
            for (String key : matching) {
                if (artifactSides.contains(key.substring(0, key.lastIndexOf(':')))) {
                    narrowed.add(key);
                }
            }
            if (narrowed.size() == 1) {
                return java.util.Optional.of(data.path(narrowed.get(0)));
            }
            throw new IllegalStateException("refmap 里有 " + matching.size() + " 张表都产出运行期命名空间 \""
                    + profile.runtimeNamespace() + "\"：" + matching
                    + "，按档案声明的制品命名空间 " + artifactSides + " 收窄后仍是 "
                    + narrowed.size() + " 张：不知道哪张该用，不做选择");
        }
        return matching.isEmpty() ? java.util.Optional.empty() : java.util.Optional.of(data.path(matching.get(0)));
    }

    /**
     * 一条类级重命名。
     *
     * <p>判据必须排掉成员条目，两种形态长得很像：成员条目的键带描述符（{@code getX()V}）或值以 {@code L}
     * 开头并以 {@code ;} 分段（{@code L<class>;member}）；类条目的键是裸类名、值是裸类名。
     *
     * @param key   refmap 的键原文
     * @param value refmap 的值原文
     * @return 映射后的点分类名；不是类条目就是空
     */
    /**
     * 成员选择器键里的源侧 owner：{@code Lnet/minecraft/client/render/WorldRenderer;reload()V} → {@code net.minecraft.client.render.WorldRenderer}。
     *
     * <p>只认 {@code L…;} 这一种形态（成员选择器的标准写法）；拿不到就返回空，由调用方按「这条补不出来」处理，
     * 不在这里猜一个类名。
     */
    private static Optional<String> ownerOf(String key) {
        // 结构让分支不存在：能取到 owner 才产出值，取不到自然是 empty（SC003 要的正是这个形态）。
        return Optional.ofNullable(key)
                .filter(text -> text.startsWith("L") && text.indexOf(';') > 1)
                .map(text -> text.substring(1, text.indexOf(';')).replace('/', '.'))
                .filter(owner -> !owner.isBlank());
    }

    private static Optional<String> classTarget(String key, String value) {
        // 冒号是「这是成员」的铁证：字段条目 {@code seed -> field_35125:J} 的键和值都不带括号、不带分号、
        // 也不以 L 开头，只看前三个条件会把它们当成类级重命名——那样字段条目会从成员表里整批消失，
        // 而类映射表里多出一堆 "field_35125:J" 这种不存在的类名（c2me 的 13 条 @Accessor 就这么丢的）。
        boolean bareKey = !key.contains("(") && !key.contains(";") && !key.contains(":") && !key.startsWith("L");
        boolean bareValue = !value.contains("(") && !value.contains(";") && !value.contains(":") && !value.startsWith("L");
        if (!bareKey || !bareValue || !looksLikeClassName(key) || !looksLikeClassName(value)) {
            return Optional.empty();
        }
        return Optional.of(dotted(value));
    }

    /**
     * 类名形态：点分或斜杠分段的标识符，不含空格、问号这类字符。
     *
     * <p>这一步是必要的：refmap 的普通文本值（形态坏掉的条目、或我们还不认识的写法）如果不看形态，
     * 会被当成「类级重命名」收进类映射表，等于往表里塞一个不存在的类名——查得到但永远对不上号。
     */
    private static boolean looksLikeClassName(String text) {
        if (text.isBlank()) {
            return false;
        }
        for (int index = 0; index < text.length(); index++) {
            char current = text.charAt(index);
            boolean allowed = Character.isLetterOrDigit(current)
                    || current == '_'
                    || current == '$'
                    || current == '.'
                    || current == '/';
            if (!allowed) {
                return false;
            }
        }
        return true;
    }

    private static String dotted(String name) {
        return name.replace('/', '.');
    }

    /**
     * {@code L<owner>;member} 形态里那段 owner 是不是一个类名（内部名或点分名）。
     *
     * <p>判据要排掉 `:` 与括号：字段条目 {@code LONG_CROSS:Lnet/minecraft/…/VoxelShape;} 在第一个 `;` 之前是
     * {@code ONG_CROSS:Lnet/minecraft/…/VoxelShape}，那里面既有 `:` 也有 `/` 后面的类路径——不是类名。
     */
    private static boolean isOwnerForm(String owner) {
        if (owner.isEmpty()) {
            return false;
        }
        for (int index = 0; index < owner.length(); index++) {
            char current = owner.charAt(index);
            boolean allowed = Character.isJavaIdentifierPart(current)
                    || current == '/'
                    || current == '.'
                    || current == '$';
            if (!allowed) {
                return false;
            }
        }
        return true;
    }

    /**
     * 构造器别名条目：键是只有描述符的形态 {@code (Ljava/util/Map;)L…;}，值是同一个串。
     *
     * <p>MixinGradle 给「按描述符选构造器」写成这样（键里没有 {@code <init>}）。它携带的事实是
     * 「这个构造器存在、不改名」，因此按 {@code <init>+描述符} 收进成员表：选择器 {@code <init>(…)…}
     * 查得到自己，而不是被当成一句读不懂的原文。
     *
     * <p>键是描述符、值却不是同一个串时返回空——那种形态我们在真语料里没见过，不猜。
     */
    private static Optional<String> constructorAlias(String key, String value) {
        if (!key.startsWith("(") || !key.equals(value) || !looksLikeMethodDescriptor(key)) {
            return Optional.empty();
        }
        return Optional.of("<init>" + key);
    }

    /**
     * 一条 {@code @At("NEW")} 落点的**类级**映射：源类点分名、目标类点分名，以及这条是否也要按原文记成成员条目。
     *
     * @param fromClass      键里那个类（点分）
     * @param toClass        值里那个类（点分，运行期命名空间）
     * @param descriptorText 描述符写法（{@code (<args>)L<class>;}）：运行期把整串换掉，所以原文也要能查到
     */
    private record NewTargetRename(String fromClass, String toClass, boolean descriptorText) {}

    /**
     * 上游给 {@code @At("NEW")} 落点写的两种<b>类级</b>对照（{@code ReferenceManager#addClassMapping} ←
     * {@code AnnotatedMixinElementHandlerInjector#remapNewTarget}）：
     *
     * <ul>
     *   <li>键 {@code L<owner>;<init>}、值是<b>裸类名</b>（上游在 {@code desc == null} 那一支写
     *       {@code mapping.getOwner()}：例如 {@code SimpleResourceReloadMixin} 的
     *       {@code Lnet/minecraft/resource/ProfiledResourceReload;<init> -> net/minecraft/class_4010}）；</li>
     *   <li>键 {@code (<args>)L<owner>;}、值 {@code (<args'>)L<obf>;}（{@code desc != null} 那一支写
     *       {@code mapping.getDesc().replace(")V", ")L" + owner + ";")}：例如 {@code TestServerMixin} 的
     *       {@code (Ljava/util/List;Ljava/util/List;)Lnet/minecraft/resource/DataPackSettings; ->
     *       (Ljava/util/List;Ljava/util/List;)Lnet/minecraft/class_5359;}）。</li>
     * </ul>
     *
     * <p>两种都不是成员选择器：值是类名 / 带返回类型的描述符。它们要说的只有一件事——<b>这个类改名成哪个类</b>
     * （NEW 落点的目标类型就是描述符的返回类型，{@code BeforeNew} 也是按返回类型取 {@code toCtorDesc()}）。
     * 按成员去解析会把类名当成成员名交下去；按「读不懂」记债则会给一整族正常制品记一条永远清不掉的账。
     *
     * <p>形态不认识时返回空——不认识仍走「读不懂」那一档，不猜。
     */
    private static Optional<NewTargetRename> newTargetRename(String key, String value) {
        if (key.startsWith("L") && key.endsWith(";<init>") && looksLikeClassName(value)) {
            String owner = key.substring(1, key.length() - ";<init>".length());
            if (!owner.isBlank() && owner.indexOf(';') < 0) {
                return Optional.of(new NewTargetRename(dotted(owner), dotted(value), false));
            }
            return Optional.empty();
        }
        if (key.startsWith("(") && value.startsWith("(")
                && looksLikeMethodDescriptor(key) && looksLikeMethodDescriptor(value)) {
            Optional<String> from = returnClassOf(key);
            Optional<String> to = returnClassOf(value);
            if (from.isPresent() && to.isPresent()) {
                return Optional.of(new NewTargetRename(from.get(), to.get(), true));
            }
        }
        return Optional.empty();
    }

    /** 方法描述符的返回类（点分）；返回类型不是 {@code L…;} 就给空（那是基本类型/数组/void，没有类可改名）。 */
    private static Optional<String> returnClassOf(String descriptor) {
        int close = descriptor.indexOf(')');
        if (close < 0 || close + 1 >= descriptor.length()) {
            return Optional.empty();
        }
        String returned = descriptor.substring(close + 1);
        if (returned.length() <= 2 || !returned.startsWith("L") || !returned.endsWith(";")) {
            return Optional.empty();
        }
        return Optional.of(dotted(returned.substring(1, returned.length() - 1)));
    }

    /**
     * 按 refmap 的类映射改一个目标类名。
     *
     * <p>没有命中就<b>原样返回</b>：没命中映射是「这张表没管这个类」，不是「这个类不存在」，
     * 由预检按缺口报，不许在这里猜一个名字。
     *
     * @param mixinClass  混合类的点分名（refmap 的键就是它）
     * @param targetClass 目标类名（点分）
     */
    public String renameClass(String mixinClass, String targetClass) {
        // 已经是运行命名空间（intermediary）的形态不再改写：制品这样写就是对的，翻译一次反而会把它挪走。
        // 实测 45 件里有 10 件（krypton 18/18、trinkets 15/15、continuity-forge 13/13、appleskin 7/8 …）
        // 的 targets 本来就是 class_ 名——refmap 只补制品没写的那一半，不改写它已经写对的形态。
        if (MemberNamespace.classify(targetClass, List.of()) == MemberNamespace.INTERMEDIARY) {
            return targetClass;
        }
        String mapped = classRenames.getOrDefault(dotted(mixinClass), Map.of()).get(dotted(targetClass));
        return mapped == null ? targetClass : mapped;
    }

    /**
     * 改名一个成员键：先逐字命中，再按「裸名键 + 描述符相容」唯一命中。
     *
     * <p>为什么需要第二步：refmap 的字段键常常只写名字（{@code "x": "f_40220_:I"}、{@code "wrapped": …}），
     * 而调用方给的是 {@code name+descriptor}（{@code "x:I"}）。逐字匹配在这种情况下永远不中——balm 的
     * {@code setX/setY}、modernfix 的 {@code waterHeight} 等 127 条 @Shadow 因此停在源码名上，
     * 合入阶段再看宿主就是「成员不存在」（{@code MERGE_SHADOW_MEMBER_ABSENT}），把我们的换名缺口算到模组头上。
     *
     * <p>兜底的边界与 {@link #resolve} 一致，且更严：只认「键就是裸名字」的条目（键自己带描述符时描述符不同
     * 就是另一个成员，逐字匹配已经做过），并且当值与请求都带描述符时两者必须相等；同名多条一律不猜。
     *
     * @param mixinClassInternalName 混合类的内部名（refmap 的键就是它）
     * @param member                 {@code name+descriptor}（字段 {@code name:descriptor}），与 refmap 的键同形
     */
    public java.util.Optional<String> renameMemberExact(String mixinClassInternalName, String member) {
        Map<String, Entry> entries = byMixinClass.getOrDefault(mixinClassInternalName, Map.of());
        Entry entry = entries.get(member);
        if (entry != null) {
            return java.util.Optional.of(entry.member());
        }
        String name = methodName(member);
        String descriptor = descriptorOf(member);
        Entry unique = null;
        for (Map.Entry<String, Entry> item : entries.entrySet()) {
            if (!item.getKey().equals(name)) {
                continue;
            }
            if (!descriptorCompatible(descriptor, descriptorOf(item.getValue().member()))) {
                return java.util.Optional.empty();
            }
            if (unique != null) {
                return java.util.Optional.empty();
            }
            unique = item.getValue();
        }
        return unique == null ? java.util.Optional.empty() : java.util.Optional.of(unique.member());
    }

    /**
     * 批量按精确成员键改名，命中就换成运行命名空间的名字，没命中保留原文。
     *
     * <p>输出仍按字典序去重（UMIR 的 {@code shadowMembers} 是排序集合）：两条原始键可能落到同一个
     * 映射后成员，重复项会让合入阶段算两遍。
     */
    public List<String> renameMembersExact(String mixinClassInternalName, List<String> members) {
        java.util.TreeSet<String> renamed = new java.util.TreeSet<>();
        for (String member : members) {
            renamed.add(renameMemberExact(mixinClassInternalName, member).orElse(member));
        }
        return List.copyOf(renamed);
    }

    /**
     * 一次「制品写的成员选择器 → 宿主命名空间成员」的翻译结局，<b>三态</b>。
     *
     * <p>为什么必须三态：{@code @Accessor("biomeContainer")} 与 {@code @At(target = "…")} 里写的是
     * <b>源侧名字</b>，翻不出来有三种完全不同的原因，折成一个「成员不存在」就是把我们的视野缺口
     * 记到模组头上（{@code ACCESSOR_FIELD_ABSENT} 那 85 条与 {@code at.target} 那 82 条都是这么长出来的）：
     *
     * <ul>
     *   <li>{@link Translated}：表里有这一条——连带拿到它<b>声明的真实 owner</b>。字段被写在父类上时，
     *       这个 owner 与 {@code @Mixin} 的目标类不是同一个，只看成员名会在错误的类上找；</li>
     *   <li>{@link Ambiguous}：同名多条、描述符区分不开——不猜，猜错会把注入挪到另一个成员上；</li>
     *   <li>{@link NotInRefmap}：表里没有这个名字，或这份表根本没读到——我方视野问题，不是成员不存在。</li>
     * </ul>
     */
    public sealed interface MemberTranslation {

        /** 翻到了：{@code ownerInternal} 是映射表声明的真实声明类（内部名），表里没写时回落调用方给的 owner。 */
        record Translated(String ownerInternal, String member) implements MemberTranslation {}

        /** 同名多条且描述符不足以区分：不猜。{@code candidates} 是键原文，供记录表点名。 */
        record Ambiguous(String mixinClass, String selector, List<String> candidates) implements MemberTranslation {}

        /**
         * 表里没有这一条。
         *
         * <p>{@code tablePresent} 分开「表读了、里面没这个名字」与「这份表都没拿到」：两者都是我们的债，
         * 但不是同一种，报表要能分开数。
         */
        record NotInRefmap(String mixinClass, String selector, boolean tablePresent)
                implements MemberTranslation {}
    }

    /**
     * 把一个源侧成员选择器翻到本表写下的运行期名字——{@code @Accessor}/{@code @Invoker} 的目标与
     * {@code @At(target = …)} 的落点<b>共用这一个入口</b>。
     *
     * <p>混合类的键两种写法（内部名 / 点分）都试：refmap 的 JSON 键没有统一形态，只试一个方向在
     * 「输入本来就是那个形态」时等于没试。
     *
     * @param mixinClass             混合类（refmap 的键，内部名或点分都行）
     * @param requestedOwnerInternal 调用方手里那个类（判「表里没写 owner」时的回落值，内部名）
     * @param selector               源侧选择器：{@code name}、{@code name(descriptor)}、{@code name:descriptor}
     *                               或带上声明类的 {@code Lowner;name(descriptor)} 形态
     */
    public MemberTranslation translateMember(
            String mixinClass, String requestedOwnerInternal, String selector) {
        String name = methodName(selector);
        String descriptor = descriptorOf(selector);
        // 只走「这张表真的在」的键形态：查不到键与「表里有但没有这一条」是两种结论，
        // 前者用 forms 为空表达，后者在循环里带 tablePresent=true 出来。
        List<String> forms = mixinKeyForms(mixinClass).stream().filter(byMixinClass::containsKey).toList();
        for (String form : forms) {
            Map<String, Entry> entries = byMixinClass.get(form);
            Resolved resolved = resolve(form, selector);
            if (resolved != null && resolved.member() != null && !resolved.member().isBlank()) {
                String owner = resolved.ownerClass() == null || resolved.ownerClass().isBlank()
                        ? requestedOwnerInternal
                        : internalForm(resolved.ownerClass());
                return new MemberTranslation.Translated(owner, resolved.member());
            }
            List<String> candidates = new ArrayList<>();
            for (Map.Entry<String, Entry> entry : entries.entrySet()) {
                if (!methodName(entry.getKey()).equals(name)) {
                    continue;
                }
                if (!descriptor.isEmpty()
                        && !descriptorCompatible(descriptor, descriptorOf(entry.getValue().member()))) {
                    continue;
                }
                candidates.add(entry.getKey());
            }
            if (candidates.size() > 1) {
                return new MemberTranslation.Ambiguous(mixinClass, selector, List.copyOf(candidates));
            }
            return new MemberTranslation.NotInRefmap(mixinClass, selector, true);
        }
        return new MemberTranslation.NotInRefmap(mixinClass, selector, false);
    }

    /** 有没有任何类级映射条目：报表要能区分「refmap 只有成员映射」与「带了类映射」。 */
    public boolean hasClassRenames() {
        return !classRenames.isEmpty();
    }

    /**
     * 这张表本身是否<b>整张</b>落在 SRG（按原文统计，不受投影影响）。Forge 制品的 refmap 就是这种。
     *
     * <p>它描述的是<b>输入形态</b>，不是结论：结论看 {@link #unprojectedSrg()}——
     * 整表 SRG 但每条都投影成功时，一件正常制品不该背任何债。两个判据都要有读者：
     * 报表用它区分「整表 SRG」与「混合命名空间」，转换层用后者决定记不记缺口。
     */
    public boolean mapsToSrgOnly() {
        int srg = namespaceCounts.getOrDefault(MemberNamespace.SRG, 0);
        return srg > 0 && srg == namespaceCounts.values().stream().mapToInt(Integer::intValue).sum();
    }

    /**
     * 落在 SRG 且<b>投影不出来</b>的成员条目原文（排序、去重）；投影成功的不在里面。
     *
     * <p>这是转换层记录的唯一依据：一条都投影不出来与「表里有三条查不到」是两种不同的债，
     * 报表要能分开数。它们是「我们没做到」，不是「成员不存在」。
     */
    public List<String> unprojectedSrg() {
        return List.copyOf(unprojectedSrg);
    }

    /**
     * 一条成员条目的 SRG 投影：{@link SrgMapping} 是 SRG→官方名的唯一实现，这里只负责调用与记录。
     *
     * <p>三种结局都要能区分：本来就<b>不是</b> SRG（原样返回）、投影<b>成功</b>（换成官方名）、
     * 投影<b>失败</b>（保留 SRG 原文并逐条登记）。把失败悄悄当成成功会让选择器落到一个不存在的官方名上，
     * 而把成功当成失败会让一件正常的 Forge 制品背着一条永不清零的债。
     */
    private Entry projectSrg(Entry entry) {
        if (MemberNamespace.classify(entry.member(), List.of()) != MemberNamespace.SRG) {
            return entry;
        }
        if (entry.targetClass() == null) {
            // 值里没写声明类（@Accessor/@Invoker 表就是这种形态，82 条真语料）：SRG→官方名按「声明类 + 成员」查，
            // 没有声明类就查不了。这不是投影失败，是**这一步缺输入**——owner 在转换器手里（@Mixin 的目标类），
            // 那里已有 `mixinSelector.srg` 那条带 owner 的投影。在这里记一笔债等于给正常制品记一条永不清零的记录。
            return entry;
        }
        java.util.Optional<String> official =
                srgMapping.flatMap(mapping -> mapping.projectMember(entry.targetClass(), entry.member()));
        if (official.isPresent()) {
            return new Entry(entry.targetClass(), official.get());
        }
        unprojectedSrg.add((entry.targetClass() == null ? "<未写声明类>" : entry.targetClass()) + " " + entry.member());
        return entry;
    }

    /** 是否有任何映射条目：制品声明了 refmap 却是空表时，下游要知道它没提供任何信息。 */
    public boolean isEmpty() {
        return byMixinClass.isEmpty() && classRenames.isEmpty();
    }

    /**
     * 值形态读不懂的条目原文（排序、去重）。
     *
     * <p>调用方据此记一条能力缺口：这些条目不参与解析，等于那张表在这几行上是空的。
     * 数量本身也是证据——一条读不懂说明我们少支持一种写法，一百条说明这个制品的表我们基本没读懂。
     */
    public List<String> unreadableValues() {
        return List.copyOf(unreadableValues);
    }

    /**
     * 裸名选择器（{@code @Inject(method = "tick")}）按<b>制品自己的 refmap</b> 投影的三态结局。
     *
     * <p><b>为什么必须是三态</b>：裸名在宿主成员表里查不到有三种完全不同的原因，把它们折成一个「成员不存在」
     * 就是把我们的视野缺口记到模组头上：
     *
     * <ul>
     *   <li>{@link Projected}：refmap 里有这一条、且它声明的 owner 就是本次目标类——投影成宿主成员名，继续解析；</li>
     *   <li>{@link NotCovered}：refmap 里根本没有这个名字——**我们的债**（{@code TARGET_MEMBER_NOT_INDEXED} 一类），
     *       不是「模组的成员不存在」；</li>
     *   <li>{@link ForeignOwner}：refmap 有这一条，但它声明在另一个类上——不投影，且必须可见（调用方落一行），
     *       因为「refmap 说这条不属于我」与「我们不认识这个名字」在玩家眼里长得一样。</li>
     * </ul>
     */
    public sealed interface BareProjection {

        /** refmap 覆盖了这个裸名，且它声明的 owner 就是目标类：{@code member} 是宿主成员的 {@code name+descriptor}。 */
        record Projected(String ownerClass, String member) implements BareProjection {}

        /** refmap 里没有这个名字：看不见的是我们，不是模组。 */
        record NotCovered(String mixinClass, String name) implements BareProjection {}

        /** refmap 有这一条，但它声明在别的类上：不投影，调用方必须把这件事落成一行可见记录。 */
        record ForeignOwner(String ownerClass, String member) implements BareProjection {}

        /**
         * 这一份混合类**没有可用的表**（制品没带 refmap，或表里没有这个混合类）。
         *
         * <p>它必须与 {@link NotCovered} 分开：后者是「表读了、里面没这个名字」（我方可判的债），
         * 前者是「表都没拿到」（连判都没有依据）。折成一个返回值，就是把「我们没取到」写成「查到了没有」。
         */
        record Unavailable(String mixinClass, String name) implements BareProjection {}
    }

    /** 混合类键的候选写法（去重、保序）：原名 → 点分 → 内部名。 */
    public static java.util.List<String> mixinKeyForms(String mixinClass) {
        java.util.LinkedHashSet<String> forms = new java.util.LinkedHashSet<>();
        forms.add(mixinClass);
        forms.add(mixinClass.replace('/', '.'));
        forms.add(mixinClass.replace('.', '/'));
        return java.util.List.copyOf(forms);
    }

    /** 类名的内部名形态：refmap 的 owner 常是点分，比较前统一成斜杠。 */
    private static String internalForm(String className) {
        return className == null ? "" : className.replace('.', '/');
    }

    /**
     * 把一个裸名按本表投影到宿主命名空间（三态见 {@link BareProjection}）。
     *
     * <p>查表复用 {@link #resolve}：它先按原文命中 refmap 的键，再按「同名 + 描述符相容」兜底，兜底只在唯一时成立。
     * 混合类的键两种写法（内部名 / 点分）都要试——refmap 的 JSON 键没有统一形态。
     *
     * @param mixinClassInternalName 混合类（refmap 的键）
     * @param targetClassInternalName 已经翻译到宿主命名空间的目标类（判 {@link BareProjection.ForeignOwner} 用）
     * @param name 制品里写的裸名，例如 {@code tick}
     */
    public BareProjection projectBareName(
            String mixinClassInternalName, String targetClassInternalName, String name) {
        // 混合类的键**三种写法都可能出现**：调用方给点分（IR 的 `className` 就是点分），
        // refmap 的 JSON 键在真实制品里是内部名，而 `refMaps` 那张 Map 又被按内部名登记。
        // 只试一个方向（斜杠→点）在「输入本来就是点分」时等于没试——这正是投影一条都没发生的原因。
        Resolved resolved = null;
        for (String candidate : mixinKeyForms(mixinClassInternalName)) {
            resolved = resolve(candidate, name);
            if (resolved != null) {
                break;
            }
        }
        if (resolved == null || resolved.member() == null || resolved.member().isBlank()) {
            return new BareProjection.NotCovered(mixinClassInternalName, name);
        }
        // owner 的写法两种都有：refmap 里常见点分（`net.minecraft.class_3218`），调用方给的是内部名。
        // 只比「同一个类」，不因点斜杠把命中的一条判成外类——那会把刚刚投好的影记成 ForeignOwner。
        // 对外一律交**内部名**：整条链（宿主类表、成员表、调用方）都用斜杠形态，交点分会让下游多一次换算，
        // 而「两处各换一次」正是坐标对不上的老路。
        String owner = internalForm(resolved.ownerClass());
        if (!internalForm(targetClassInternalName).equals(owner)) {
            return new BareProjection.ForeignOwner(owner, resolved.member());
        }
        return new BareProjection.Projected(owner, resolved.member());
    }

    /**
     * 一次成员解析结果。
     *
     * @param member      intermediary 成员（{@code name(descriptor)} 或 {@code name:descriptor}）
     * @param ownerClass  映射表声明的真实声明类（可能不是 {@code @Mixin} 写的那一层）；没给就是 {@code null}
     * @param exact       是否命中 refmap 的<b>原样键</b>（上游 {@code ReferenceMapper.remap} 只有原样键查找：
     *                    {@code classMappings.get(reference)}，查不到就原样返回、没有任何前缀匹配）。
     *                    前缀兜底（键以 {@code *} 结尾、选择器以其前缀开头）是我们自己的启发式，
     *                    上游没有这一步——所以这一档 {@code exact} 必须是 {@code false}，
     *                    让消费者知道「这个映射是表没写的，我们替它猜的」。
     */
    public record Resolved(String member, String ownerClass, boolean wildcard, String prefix, boolean exact) {

        /**
         * {@code prefix} 是通配前缀（键去掉 {@code *}）；非通配时是空串。
         *
         * <p>用空串而不是 {@code null} 表示「没有前缀」：{@code null} 在这个类型里只留给
         * 「没写」这一种含义（{@link #resolve} 返回 {@code null} 表示查不到），
         * 两种含义混成一个值会让下游分不清「没有」和「不知道」。
         */
        public Resolved {
            prefix = prefix == null ? "" : prefix;
        }

        /** 精确命中的便捷构造：没有通配。 */
        public Resolved(String member, String ownerClass) {
            this(member, ownerClass, false, "", true);
        }

        /**
         * 带通配位的构造：原样键命中（{@code exact=true}）。
         *
         * <p>只有「选择器文本与 refmap 键逐字相同」这一档才允许走这个构造——
         * 前缀兜底命中的那一档必须走五参构造并把 {@code exact} 置 {@code false}。
         */
        public Resolved(String member, String ownerClass, boolean wildcard, String prefix) {
            this(member, ownerClass, wildcard, prefix, true);
        }
    }

    /**
     * 在某个混合类的表里查一个选择器。
     *
     * <p>先按原样匹配（refmap 的键就是源码里写的形态）；原样没有时按「方法名 + 描述符同名」兜底：
     * 一份 refmap 里同名方法重载到不同目标的概率远低于「我们引用时省略了参数名」。兜底只在<b>唯一</b>时成立，
     * 多条候选一律视为查不到——猜错了会把注入挪到另一个方法。
     */
    public Resolved resolve(String mixinClassInternalName, String selector) {
        // 没有这张表时取空表：查不到就是查不到，结论从下面的候选判定里自然得出，不做空分支早退。
        Map<String, Entry> entries = byMixinClass.getOrDefault(mixinClassInternalName, Map.of());
        Entry exact = entries.get(selector);
        if (exact != null) {
            // 键以 * 结尾是 Mixin 的前缀通配（"setupAnim*" 命中所有同前缀方法），
            // 这个事实必须在返回里活下来：原样键命中时，上游 MemberInfo.parse 先经 ReferenceMapper.remap
            // 把选择器整串替换成表值，量词随替换消失（或随值保留）；消费方据此承载代表落点。
            // 原样键命中：exact=true。
            return new Resolved(
                    exact.member(),
                    exact.targetClass(),
                    selector.endsWith("*"),
                    selector.endsWith("*") ? selector.substring(0, selector.length() - 1) : "",
                    true);
        }
        for (Map.Entry<String, Entry> item : entries.entrySet()) {
            String key = item.getKey();
            if (key.endsWith("*") && selector.startsWith(key.substring(0, key.length() - 1))) {
                // 前缀兜底是我们自己的启发式，上游没有这一步查找：exact=false 必须带出去，
                // 消费方不能把「表没写、我们替它猜的映射」当成表的事实。
                return new Resolved(
                        item.getValue().member(),
                        item.getValue().targetClass(),
                        true,
                        key.substring(0, key.length() - 1),
                        false);
            }
        }
        String wanted = methodName(selector);
        String descriptor = descriptorOf(selector);
        List<Entry> candidates = new ArrayList<>();
        for (Map.Entry<String, Entry> item : entries.entrySet()) {
            if (methodName(item.getKey()).equals(wanted)) {
                candidates.add(item.getValue());
            }
        }
        if (candidates.size() > 1 && !descriptor.isEmpty()) {
            // 同名多条时，选择器自己带的描述符是我们唯一的区分依据；相容的恰好一条才用它，
            // 一条都不相容或多于一条都返回空——猜错了会把注入挪到另一个重载上。
            List<Entry> compatible = new ArrayList<>();
            for (Entry candidate : candidates) {
                if (descriptorCompatible(descriptor, descriptorOf(candidate.member()))) {
                    compatible.add(candidate);
                }
            }
            candidates = compatible;
        }
        if (candidates.size() == 1) {
            return new Resolved(candidates.get(0).member(), candidates.get(0).targetClass());
        }
        return null;
    }

    /**
     * refmap 的值拆成「真实声明类 + 成员」。
     *
     * <p>两种形态都是真实的，必须都认：
     *
     * <ul>
     *   <li><b>方法条目</b> {@code L<class_3215>;method_12121(IILnet/minecraft/class_2806;Z)L…;}
     *       —— 值自带声明类，于是同时给出 owner；</li>
     *   <li><b>字段条目</b> {@code field_34556:Lnet/minecraft/class_7522;} —— 值<b>不带</b> {@code L…;}
     *       前缀，owner 由 {@code @Accessor}/{@code @Shadow} 所在混合类的目标类给出。</li>
     * </ul>
     *
     * <p><b>曾经只认方法形态</b>，字段条目因此被判「值不是 L…;」而<b>静默丢弃</b>：c2me 的
     * {@code @Accessor} 选择器（{@code biomeContainer} 这类字段名）全部查不到映射，预检把它们报成
     * 「目标成员解析不到」——看起来像模组写错，其实是我们把映射表读丢了一半。字段条目现在照样进表，
     * owner 留 {@code null} 表示「这张表没写它属于谁」。
     *
     * <p>形态还是不认识时返回 {@code null}，由调用方记一条「表里有条目我们读不懂」，
     * 不许静默丢——那条正是「查不到 ≠ 不存在」这条判据要守住的地方。
     */
    private static Entry split(String mapped) {
        // 构造器名原样作值：`<init> -> <init>`（上游 AP 对 `@Inject(method="<init>")` 这类引用写的 identity 对照）。
        // 它说的是「这个名字不改」，查得到自己就是全部语义——按「读不懂」记债会给正常制品凭空记一条账。
        if (mapped.equals("<init>") || mapped.equals("<clinit>")) {
            return new Entry(null, mapped);
        }
        if (mapped.startsWith("L")) {
            int semicolon = mapped.indexOf(';');
            // `L<声明类>;成员` 的判据是「第一个 `;` 之前是一段类名」：取值必须看 `;` 之前那段是不是类名，
            // 不能只看首字母是 `L`。真实锚：字段名 `LONG_CROSS` 的值 `LONG_CROSS:Lnet/minecraft/…/VoxelShape;`
            // 也以 L 开头、也含 `;`，按首字母判会把 `ONG_CROSS:Lnet/minecraft/…/VoxelShape` 当类名、
            // 把这条合法字段条目记成「读不懂」（Steam_Rails 的 AccessorTrackBlockOutline 三条）。
            if (semicolon > 0 && semicolon + 1 < mapped.length() && isOwnerForm(mapped.substring(1, semicolon))) {
                String owner = mapped.substring(1, semicolon).replace('/', '.');
                return new Entry(owner, mapped.substring(semicolon + 1));
            }
        }
        int colon = mapped.indexOf(':');
        if (colon > 0 && colon + 1 < mapped.length() && isDescriptor(mapped.substring(colon + 1))) {
            return new Entry(null, mapped);
        }
        // 无声明类的成员形态：`method_31727(Lnet/minecraft/class_5562;)V`。
        // Forge/NeoForge 的 @Accessor/@Invoker 表（MixinGradle 生成）就是这么写的：真语料 18 件、82 条
        // （lithium 的 `setWrapped`/`set`、create 的 13 条、journeymap 的 11 条…）。此前它落进「读不懂」，
        // 于是 @Invoker 的选择器停在源码名上，预检报成员不存在——看起来像模组写错，其实是我们把表读丢了一半。
        // owner 留 null：这张表没说它属于谁，拿 @Mixin 的目标类当 owner 的投影在转换器里做。
        int paren = mapped.indexOf('(');
        if (paren > 0
                && looksLikeMemberName(mapped.substring(0, paren))
                && looksLikeMethodDescriptor(mapped.substring(paren))) {
            return new Entry(null, mapped);
        }
        return null;
    }

    /** 成员名前半段：标识符，或构造器名字面量 {@code <init>}/{@code <clinit>}。 */
    private static boolean looksLikeMemberName(String name) {
        if (name.equals("<init>") || name.equals("<clinit>")) {
            return true;
        }
        if (name.isEmpty() || !Character.isJavaIdentifierStart(name.charAt(0))) {
            return false;
        }
        return name.chars().allMatch(Character::isJavaIdentifierPart);
    }

    /** 方法描述符形态：{@code (...)} 加一个返回类型（基本类型首字符、{@code L…;}、{@code […}、{@code V}）。 */
    private static boolean looksLikeMethodDescriptor(String descriptor) {
        int close = descriptor.indexOf(')');
        if (!descriptor.startsWith("(") || close < 0 || close + 1 >= descriptor.length()) {
            return false;
        }
        String returned = descriptor.substring(close + 1);
        return returned.length() == 1 && "VZBCSIJFD".indexOf(returned.charAt(0)) >= 0
                || returned.startsWith("L") && returned.endsWith(";")
                || returned.startsWith("[");
    }

    /** 字段描述符形态：{@code L…;}、{@code […}，或单字符基本类型（{@code I}/{@code J}/{@code Z} 等）。 */
    private static boolean isDescriptor(String descriptor) {
        if (descriptor.isEmpty()) {
            return false;
        }
        char first = descriptor.charAt(0);
        return first == 'L' ? descriptor.endsWith(";") : first == '[' || "ZBCSIJFD".indexOf(first) >= 0;
    }

    /**
     * 取选择器里的方法名：{@code add(Ljava/lang/Object;)V} → {@code add}，{@code add:()V} → {@code add}。
     *
     * <p>refmap 的键有三种真实写法，键与调用方给的选择器未必同形，所以两边都先归一到方法名再比：
     * 裸名（{@code initWidgets}）、名字带描述符（{@code initWidgets()V}）、冒号分隔（{@code initWidgets:()V}）。
     * 冒号只在右边<b>确实是描述符</b>时才切——否则 {@code foo:bar} 这种名字会被我们腰斩，
     * 变成「查不到」而模组是对的。
     */
    private static String methodName(String selector) {
        String text = selector;
        if (text.startsWith("L")) {
            int semicolon = text.indexOf(';');
            if (semicolon > 0 && semicolon + 1 < text.length()) {
                text = text.substring(semicolon + 1);
            }
        }
        int cut = text.length();
        int paren = text.indexOf('(');
        if (paren >= 0) {
            cut = paren;
        }
        int colon = text.indexOf(':');
        if (colon > 0 && colon < cut) {
            String after = text.substring(colon + 1);
            // 方法描述符以 '(' 开头（`initWidgets:()V`），字段描述符走 isDescriptor（`level:I`）。
            if (after.startsWith("(") || isDescriptor(after)) {
                cut = colon;
            }
        }
        return text.substring(0, cut);
    }

    /**
     * 成员键里的描述符部分；没有就是空串。
     *
     * <p>三种写法都是真语料里有的：{@code name(desc)ret}、{@code name:desc}、{@code Lowner;name(desc)ret}。
     * 空串表示「这份数据没带描述符」，与「描述符不匹配」是两件事——前者不能拿来当否决依据。
     */
    private static String descriptorOf(String member) {
        String text = member;
        if (text.startsWith("L")) {
            int semicolon = text.indexOf(';');
            if (semicolon > 0 && semicolon + 1 < text.length()) {
                text = text.substring(semicolon + 1);
            }
        }
        int paren = text.indexOf('(');
        if (paren >= 0) {
            return text.substring(paren);
        }
        int colon = text.indexOf(':');
        return colon >= 0 ? text.substring(colon + 1) : "";
    }

    /** 描述符相容：任一侧没写描述符就无法否决，两侧都写了就必须相等。 */
    private static boolean descriptorCompatible(String left, String right) {
        return left.isEmpty() || right.isEmpty() || left.equals(right);
    }

    private static List<Map.Entry<String, JsonNode>> sorted(JsonNode node) {
        List<Map.Entry<String, JsonNode>> items = new ArrayList<>();
        node.fields().forEachRemaining(items::add);
        items.sort(Comparator.comparing(Map.Entry::getKey));
        return items;
    }
}
