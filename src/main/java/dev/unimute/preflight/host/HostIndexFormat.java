package dev.unimute.preflight.host;

import java.util.List;

/**
 * 宿主索引产物的格式常量：产物内的 entry 名、生成期缺陷码、垫片包前缀、provenance 键名。
 *
 * <p>这一栏从 {@link HostIndexJarBuilder} 里搬出来（S1-1），理由是它们是**产物与消费者之间的约定**：
 * {@code HostTypeAliases}、{@code TableVerify}、{@code JarInjectionTargetRegistry} 与 25 个用例都按这些名字取值。
 * 搬走之后 {@code HostIndexJarBuilder} 保留同名的转发常量（编译期常量，值相同），所以对消费方零改动；
 * 这里是唯一的定义处，改值只改这一处。
 *
 * <p>本类不含逻辑：只有 {@link #isShimPackage} 一个判据，因为「哪些包算我们的垫片面」是格式的一部分。
 */
final class HostIndexFormat {

    private HostIndexFormat() {}

    /** 产物自证表：{@code key=value}，消费方凭它判「这份产物是哪一版生成器、从哪一份字节建的」。 */
    static final String PROVENANCE_ENTRY = "META-INF/unimute-host-index.properties";

    /**
     * 逐包类数记录表：{@code 包<TAB>源 jar 类数<TAB>产物类数}，一行一个包，按包名升序。
     *
     * <p>为什么这张表必须进产物：源 jar 与产物<b>不在同一个命名空间</b>。{@code com/mojang/blaze3d/platform/NativeImage}
     * 在 intermediary 里叫 {@code net/minecraft/class_1011}（官方 tiny 表里逐行可查），所以拿两份 jar 的包路径直接相减，
     * 会把每一个被映射过的类都算成「少收了」——那不是缺口，是拿两套名字比大小。表按<b>投影后</b>的包记录，
     * 于是逐包对照不需要读者再做一次命名空间换算；产物里多出来的包（overlay、垫片）也各占一行，不会被并进源那几行。
     */
    static final String PACKAGE_LEDGER_ENTRY = "META-INF/unimute-host-index-packages.tsv";

    /**
     * 产物比源 jar 少收了类时的码。
     *
     * <p>它不是拒绝码（那条通道讲「哪个制品因为哪条条款被拒」），而是**生成期缺陷**：索引生成器自己收漏了类，
     * 后面所有「这个类不存在」的结论都会集体错到模组头上。所以这条必须以一行带码的正文抛出来，
     * 附逐包差额清单（哪个包、少哪几个类名），不许只报一个总数。
     */
    static final String COVERAGE_GAP_CODE = "HOST_INDEX_COVERAGE_GAP";

    /**
     * 产物里某个类方法/字段条数少于源 jar 时的码。
     *
     * <p>与 {@link #COVERAGE_GAP_CODE} 是一对：那条管「类在不在」，这条管「**类里面还有什么**」。
     * 只有类级闸门时，一个只剩名字、成员表全空的类会安静通过——它在索引里长得像个正常类，
     * 下游按名字找成员必然落空，而落空的结论会被写成「模组声明不存在」。
     */
    static final String MEMBER_GAP_CODE = "HOST_INDEX_MEMBER_GAP";

    /**
     * 垫片类清单：一个类一行（点分、升序）。
     *
     * <p>为什么必须单独一张表：从索引 jar 建索引时，一个 jar 只有一个来源种类，读不到每个类原来的来源。
     * 消费方按这张表把对应类的**成员覆盖**降成 {@code PARTIAL}——那些类的成员表按构造不全
     * （{@code ForgeHooksClient} 我们只有 2 个方法、上游数百个），「它没有成员 X」不许当结论。
     * 类本身仍然在场：它确实是我们发的字节。
     */
    static final String SHIM_ENTRY = "META-INF/unimute-shim-classes.tsv";

    /**
     * 垫片类里**成员面已按上游核对过**的那一批（点分、一行一个、升序）。
     *
     * <p>两份名单是两条轴：{@link #SHIM_ENTRY} 回答「哪个类是我们的垫片」（覆盖一律 {@code PARTIAL}），
     * 这张表回答「哪几个垫片类的成员面已经核全」（覆盖可以当 {@code COMPLETE}）。只有已经在
     * {@link #SHIM_ENTRY} 里的类才可能进这张表——免得凭一张手写清单把一个宿主类升级成我们的垫片面。
     *
     * <p>声明由**产出方**给：loader-dist 里同名的 {@code META-INF/unimute-shim-complete.tsv}，
     * 生成器读到它才照抄进索引。生成器自己不看上游 API 面，它没有核对的资格。
     */
    static final String SHIM_COMPLETE_ENTRY = "META-INF/unimute-shim-complete.tsv";

    /**
     * 垫片包前缀（L5 给的事实：同一只 loader jar 里 {@code dev/unimute/**} 是加载器本体，不是垫片）。
     *
     * <p><b>{@code org/apache/} 收窄成 {@code org/apache/logging/}，依据三条：</b>
     * <ol>
     *   <li>垫片树里 {@code org/apache/} 下只有两族：{@code logging/log4j}（10 个类，模组会链）
     *       与 {@code maven/artifact/versioning}（2 个类，Maven 版本解析，构建期用，运行期没有模组会链）；</li>
     *   <li>{@code org/apache/commons/**} 是上游库（commons-lang3/commons-io），归库面不归垫片面：
     *       实测 42 件 1.20.1 制品里有 165 条引用落在 {@code org/apache/commons/**}，收窄前会被
     *       {@link #isShimPackage} 记成「垫片需求」，于是「你没放库」被统计成「你缺垫片」；</li>
     *   <li>运行时那份清单（{@code HostClassLoader.SHIM_PREFIXES}）本来就不含 {@code org/apache/}，
     *       两处刻度不一致正是本类搬出前那段注释里点名的毛病。</li>
     * </ol>
     *
     * <p>收窄对 log4j 的行为**不变**：{@code org/apache/logging/log4j/**} 仍在前缀内。
     */
    static final List<String> SHIM_PREFIXES = List.of(
            "net/minecraftforge/", "net/fabricmc/", "org/spongepowered/", "org/apache/logging/",
            "cpw/mods/", "net/neoforged/");

    /**
     * 这个类名是不是落在垫片包里（{@code net/minecraftforge/**} 这类）。
     *
     * <p>给「索引里查不到的点名」用：查不到时 {@code kindOf} 为空，判不出它是不是我们的垫片面，
     * 只能按包前缀判。前缀表与生成器取垫片面时是同一份，两处各写一份就会出现
     * 「生成器算它是垫片、统计算它不是」这种对不上的刻度。
     */
    static boolean isShimPackage(String className) {
        String internal = className.replace('.', '/');
        return SHIM_PREFIXES.stream().anyMatch(internal::startsWith);
    }

    /**
     * 同一类型的两个名字：{@code mojmap<TAB>intermediary}，逐行升序。
     *
     * <p>为什么必须是产物内部的一张表：overlay 带进来的类（{@code com/mojang/blaze3d/vertex/PoseStack}）
     * 与基础侧的 {@code net/minecraft/class_4587} 是**同一个类型**，两张成员表分属 mojmap / intermediary。
     * 消费方拿着一个名字时要知道另一个叫什么，否则「跨侧比成员」会得出「成员不存在」这种假缺口。
     *
     * <p>只有两边名字**不同**的类才有一行；同名（identity）不写行——这是本文件里唯一一处
     * 「同名 ⇒ 不写」成立的地方，因为它写的就是「两个名字」这张对照，同名的类没有第二个名字可写。
     */
    static final String TYPE_ALIAS_ENTRY = "META-INF/unimute-type-alias.tsv";

    /**
     * yarn ↔ intermediary 的对照，**单独一张**，不与 {@link #TYPE_ALIAS_ENTRY} 混。
     *
     * <p>混起来就成了「三个名字」的表：mojmap↔intermediary 是同一类型的两个名字，
     * yarn↔intermediary 是另一族命名体系的两个名字，读者会分不清哪一对在同一侧。
     * 每行 {@code yarn 内部名	yarn 对应的 intermediary 内部名}，升序，无表头，同名不写行。
     */
    static final String YARN_ALIAS_ENTRY = "META-INF/unimute-yarn-alias.tsv";

    /**
     * 「一个类的全部已知名字 → 规范键」的名字表。
     *
     * <p>与 {@link #TYPE_ALIAS_ENTRY} 的区别不是格式，是<b>谁保证完整</b>：旧表是「拿条目名去表里问一次」的产物，
     * 问不到就没有行（实测 7413 个有条目的类里 5992 个没有行）；这张表在建索引时由同一批映射源<b>生成</b>，
     * 每个规范键的全部已知写法一次写完，完整性由构造保证，不靠谁记得补。
     */
    static final String NAME_INDEX_ENTRY = "META-INF/unimute-name-index.tsv";

    /**
     * 本次并进索引的补丁成员台账：{@code owner / name / descriptor / access / 来源补丁 / 规范补丁 id}。
     *
     * <p>原版成员带四套命名，补丁成员没有官方映射条目；这份台账给每个补丁成员记下它来自哪一条补丁，
     * 读的人能回查，不用拿索引反推来源。
     */
    static final String PATCHED_MEMBERS_ENTRY = "META-INF/unimute-patched-members.tsv";

    /**
     * 这份产物由<b>哪张表</b>生成的三键：命名空间、表名、表的 sha256。
     *
     * <p>为什么必须是产物里的三行、而不是只在 stdout 印一次：索引产物只有内容、没有版本。少了这三行，
     * 消费方（{@code AccessTransformerSurfaceMain} 一类的按名查成员的判据）拿到一份成员名对不上的产物时，
     * 能想到的只有两种解释——「表里本来就缺这一行」与「我们生成时把名字写漏了」——而这三种键连同
     * {@code source.jar.sha256} 才是分辨它们的唯一凭据：类名与成员名来自哪一份字节、换名用的是哪一份表。
     *
     * <p>实测教训（2026-12-19）：喂给 AT 承载面的原版 jar 与表<b>不同源</b>时，产出的是一整片
     * 「字节里没有」的假缺口，而日志里 `source.jar` 与表 sha 分处两处、谁也没把它们并排看过。
     */
    static final String MAPPING_NAMESPACE = "mapping.namespace";

    /** 见 {@link #MAPPING_NAMESPACE}：表文件名（不含路径——路径换机器就变，内容不变）。 */
    static final String MAPPING_TABLE = "mapping.table";

    /** 见 {@link #MAPPING_NAMESPACE}：表的 sha256，消费方拿它与表自己的自述对撞。 */
    static final String MAPPING_TABLE_SHA256 = "mapping.table.sha256";

    /**
     * 这份索引是按**哪一版 Minecraft 的字节**建的。
     *
     * <p>为什么必须有这一格：生成器指纹只回答「判据是哪一版」，它答不了「字节是哪一版」。实测那次事故
     * 就是这一格空着——同一版生成器产出的 1.21.1 索引喂进 1.20.1 的判据，指纹与格式全对，于是未解析构造器
     * 从 4 条涨到 24 条，而结论集体指向模组。来源与判据是两条轴，缺一条就只能解释一半。
     */
    static final String SOURCE_MINECRAFT_VERSION = "source.minecraft.version";

    /**
     * provenance 必须齐全的项。少了一项，消费方分辨不出「接口本来没字段」与「我们写漏了」。
     *
     * <p>{@link #SOURCE_MINECRAFT_VERSION} **刻意不在这张清单里**，而由 {@code provenanceChecks}
     * 单独判（写了且不同 ⇒ 拒；没写 ⇒ 记 {@code absent}，三态与归因行都如实说出来）。理由是两个方向都
     * 有代价：把它列进来，所有按老格式手写的产物与夹具会一起被判死，而它们的字节并没有错——只是当时
     * 还没有这一格；不列进来，就只能靠「写错必拒」这一半挡住事故，另一半（没写）如实印成「证明不了」。
     * 判据不许两处：这两半都在 {@code provenanceChecks} 里，别在消费点再写一份。
     */
    static final List<String> PROVENANCE_KEYS = List.of(
            "source.classes",
            "source.interfaces",
            "source.classes.with.fields",
            "mapped.member.ratio",
            "classes.with.zero.mapped.members",
            "generator",
            "generator.class.sha256");

    /**
     * 索引产物的格式版本。消费方读到别的版本必须带码拒，不许按老格式硬读。
     *
     * <p>为什么版本要写进产物而不是留给读者猜：{@code /1} 没有来源维度（每个类的成员覆盖一律当作 COMPLETE），
     * 拿它当基准会把「垫片面没写到的成员」判成模组缺陷——那是本项目最贵的一类误判，且不会在任何断言上显形。
     */
    static final String INDEX_FORMAT = "unimute-host-index/2";
}
