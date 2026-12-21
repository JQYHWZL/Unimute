package dev.unimute.preflight.host;

import java.io.IOException;
import java.io.InputStream;
import java.io.OutputStream;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.nio.file.StandardCopyOption;
import java.security.MessageDigest;
import java.security.NoSuchAlgorithmException;
import java.time.LocalDateTime;
import java.util.ArrayList;
import java.util.Collections;
import java.util.Enumeration;
import java.util.HexFormat;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Objects;
import java.util.Set;
import java.util.TreeMap;
import java.util.TreeSet;
import java.util.zip.ZipEntry;
import java.util.zip.ZipFile;
import java.util.zip.ZipInputStream;
import java.util.zip.ZipOutputStream;
import org.objectweb.asm.ClassReader;
import org.objectweb.asm.ClassVisitor;
import org.objectweb.asm.ClassWriter;
import org.objectweb.asm.FieldVisitor;
import org.objectweb.asm.MethodVisitor;
import org.objectweb.asm.Opcodes;

/**
 * 把真实客户端 jar 投影成「宿主类结构索引 jar」：每个宿主类只保留
 * <b>类名、父类、字节码里声明的方法 name+descriptor</b>，并按给定的命名空间对照表改名。
 *
 * <h2>为什么是投影而不是可运行的重映射 jar</h2>
 *
 * <p>{@link HostClassIndex} 只读上面这三类事实（它按 {@code SKIP_CODE|SKIP_DEBUG|SKIP_FRAMES} 解析，
 * 代码与注解本来就不进索引）。因此产物与「用 ASM 完整重映射客户端 jar」对索引的输入完全等价，却不需要把
 * 一份 23 MB 混淆字节码的代码段、注解、调试信息重写一遍——那部分重写一旦有偏差，索引里看不出来，
 * 却会让后来想直接用这份 jar 的人踩坑。产物因此<b>明确不是可运行宿主</b>，只作索引输入；这一点写在
 * jar 的 {@code META-INF/unimute-host-index.properties} 里，也写在这里。
 *
 * <p><b>骨架索引不能拿去 {@code defineClass}。</b>方法体整段没写，JVM 校验类时会对非 native、非 abstract 的
 * 方法报 {@code ClassFormatError: Absent Code attribute}，而且报的是<b>它引用的那个类</b>，不是你想定义的那个
 * ——看起来像「被测类坏了」。要反射枚举成员就换一份带代码的真客户端 jar；索引只回答「这个名字+描述符在不在」。
 *
 * <h2>一次只投影一个命名空间</h2>
 *
 * <p>一份索引对应一个命名空间（本仓库用 {@code mojmap} 给 NeoForge 制品、{@code intermediary} 给 Fabric 制品），
 * 因为同一个类在两个命名空间里的事实并不总是相同：客户端 jar 里有 13 个类 intermediary 不给对照
 * （例如 {@code com/mojang/blaze3d/systems/RenderSystem}），它们的类名在两个命名空间里相同，而方法名一边是
 * 混淆名、一边是 mojmap 名。把两套硬合进一个 jar 只能靠「谁先写谁算」或者求方法集并集——
 * 前者静默偏袒一边，后者凭空多出一批谁也不声明的方法。所以这里只投影一份，命名空间由调用方选定，
 * 宿主进程本来就只活在一个命名空间里。
 *
 * <h2>确定性</h2>
 *
 * <p>条目按名字排序，时间戳固定，同一个客户端 jar + 同一份映射两次投影得到逐字节相同的产物（sha256 相等）。
 */
public final class HostIndexJarBuilder {

    private static final String CLASS_SUFFIX = ".class";

    /** 被投影的那一列：这些包里的类名属于另一套命名空间，混进来这份产物就无法自证。 */
    private static final String VANILLA_PACKAGE = "net/minecraft/";
    private static final String JAR_SUFFIX = ".jar";
    private static final String JAR_METADATA_PREFIX = "META-INF/";
    public static final String PROVENANCE_ENTRY = "META-INF/unimute-host-index.properties";

    /**
     * 逐包类数记录表：{@code 包<TAB>源 jar 类数<TAB>产物类数}，一行一个包，按包名升序。
     *
     * <p>为什么这张表必须进产物：源 jar 与产物<b>不在同一个命名空间</b>。{@code com/mojang/blaze3d/platform/NativeImage}
     * 在 intermediary 里叫 {@code net/minecraft/class_1011}（官方 tiny 表里逐行可查），所以拿两份 jar 的包路径直接相减，
     * 会把每一个被映射过的类都算成「少收了」——那不是缺口，是拿两套名字比大小。表按<b>投影后</b>的包记录，
     * 于是逐包对照不需要读者再做一次命名空间换算；产物里多出来的包（overlay、垫片）也各占一行，不会被并进源那几行。
     */
    public static final String PACKAGE_LEDGER_ENTRY = "META-INF/unimute-host-index-packages.tsv";

    /**
     * 产物比源 jar 少收了类时的码。
     *
     * <p>它不是拒绝码（那条通道讲「哪个制品因为哪条条款被拒」），而是**生成期缺陷**：索引生成器自己收漏了类，
     * 后面所有「这个类不存在」的结论都会集体错到模组头上。所以这条必须以一行带码的正文抛出来，
     * 附逐包差额清单（哪个包、少哪几个类名），不许只报一个总数。
     */
    public static final String COVERAGE_GAP_CODE = "HOST_INDEX_COVERAGE_GAP";

    /**
     * 产物里某个类方法/字段条数少于源 jar 时的码。
     *
     * <p>与 {@link #COVERAGE_GAP_CODE} 是一对：那条管「类在不在」，这条管「**类里面还有什么**」。
     * 只有类级闸门时，一个只剩名字、成员表全空的类会安静通过——它在索引里长得像个正常类，
     * 下游按名字找成员必然落空，而落空的结论会被写成「模组声明不存在」。
     */
    public static final String MEMBER_GAP_CODE = "HOST_INDEX_MEMBER_GAP";

    /**
     * 垫片类清单：一个类一行（点分、升序）。
     *
     * <p>为什么必须单独一张表：从索引 jar 建索引时，一个 jar 只有一个来源种类，读不到每个类原来的来源。
     * 消费方按这张表把对应类的**成员覆盖**降成 {@code PARTIAL}——那些类的成员表按构造不全
     * （{@code ForgeHooksClient} 我们只有 2 个方法、上游数百个），「它没有成员 X」不许当结论。
     * 类本身仍然在场：它确实是我们发的字节。
     */
    public static final String SHIM_ENTRY = "META-INF/unimute-shim-classes.tsv";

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
    public static final String SHIM_COMPLETE_ENTRY = "META-INF/unimute-shim-complete.tsv";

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
     *       两处刻度不一致正是本文件第 105 行注释里点名的毛病。</li>
     * </ol>
     *
     * <p>收窄对 log4j 的行为**不变**：{@code org/apache/logging/log4j/**} 仍在前缀内。
     */
    private static final List<String> SHIM_PREFIXES = List.of(
            "net/minecraftforge/", "net/fabricmc/", "org/spongepowered/", "org/apache/logging/",
            "cpw/mods/", "net/neoforged/");

    /**
     * 这个类名是不是落在垫片包里（{@code net/minecraftforge/**} 这类）。
     *
     * <p>给「索引里查不到的点名」用：查不到时 {@code kindOf} 为空，判不出它是不是我们的垫片面，
     * 只能按包前缀判。前缀表与生成器取垫片面时是同一份，两处各写一份就会出现
     * 「生成器算它是垫片、统计算它不是」这种对不上的刻度。
     */
    public static boolean isShimPackage(String className) {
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
    public static final String TYPE_ALIAS_ENTRY = "META-INF/unimute-type-alias.tsv";

    /**
     * yarn ↔ intermediary 的对照，**单独一张**，不与 {@link #TYPE_ALIAS_ENTRY} 混。
     *
     * <p>混起来就成了「三个名字」的表：mojmap↔intermediary 是同一类型的两个名字，
     * yarn↔intermediary 是另一族命名体系的两个名字，读者会分不清哪一对在同一侧。
     * 每行 {@code yarn 内部名	yarn 对应的 intermediary 内部名}，升序，无表头，同名不写行。
     */
    public static final String YARN_ALIAS_ENTRY = "META-INF/unimute-yarn-alias.tsv";

    /**
     * 「一个类的全部已知名字 → 规范键」的名字表。
     *
     * <p>与 {@link #TYPE_ALIAS_ENTRY} 的区别不是格式，是<b>谁保证完整</b>：旧表是「拿条目名去表里问一次」的产物，
     * 问不到就没有行（实测 7413 个有条目的类里 5992 个没有行）；这张表在建索引时由同一批映射源<b>生成</b>，
     * 每个规范键的全部已知写法一次写完，完整性由构造保证，不靠谁记得补。
     */
    public static final String NAME_INDEX_ENTRY = "META-INF/unimute-name-index.tsv";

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
    public static final String MAPPING_NAMESPACE = "mapping.namespace";

    /** 见 {@link #MAPPING_NAMESPACE}：表文件名（不含路径——路径换机器就变，内容不变）。 */
    public static final String MAPPING_TABLE = "mapping.table";

    /** 见 {@link #MAPPING_NAMESPACE}：表的 sha256，消费方拿它与表自己的自述对撞。 */
    public static final String MAPPING_TABLE_SHA256 = "mapping.table.sha256";

    /**
     * 这份索引是按**哪一版 Minecraft 的字节**建的。
     *
     * <p>为什么必须有这一格：生成器指纹只回答「判据是哪一版」，它答不了「字节是哪一版」。实测那次事故
     * 就是这一格空着——同一版生成器产出的 1.21.1 索引喂进 1.20.1 的判据，指纹与格式全对，于是未解析构造器
     * 从 4 条涨到 24 条，而结论集体指向模组。来源与判据是两条轴，缺一条就只能解释一半。
     */
    public static final String SOURCE_MINECRAFT_VERSION = "source.minecraft.version";

    /**
     * provenance 必须齐全的项。少了一项，消费方分辨不出「接口本来没字段」与「我们写漏了」。
     *
     * <p>{@link #SOURCE_MINECRAFT_VERSION} **刻意不在这张清单里**，而由 {@link #provenanceChecks}
     * 单独判（写了且不同 ⇒ 拒；没写 ⇒ 记 {@code absent}，三态与归因行都如实说出来）。理由是两个方向都
     * 有代价：把它列进来，所有按老格式手写的产物与夹具会一起被判死，而它们的字节并没有错——只是当时
     * 还没有这一格；不列进来，就只能靠「写错必拒」这一半挡住事故，另一半（没写）如实印成「证明不了」。
     * 判据不许两处：这两半都在 {@link #provenanceChecks} 里，别在消费点再写一份。
     */
    private static final List<String> PROVENANCE_KEYS = List.of(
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
    public static final String INDEX_FORMAT = "unimute-host-index/2";
    private static final String MODULE_INFO = "module-info";
    private static final int FLAGS = ClassReader.SKIP_CODE | ClassReader.SKIP_DEBUG | ClassReader.SKIP_FRAMES;
    private static final LocalDateTime FIXED_ENTRY_TIME = LocalDateTime.of(1980, 1, 1, 0, 0);
    private static final String GENERATOR = "dev.unimute.preflight.host.HostIndexJarBuilder";

    private HostIndexJarBuilder() {}

    /**
     * 成员名覆盖：多少个成员换了名、多少个没换、哪些类一个成员名都没换上。
     *
     * <p>为什么必须有这个数：provenance 只报 {@code namespace.mapped.methods} 时，看不出「有多少类的成员名整批没映射」——
     * 那种类在字节码里看着完好，成员名却还是混淆字母，下游拿它按名字找成员就会落空，
     * 而落空的结论会被读成「模组声明不存在」。
     *
     * @param mapped            换上映射名的成员数（方法名含 {@code method_}、字段名含 {@code field_}）
     * @param total             源 jar 里声明的成员总数
     * @param zeroMappedClasses 一个成员名都没换上的类（类本身有映射、且有成员），按名字排序
     */
    public record MemberCoverage(int mapped, int total, List<String> zeroMappedClasses) {

        public MemberCoverage {
            zeroMappedClasses = List.copyOf(zeroMappedClasses);
        }

        /** 已映射成员占比；没有成员时为 1.0（没有成员就没有成员名可缺）。 */
        public double ratio() {
            return total == 0 ? 1.0D : (double) mapped / (double) total;
        }
    }

    /** 投影结果：产物路径、内容 sha256、命名空间、源 jar 里的类数、该命名空间投影出的类数、成员名覆盖。 */
    /**
     * @param sourceClasses 基础客户端 jar 里的类数（不含 overlay）
     * @param extraClasses  overlay 带进来的类数：那些「运行时存在、客户端 jar 里没有」的类
     */
    public record Projection(
            Path jar,
            String sha256,
            String namespace,
            int sourceClasses,
            int mappedClasses,
            MemberCoverage members,
            int extraClasses) {

        public Projection {
            Objects.requireNonNull(jar, "产物路径不得为空");
            Objects.requireNonNull(sha256, "产物 sha256 不得为空");
            Objects.requireNonNull(namespace, "命名空间不得为空");
            Objects.requireNonNull(members, "成员名覆盖不得为空");
        }

        /** 不带 overlay 的产物：{@code extraClasses} 为 0。 */
        public Projection(
                Path jar, String sha256, String namespace, int sourceClasses, int mappedClasses, MemberCoverage members) {
            this(jar, sha256, namespace, sourceClasses, mappedClasses, members, 0);
        }
    }

    /**
     * 一个成员在建索引时要的两件事：索引键（方法 {@code name(desc)}、字段 {@code name:desc}）与
     * <b>真实访问位</b>。
     *
     * <p>访问位必须从源字节码读出来、写进产物：产物里所有成员一律 {@code ACC_PUBLIC} 时，
     * 下游的访问裁决（{@code HostMemberAccess}）拿到的永远是 public，于是那道闸恒
     * {@code ACCESSIBLE} ——它从来没拦过任何东西，而报表看起来一切正常。
     */
    private record SourceMember(String text, int access) {}

    /**
     * 「我是嵌套类」这件事的四个属性：{@code InnerClasses}、{@code NestHost}、{@code NestMembers}、
     * {@code EnclosingMethod}。
     *
     * <p>它们不影响我们按名字查表，但决定产物能不能当<b>编译期 classpath</b>：缺了 {@code InnerClasses}，
     * javac 解析 {@code A$B} 时报「找不到符号」，而两个类文件明明都在 jar 里——错的是属性，不是条目。
     */
    private record NestedFacts(
            List<InnerClassFacts> innerClasses,
            String nestHost,
            List<String> nestMembers,
            String enclosingOwner,
            String enclosingMethod,
            String enclosingDescriptor) {}

    private record InnerClassFacts(String name, String outerName, String innerName, int access) {}

    /** 一个客户端类在建索引时要的事实；{@code superName} 为 null 表示没有父类（模块描述符）。 */
    private record SourceClass(
            String name,
            int access,
            String superName,
            boolean declaredInterface,
            List<SourceMember> methods,
            List<SourceMember> fields,
            List<String> interfaces,
            NestedFacts nested) {}

    public static Projection project(Path clientJar, Path outputJar, HostNameMappings naming) throws IOException {
        return project(clientJar, outputJar, naming, List.of());
    }

    /**
     * 投影，并额外汇入 overlay jar 里「运行时存在、客户端 jar 里没有」的类。
     *
     * <p>为什么需要 overlay：{@code com.mojang.math.Transformation} 在 1.20.1 的<b>客户端 jar 里根本不存在</b>
     * （实测客户端 jar 的 {@code com/mojang/**} 只有 23 条、全是 blaze3d），它由 Forge 的补丁 jar 带进来。
     * 不看 overlay 的索引对这类类只会答「查不到」，而下游要拿它当编译期与注入的宿主类型。
     *
     * <p>overlay 的判据只有一条：<b>按产物条目名去重</b>。基础 jar 已有的条目一律以基础 jar 为准，
     * overlay 只补它没有的；同一个条目在两个 overlay 里出现，取排序靠前的那个并计入 skipped。
     * 这样「补哪些类」由两边的类名决定，不由谁先谁后、也不由路径里带什么字符串决定。
     *
     * <p>没有映射行的 overlay 类按 <b>identity</b> 写入（原样类名）：它们能进 overlay，本身就说明
     * 它们不在被混淆的那一侧——Mojang 的映射覆盖整个客户端 jar，所以「不在表里」等于「不在客户端 jar 里」，
     * 也就是从未被混淆过。这是推导，不是猜测，{@code resolveClass} 的 {@code Absent} 因此在 overlay 上不适用。
     */
    public static Projection project(Path clientJar, Path outputJar, HostNameMappings naming, List<Path> extraJars)
            throws IOException {
        return project(clientJar, outputJar, naming, extraJars, null);
    }

    /**
     * 同上，并按 {@code officialNames} 把 overlay 成员的 SRG 名换成 mojmap 名。
     *
     * <p>为什么 overlay 要单独一条命名路径：overlay 里的类名已经是 mojmap（补丁 jar 解过混淆），
     * 而成员名还是 SRG（{@code m_85836_}）。基础 jar 的成员走 intermediary 表，两者不在一个命名空间里，
     * 用同一张表去查只会双双落空。自证行因此分开写：{@code source.extra.namespace=mojmap-identity}。
     */
    public static Projection project(
            Path clientJar,
            Path outputJar,
            HostNameMappings naming,
            List<Path> extraJars,
            HostSrgMappings officialNames)
            throws IOException {
        return project(clientJar, outputJar, naming, extraJars, officialNames, null);
    }

    /**
     * 同上，并把「同一类型的两个名字」写成 {@link #TYPE_ALIAS_ENTRY}。
     *
     * @param mojmapToIntermediary mojmap→intermediary 对照；为 null 时不产出对照表（老行为），
     *                             provenance 里记 {@code type.alias.rows=none}
     */
    public static Projection project(
            Path clientJar,
            Path outputJar,
            HostNameMappings naming,
            List<Path> extraJars,
            HostSrgMappings officialNames,
            HostNameMappings mojmapToIntermediary)
            throws IOException {
        return project(clientJar, outputJar, naming, extraJars, officialNames, mojmapToIntermediary, null, null);
    }

    /**
     * 同上，并给 overlay 合并一张 {@code srg → intermediary} 成员表。
     *
     * <p>为什么必须单独给：补丁 jar 里的成员名是 SRG、描述符却是 mojmap 形态——**名字与描述符各在一套
     * 命名空间里**，任何按「名字 + 描述符」查的 SRG 表都必然落空（实测 30088 条成员被当成「新增」）。
     * 这张表按成员名记录，正是这一跳缺的那一份。
     */
    public static Projection project(
            Path clientJar,
            Path outputJar,
            HostNameMappings naming,
            List<Path> extraJars,
            HostSrgMappings officialNames,
            HostNameMappings mojmapToIntermediary,
            HostNameMappings srgToIntermediary)
            throws IOException {
        return project(
                clientJar, outputJar, naming, extraJars, officialNames, mojmapToIntermediary, srgToIntermediary, null);
    }

    /**
     * 同上，并把 yarn 别名表原样并入产物。
     *
     * @param yarnAliasTable {@code yarn-alias-<sha8>.tsv}（{@code YarnAliasTableMain} 的产物）；
     *     为 null 时不产出该条目，provenance 记 {@code type.alias.yarn.rows=none}。
     *     表按内容寻址，sha 写进 provenance，消费方据此判断「读的是哪一份 yarn」
     */
    public static Projection project(
            Path clientJar,
            Path outputJar,
            HostNameMappings naming,
            List<Path> extraJars,
            HostSrgMappings officialNames,
            HostNameMappings mojmapToIntermediary,
            HostNameMappings srgToIntermediary,
            Path yarnAliasTable)
            throws IOException {
        return project(
                clientJar, outputJar, naming, extraJars, officialNames, mojmapToIntermediary, srgToIntermediary,
                yarnAliasTable, null);
    }

    /**
     * 同上，并把我们的**垫片 jar** 一起并进索引，同时写出 {@link #SHIM_ENTRY}。
     *
     * <p>为什么垫片不能当普通 overlay：overlay 的类是「宿主字节的补丁面」，成员表算全；
     * 垫片类是我们按上游 API 面手写的兼容层，成员表<b>按构造不全</b>。并进索引是为了让「类在场」答对
     * （8 个垫片类、54 条 mixin 点名曾经查不到），单独一张表是为了让「成员不存在」不被判给模组。
     *
     * @param shimJar 垫片 jar（{@code build/loader-dist/unimute-loader.jar}）；为 null 时行为与上一版逐字相同
     */
    public static Projection project(
            Path clientJar,
            Path outputJar,
            HostNameMappings naming,
            List<Path> extraJars,
            HostSrgMappings officialNames,
            HostNameMappings mojmapToIntermediary,
            HostNameMappings srgToIntermediary,
            Path yarnAliasTable,
            Path shimJar)
            throws IOException {
        Path source = requireFile(clientJar, "clientJar");
        Path target = requireTarget(outputJar, "outputJar");
        Objects.requireNonNull(naming, "命名空间对照不得为空");
        Objects.requireNonNull(extraJars, "overlay 列表不得为空，没有就传 List.of()");

        SourceScan scan = scanSource(source);
        Map<String, SourceClass> sources = scan.classes();
        Map<String, byte[]> entries = new TreeMap<>();
        Map<String, String> ownerByEntry = new LinkedHashMap<>();
        for (SourceClass sourceClass : sources.values()) {
            String mappedName = naming.classNameOrSame(sourceClass.name());
            String entryName = mappedName + CLASS_SUFFIX;
            String previous = ownerByEntry.putIfAbsent(entryName, sourceClass.name());
            if (previous != null) {
                throw new IllegalStateException("两个宿主类投影成同一个条目 " + entryName + ": " + previous + " 与 "
                        + sourceClass.name() + "，映射口径自相矛盾");
            }
            entries.put(entryName, emit(naming, sourceClass, mappedName));
        }
        List<Path> overlays = new ArrayList<>();
        int[] extraAdded = new int[1];
        int[] extraSkipped = new int[1];
        int[] extraRejected = new int[1];
        int[] extraIdentitySkips = new int[1];
        int[] srgUnresolved = new int[1];

        int[] mergedMembers = new int[1];
        int[] mergedAccess = new int[1];
        int[] mergeUnresolved = new int[1];
        Map<String, SourceClass> mergedByEntry = new TreeMap<>();

        Map<String, Integer> rejectReasons = new TreeMap<>();
        List<String> rejectSamples = new ArrayList<>();
        List<String> rejectedNames = new ArrayList<>();

        for (Path extraJar : extraJars) {
            Path extra = requireFile(extraJar, "extraJar");
            overlays.add(extra);
            Map<String, SourceClass> extraClasses = readClasses(extra);
            if (mojmapToIntermediary == null) {
                // 「表没给」与「表里没这一行」是两件事：前者是构建参数错，不该在产物里表现成一堆零散拒绝。
                long vanillaClasses = extraClasses.values().stream()
                        .filter(candidate -> candidate.name().startsWith(VANILLA_PACKAGE))
                        .count();
                if (vanillaClasses > 0) {
                    throw new IllegalArgumentException("overlay " + extra.getFileName() + " 含 " + vanillaClasses
                            + " 个 " + VANILLA_PACKAGE + "** 的类，但本次构建没给别名表（--alias-table）："
                            + "原样拷进来会让产物同时有两套命名空间，而混空间的索引无法自证（同一个身份两个键）。"
                            + "要么给表，要么别把这类 jar 当 overlay。");
                }
            }
            for (SourceClass sourceClass : extraClasses.values()) {
                OverlayName overlay = overlayCanonicalName(sourceClass.name(), naming, mojmapToIntermediary);
                if (overlay.canonical() == null && ownerByEntry.containsKey(sourceClass.name() + CLASS_SUFFIX)) {
                    // 未混淆类（Main / MinecraftServer 这类）在表里没有行，因为它两边同名；
                    // 主 jar 已经按原名投影出同一个条目，这里就是**同一份类**的第二次到货，计入 identity 跳过。
                    extraSkipped[0]++;
                    extraIdentitySkips[0]++;
                    continue;
                }
                if (overlay.canonical() == null) {
                    // 翻不过去的类不许按原名写进去：混进第二套命名空间的索引无法自证——它同一个身份有两个键。
                    extraRejected[0]++;
                    rejectReasons.merge(overlay.rejection(), 1, Integer::sum);
                    // 拒掉的类是真的没进索引，属于缺口：名字要能点名，不能只留一个数。
                    rejectedNames.add(sourceClass.name() + "(" + overlay.rejection() + ")");
                    if (rejectSamples.size() < 20) {
                        rejectSamples.add(sourceClass.name() + " reason=" + overlay.rejection());
                    }
                    continue;
                }
                String mappedName = overlay.canonical();
                String entryName = mappedName + CLASS_SUFFIX;
                String previous = ownerByEntry.putIfAbsent(entryName, sourceClass.name());
                if (previous == null) {
                    entries.put(entryName, emit(naming, sourceClass, mappedName, officialNames, srgUnresolved));
                    extraAdded[0]++;
                    continue;
                }
                SourceClass base = mergedByEntry.get(entryName);
                if (base == null) {
                    base = sources.get(previous);
                }
                if (base == null) {
                    extraSkipped[0]++;
                    continue;
                }
                // 补丁面的价值全在「原版类上多了哪些成员、哪些可见性变了」。整类跳过等于把它丢掉，
                // 于是 `Item#renderProperties` 这类补丁成员在索引里根本不存在。
                SourceClass union = mergeMembers(
                        base, sourceClass, naming, mojmapToIntermediary, srgToIntermediary,
                        mergedMembers, mergedAccess, mergeUnresolved);
                mergedByEntry.put(entryName, union);
                entries.put(entryName, emit(naming, union, mappedName, officialNames, srgUnresolved));
            }
        }
        for (String sample : rejectSamples) {
            System.out.println("extra.class.rejected " + sample);
        }
        if (extraRejected[0] > rejectSamples.size()) {
            System.out.println("extra.class.rejected 其余 " + (extraRejected[0] - rejectSamples.size()) + " 条略");
        }
        // 垫片：并进索引让「类在场」答对，同时写出成员覆盖为 PARTIAL 的那张名单。
        Set<String> shimClasses = new TreeSet<>();
        Set<String> verifiedShimClasses = new TreeSet<>();
        if (shimJar != null) {
            Path shim = requireFile(shimJar, "shimJar");
            Set<String> declaredComplete = tsvNamesOf(shim, SHIM_COMPLETE_ENTRY);
            for (SourceClass sourceClass : readClasses(shim).values()) {
                // 同一只 jar 里还有 dev/unimute/**（加载器本体）与 donor：按前缀只取垫片那几栏。
                if (SHIM_PREFIXES.stream().noneMatch(sourceClass.name()::startsWith)) {
                    continue;
                }
                String entryName = sourceClass.name() + CLASS_SUFFIX;
                if (entries.containsKey(entryName)) {
                    // 宿主已经有同名条目：宿主那份成员表是全的，这个类不算垫片（rank 也是 HOST 赢）。
                    continue;
                }
                entries.put(entryName, emit(naming, sourceClass, sourceClass.name()));
                String dotted = sourceClass.name().replace('/', '.');
                shimClasses.add(dotted);
                if (declaredComplete.contains(dotted)) {
                    verifiedShimClasses.add(dotted);
                }
            }
            if (!shimClasses.isEmpty()) {
                entries.put(SHIM_ENTRY, (String.join("\n", shimClasses) + "\n").getBytes(StandardCharsets.UTF_8));
            }
            if (!verifiedShimClasses.isEmpty()) {
                entries.put(
                        SHIM_COMPLETE_ENTRY,
                        (String.join("\n", verifiedShimClasses) + "\n").getBytes(StandardCharsets.UTF_8));
            }
        }
        if (extraRejected[0] > 0) {
            System.out.println("extra.class.rejected.total=" + extraRejected[0] + " reasons=" + rejectReasons);
        }
        List<String> identityNames = new ArrayList<>();
        int dualKeyClasses = 0;
        if (mojmapToIntermediary != null) {
            for (String entry : entries.keySet()) {
                if (!entry.startsWith(VANILLA_PACKAGE) || !entry.endsWith(CLASS_SUFFIX)) {
                    continue;
                }
                String className = entry.substring(0, entry.length() - CLASS_SUFFIX.length());
                if (mojmapToIntermediary.resolveClass(className) instanceof HostNameMappings.ClassResolution.Mapped mapped
                        && !mapped.target().equals(className)
                        && entries.containsKey(mapped.target() + CLASS_SUFFIX)) {
                    // 同一个类在产物里有两个键：这正是「混命名空间」的可测定义，必须为 0。
                    dualKeyClasses++;
                }
            }
        }
        for (String entry : entries.keySet()) {
            if (entry.startsWith(VANILLA_PACKAGE) && entry.endsWith(CLASS_SUFFIX)) {
                String className = entry.substring(0, entry.length() - CLASS_SUFFIX.length());
                if (!className.substring(VANILLA_PACKAGE.length()).contains("class_")) {
                    identityNames.add(className);
                }
            }
        }
        int extraClasses = extraAdded[0];
        // 数出来而不是写死：这条事实（原版客户端 jar 里 `net/minecraft/data/**` 只有 Main）曾经让人
        // 派过一轮「补 data 包」的活。写成数出来的栏位，下一个人一眼就能看到根因是上游就没有，
        // 而不是我们漏了——datagen 世代器本期不支持（主导者裁定）。
        int dataPackageClasses = 0;
        for (String entry : entries.keySet()) {
            if (entry.startsWith("net/minecraft/data/")) {
                dataPackageClasses++;
            }
        }
        MemberCoverage members = memberCoverage(sources, naming);
        // 先数清产物里到底有几个方法带 Code，再把结论写进 provenance：这份 jar 骨架还是全量，
        // 必须是**数出来的**，不是生成器自己声明「我只写签名」。数的是即将落盘的同一批字节。
        List<String> aliasRows = mojmapToIntermediary == null
                ? List.of()
                : typeAliasRows(entries.keySet(), mojmapToIntermediary);
        int yarnAliasRows = 0;
        String yarnAliasSha = "none";
        if (yarnAliasTable != null) {
            Path yarnTable = requireFile(yarnAliasTable, "yarnAliasTable");
            byte[] yarnBytes = Files.readAllBytes(yarnTable);
            entries.put(YARN_ALIAS_ENTRY, yarnBytes);
            yarnAliasSha = sha256(yarnTable);
            for (String line : new String(yarnBytes, StandardCharsets.UTF_8).split("\n")) {
                if (!line.isBlank()) {
                    yarnAliasRows++;
                }
            }
        }
        if (!aliasRows.isEmpty()) {
            entries.put(TYPE_ALIAS_ENTRY, (String.join("\n", aliasRows) + "\n")
                    .getBytes(StandardCharsets.UTF_8));
        }
        NameIndexRows nameIndex = mojmapToIntermediary == null
                ? NameIndexRows.none()
                : nameIndexRows(entries.keySet(), mojmapToIntermediary, yarnInverse(entries));
        if (!nameIndex.rows().isEmpty()) {
            entries.put(NAME_INDEX_ENTRY, (String.join("\n", nameIndex.rows()) + "\n")
                    .getBytes(StandardCharsets.UTF_8));
        }
        // 逐包记录：源侧按**投影后**的包数，产物侧按条目路径数。这张表既是产物的一部分，
        // 也是「产物收全了没有」这道闸门的读数来源——两处用同一个函数算，不许各写一份。
        PackageLedger ledger = packageLedger(sources, naming, entries.keySet());
        entries.put(PACKAGE_LEDGER_ENTRY, ledger.tsv());
        // 只数 .class 条目：这时 entries 里已经混进了对照表（TSV），把它丢进 ClassReader 会直接炸。
        int syntheticMemberCount = syntheticMembers(classOnly(entries));
        // 产物侧的三个数：`members.product` 是**整份产物**的成员数（含 overlay 与垫片）；
        // `members.product.from.source` 只数**来自本次源 jar 的那些类**；`members.product.extra.from.source`
        // 是这些类里「源没声明、产物却有」的那部分（overlay 增补 / 桥接），**它是正常现象，不是失败**。
        // 只给整份产物一个数、然后拿它跟源总数求相等，会让任何合法增补都红——而红的时候读起来像「索引缺成员」。
        Map<String, Set<String>> emittedMembers = memberKeys(entries);
        long productMemberCount = 0;
        for (Set<String> keys : emittedMembers.values()) {
            productMemberCount += keys.size();
        }
        long productMembersFromSource = 0;
        long productExtraFromSource = 0;
        long productMissingFromSource = 0;
        for (SourceClass sourceClass : sources.values()) {
            String mapped = naming.classNameOrSame(sourceClass.name());
            Set<String> expected = expectedMemberKeys(naming, sourceClass);
            Set<String> emitted = emittedMembers.getOrDefault(mapped, Set.of());
            productMembersFromSource += emitted.size();
            for (String key : expected) {
                if (!emitted.contains(key)) {
                    productMissingFromSource++;
                }
            }
            for (String key : emitted) {
                if (!expected.contains(key)) {
                    productExtraFromSource++;
                }
            }
        }
        int methodsWithCode = methodsWithCode(classOnly(entries));
        // 合成成员（lambda 体、bridge、枚举的 $values、$SwitchMap 持有类里的方法…）带出来多少个。
        // 这一格是「我们有没有把它们带出来」的唯一凭据：判据上**不该滤掉**，但一旦被滤掉，
        // 索引看上去仍然完好，只有那一类注入永远解析不到，而拒绝理由会指向模组。
        int syntheticMembers = syntheticMembers(classOnly(entries));
        String provenanceText = new String(provenance(
                        source,
                        overlays,
                        extraClasses,
                        dataPackageClasses,
                        mergedMembers[0],
                        mergedAccess[0],
                        mergeUnresolved[0],
                        extraSkipped[0],
                        extraRejected[0],
                        extraIdentitySkips[0],
                        rejectReasons,
                        rejectedNames,
                        dualKeyClasses,
                        identityNames,
                        srgUnresolved[0],
                        officialNames != null,
                        aliasRows.size(),
                        mojmapToIntermediary != null,
                        nameIndex,
                        yarnAliasRows,
                        yarnAliasSha,
                        sources,
                        naming,
                        members,
                        methodsWithCode), StandardCharsets.UTF_8)
                + "source.shim.jars=" + (shimJar == null ? 0 : 1) + "\n"
                + "source.shim.classes=" + shimClasses.size() + "\n"
                + "source.shim.classes.complete=" + verifiedShimClasses.size() + "\n"
                // 合成成员随产物走：这条「本视图含合成成员」的事实要能被读到，而不是靠读者相信我们没滤。
                // 消费方据此分辨「这个类本来没有 values()」与「我们把合成成员丢了」。
                + "index.synthetic.members=" + syntheticMembers + "\n"
                // 源 jar 的 .class 条目原始条数与「留名排除」条数：`source.classes` 只有在这两个数一起印出来时
                // 才不是「我们收完的数」——读者能自己拿 `unzip -l | grep -c '\.class$'` 对上 raw 那一格。
                + "source.class.entries.raw=" + scan.rawEntries() + "\n"
                + "source.classes.excluded=" + scan.excluded().size() + "\n"
                + "source.classes.excluded.names=" + scan.excludedNames() + "\n"
                + "source.packages=" + ledger.rows().size() + "\n"
                // 差额必须恒为 0：不为 0 时这里根本走不到（生成期就抛了），但 0 也要印——
                // 「没印」与「印了 0」在报表里是两件事。
                + "source.packages.short=" + ledger.gaps().size() + "\n"
                + "source.package.ledger.sha256=" + sha256Of(ledger.tsv()) + "\n"
                // 产物侧的三个成员数与源侧那条（total.members）并列：分开写才是核对，
                // 「成员都在」这句话本身不是证据。判据是**源每一条成员都能在产物里找到**（missing=0），
                // 不是两个总数相等——产物多出来的那部分（overlay/桥接增补）单列成 extra，正常且可见。
                + "members.product=" + productMemberCount + "\n"
                + "members.product.from.source=" + productMembersFromSource + "\n"
                + "members.product.extra.from.source=" + productExtraFromSource + "\n"
                + "members.source.missing=" + productMissingFromSource + "\n"
                // 合成成员（lambda 体 / bridge）必须留在索引里，且**数得出来**：模组用 @Inject/@Redirect 打
                // lambda 体是常见手法，索引里没有它们，这一类注入在我们的视野里根本不存在，
                // 症状却写成「模组请求的成员不存在」——把我们的债记到模组头上。0 也要印。
                + "source.synthetic.members=" + syntheticMembers + "\n";
        entries.put(PROVENANCE_ENTRY, provenanceText.getBytes(StandardCharsets.UTF_8));

        writeJar(target, entries);
        // 逐类 + 逐包复核一次，而且**两侧都从落盘文件数**：读者看到的那份字节，不是我们手里那份。
        // 逐类回答「少的是谁」，逐包回答「这个包收全了没有」——只做逐包会在「丢一个、补一个」时静默通过。
        verifyCoverage(source, target, naming);
        // 再按读者视角复核一次：从落盘文件重新数，与 provenance 自称的数不一致就抛。
        // （L4 实测过拿骨架当可改写字节 → 13 条 INJECT_OUTPUT_BYTECODE_INVALID；自证行若自己说谎，
        //  下游那道闸就只能靠猜。）
        int reread = methodsWithCodeInJar(target);
        if (reread != methodsWithCode) {
            throw new IllegalStateException("索引 jar 的 index.methods.with.code 自称 " + methodsWithCode
                    + "，从落盘文件读出 " + reread + "，自证与产物不一致: " + target);
        }
        int syntheticReread = syntheticMembersInJar(target);
        if (syntheticReread != syntheticMemberCount) {
            throw new IllegalStateException("索引 jar 的 index.synthetic.members 自称 " + syntheticMemberCount
                    + "，从落盘文件读出 " + syntheticReread + "，自证与产物不一致: " + target);
        }
        // 「投影出的类数」只能是「类名真的换过的类数」：取 sources.size() 会让这一栏与源类数完全相同，
        // 而下游拿它当覆盖率的分母时会算出一个漂亮的假数。
        int mappedClasses = 0;
        for (SourceClass sourceClass : sources.values()) {
            if (!naming.classNameOrSame(sourceClass.name()).equals(sourceClass.name())) {
                mappedClasses++;
            }
        }
        return new Projection(
                target, sha256(target), naming.namespace(), sources.size(), mappedClasses, members, extraClasses);
    }

    /**
     * 投影到输出目录，并按<b>内容寻址</b>命名：{@code <源 jar 名>-<命名空间>-<sha8>.jar}。
     *
     * <p>为什么不再用固定文件名：这个产物只有内容可言、没有版本可言。同一个路径被多方重写时，
     * 「我验的是哪一份」就永远说不清——实测出现过写完两分钟被别的线程换回旧版。
     * 先写临时文件、算 sha、再改名；目标文件已存在就不再改名（内容寻址下同名必同内容，重写只会制造锁冲突）。
     */
    public static Projection projectAddressed(Path clientJar, Path outputDirectory, HostNameMappings naming)
            throws IOException {
        return projectAddressed(clientJar, outputDirectory, naming, List.of());
    }

    /** 按内容寻址产出，并把 overlay 一起汇入（{@link #project(Path, Path, HostNameMappings, List)}）。 */
    public static Projection projectAddressed(
            Path clientJar, Path outputDirectory, HostNameMappings naming, List<Path> extraJars) throws IOException {
        return projectAddressed(clientJar, outputDirectory, naming, extraJars, null);
    }

    /** 按内容寻址产出，overlay 成员走 {@code officialNames}（SRG→mojmap）。 */
    public static Projection projectAddressed(
            Path clientJar,
            Path outputDirectory,
            HostNameMappings naming,
            List<Path> extraJars,
            HostSrgMappings officialNames)
            throws IOException {
        return projectAddressed(clientJar, outputDirectory, naming, extraJars, officialNames, null);
    }

    /** 按内容寻址产出，并写「同一类型的两个名字」对照表（见 {@link #TYPE_ALIAS_ENTRY}）。 */
    public static Projection projectAddressed(
            Path clientJar,
            Path outputDirectory,
            HostNameMappings naming,
            List<Path> extraJars,
            HostSrgMappings officialNames,
            HostNameMappings mojmapToIntermediary)
            throws IOException {
        return projectAddressed(
                clientJar, outputDirectory, naming, extraJars, officialNames, mojmapToIntermediary, null);
    }

    /** 按内容寻址产出，并把 yarn 别名表一并并入（见 {@link #YARN_ALIAS_ENTRY}）。 */
    public static Projection projectAddressed(
            Path clientJar,
            Path outputDirectory,
            HostNameMappings naming,
            List<Path> extraJars,
            HostSrgMappings officialNames,
            HostNameMappings mojmapToIntermediary,
            Path yarnAliasTable)
            throws IOException {
        return projectAddressed(
                clientJar, outputDirectory, naming, extraJars, officialNames, mojmapToIntermediary, null, yarnAliasTable);
    }

    /** 同上，并把 {@code srg → intermediary} 成员表交给 overlay 合并（见 {@link #mergeMembers}）。 */
    public static Projection projectAddressed(
            Path clientJar,
            Path outputDirectory,
            HostNameMappings naming,
            List<Path> extraJars,
            HostSrgMappings officialNames,
            HostNameMappings mojmapToIntermediary,
            HostNameMappings srgToIntermediary,
            Path yarnAliasTable)
            throws IOException {
        return projectAddressed(
                clientJar, outputDirectory, naming, extraJars, officialNames, mojmapToIntermediary,
                srgToIntermediary, yarnAliasTable, null);
    }

    /** 按内容寻址产出，并把我们的垫片 jar 一起并进索引（见 {@link #SHIM_ENTRY}）。 */
    public static Projection projectAddressed(
            Path clientJar,
            Path outputDirectory,
            HostNameMappings naming,
            List<Path> extraJars,
            HostSrgMappings officialNames,
            HostNameMappings mojmapToIntermediary,
            HostNameMappings srgToIntermediary,
            Path yarnAliasTable,
            Path shimJar)
            throws IOException {
        return projectAddressed(
                clientJar, outputDirectory, naming, extraJars, officialNames, mojmapToIntermediary,
                srgToIntermediary, yarnAliasTable, shimJar, Map.of());
    }

    /**
     * 一次索引生成的**两个来源**：{@code jar} 是投影器读的那份字节，{@code identity} 是我们对外的来源身份。
     *
     * <p>为什么必须是两个而不是一个：并库时投影器的输入是「客户端 jar + 各库」合成的**临时** jar
     * （{@link #mergeLibrarySources}），它的文件名是 {@code host-index-sources-<随机>.jar}、字节也随手一写就变。
     * 拿它当名字的 stem，同一输入两次生成得到两个名字；拿它进 provenance，消费方拿着真 client jar 的 sha 一定对不上。
     * 临时名与临时字节都只许出现在内部，写进产物名与 provenance 的必须是**真 client jar**。
     *
     * <p>按内容寻址的量是 {@code jar} 的字节（那才是索引的输入），名字里的 sha8 也是它；
     * {@code identity} 只回答「这份索引说的是哪一份客户端」。两者被故意分开，是因为一个可以再生成、
     * 另一个不行——库里少了哪一件，{@code jar} 就变了，而「我说的客户端是哪个」不该跟着变。
     */
    public record IndexSource(Path jar, Path identity) {

        public IndexSource {
            Objects.requireNonNull(jar, "索引输入的 jar 不得为空");
            Objects.requireNonNull(identity, "来源身份 jar 不得为空");
        }

        /** 直接投影一只 jar：输入与身份是同一份字节（不并库时的常态）。 */
        public static IndexSource of(Path jar) {
            return new IndexSource(jar, jar);
        }
    }

    /**
     * 同上，并把额外几条 provenance（例如 {@link #MAPPING_NAMESPACE} 三键）写进**命名之前**的产物。
     *
     * <p><b>为什么在命名之前</b>：内容寻址的文件名就是内容的 sha8。等 `host-index-<sha8>.jar` 落盘之后再改
     * provenance，字节变了、名字没变，「这个名字是不是这份内容」当场失守——{@code writeLibraryInventory}
     * 那条老路就有这个缺口。这里先把额外行写进临时产物、再算 sha、再改名，名字与内容同一次生成内锁死；
     * 写完回读核对，对不上就抛（写入点与读取点用同一份判据）。
     *
     * <p>来源身份（{@code source.jar} / {@code source.jar.sha256}）由这里**强制**覆盖成
     * {@code source.identity()}，且在额外键之后写：调用方给的 map 里就算带了同名的键，也改不了「这份索引说的是哪份客户端」。
     */
    public static Projection projectAddressed(
            IndexSource source,
            Path outputDirectory,
            HostNameMappings naming,
            List<Path> extraJars,
            HostSrgMappings officialNames,
            HostNameMappings mojmapToIntermediary,
            HostNameMappings srgToIntermediary,
            Path yarnAliasTable,
            Path shimJar,
            Map<String, String> provenanceExtras)
            throws IOException {
        Path directory = requireDirectory(outputDirectory, "outputDirectory");
        Path input = requireFile(source.jar(), "source jar");
        Path identity = requireFile(source.identity(), "source identity jar");
        Path temporary = Files.createTempFile(directory, "host-index-", ".tmp.jar");
        try {
            Projection written = project(
                    input, temporary, naming, extraJars, officialNames, mojmapToIntermediary,
                    srgToIntermediary, yarnAliasTable, shimJar);
            // 所有会改字节的步骤都在算 sha 之前：写完这里再算，名字里的 sha8 就是最终字节的 sha8。
            Map<String, String> provenance = new LinkedHashMap<>(provenanceExtras);
            provenance.putAll(sourceIdentityEntries(identity));
            writeProvenanceEntries(temporary, provenance);
            String digest = sha256(temporary);
            Path addressed = directory.resolve(contentAddressedName(identity, naming, digest));
            if (Files.exists(addressed)) {
                // 同名必须是同一份字节：sha8 只是前缀，撞上了就是「两份不同的索引共用一个名字」，
                // 静默复用别人的产物会让下游拿到一份与名字无关的内容。
                String present = sha256(addressed);
                if (!present.equals(digest)) {
                    throw new IllegalStateException("内容寻址的产物已经存在，但字节不同（盘上 " + present
                            + "，这次 " + digest + "）：sha8 撞了，拒绝把它当成同一份索引 " + addressed);
                }
                Files.delete(temporary);
            } else {
                Files.move(temporary, addressed, StandardCopyOption.REPLACE_EXISTING);
            }
            writeZeroMappedMembers(addressed, written.members());
            return new Projection(
                    addressed,
                    digest,
                    written.namespace(),
                    written.sourceClasses(),
                    written.mappedClasses(),
                    written.members(),
                    written.extraClasses());
        } finally {
            Files.deleteIfExists(temporary);
        }
    }

    /** 同上，输入与来源身份是同一只 jar。 */
    public static Projection projectAddressed(
            Path clientJar,
            Path outputDirectory,
            HostNameMappings naming,
            List<Path> extraJars,
            HostSrgMappings officialNames,
            HostNameMappings mojmapToIntermediary,
            HostNameMappings srgToIntermediary,
            Path yarnAliasTable,
            Path shimJar,
            Map<String, String> provenanceExtras)
            throws IOException {
        return projectAddressed(
                IndexSource.of(clientJar), outputDirectory, naming, extraJars, officialNames,
                mojmapToIntermediary, srgToIntermediary, yarnAliasTable, shimJar, provenanceExtras);
    }

    /**
     * 旁挂文件：<b>一个成员名都没换上的类</b>清单，紧邻产物（{@code <产物名>.unmapped-members.txt}）。
     *
     * <p>这些类的成员名仍是混淆字母——官方 intermediary 映射本来就没给它们名字（实测 {@code class_1095}
     * 在 Fabric 官方 intermediary jar 里也是 {@code a()/b()/c()}）。写出来是为了让下游一眼分清
     * 「映射表没给名字」与「我们没映射」，而不是等到某个 {@code @Shadow} 落空时才去猜。
     */
    private static void writeZeroMappedMembers(Path jar, MemberCoverage members) throws IOException {
        StringBuilder text = new StringBuilder();
        text.append("# 成员名一个都没换上的类：官方映射表没有给这些类任何成员名（类本身有映射）\n");
        text.append("# mapped.members=").append(members.mapped()).append('\n');
        text.append("# total.members=").append(members.total()).append('\n');
        text.append(String.format(java.util.Locale.ROOT, "# mapped.member.ratio=%.4f%n", members.ratio()));
        for (String className : members.zeroMappedClasses()) {
            text.append(className).append('\n');
        }
        Files.writeString(
                jar.resolveSibling(jar.getFileName() + ".unmapped-members.txt"),
                text.toString(),
                StandardCharsets.UTF_8);
    }

    /** 内容寻址文件名：{@code <源 jar 名去掉 .jar>-<命名空间>-<sha256 前 8 位>.jar}。 */
    public static String contentAddressedName(Path clientJar, HostNameMappings naming, String sha256) {
        Objects.requireNonNull(naming, "命名空间对照不得为空");
        String digest = requireText(sha256, "sha256");
        if (digest.length() < 8) {
            throw new IllegalArgumentException("sha256 长度不足以命名产物: " + digest);
        }
        String stem = requireText(clientJar.getFileName().toString(), "clientJar");
        if (stem.toLowerCase(java.util.Locale.ROOT).endsWith(JAR_SUFFIX)) {
            stem = stem.substring(0, stem.length() - JAR_SUFFIX.length());
        }
        return stem + "-" + naming.namespace() + "-" + digest.substring(0, 8) + JAR_SUFFIX;
    }

    /**
     * 读一份 jar 自称的 provenance：**没有清单就是空**，不抛。
     *
     * <p>与 {@link #verifyProvenance} 的分工：这个方法只回答「它有没有自称是我们的索引、自称的内容是什么」，
     * 判定留给调用方。两种「没有」必须分开——「这个 jar 根本没清单」（原始客户端 jar，合法建源）与
     * 「有清单但对不上」（拿过期索引当基准）是两件完全不同的事，混在一个空值里就再也分不出来了。
     */
    /**
     * 产物里「本次并进索引的库清单」两格：版本清单声明几条、我们解析成功几条。
     *
     * <p><b>为什么这两格必须进产物</b>：读索引的人要回答「这个类本版本确实没有吗」，凭据只能是
     * 「客户端 jar 与版本声明的全部库都在索引里」。索引 jar 只装宿主类时，那一句就是没有凭据的——
     * 而缺凭据的否定在归因上必须记我方（{@code …_NOT_PROVEN_ABSENT}），否则就是把自己的视野缺口
     * 判成模组缺陷。两个数写在产物里，「有没有并库、并全了没有」才跟着内容走，而不是跟着调用者的记性走。
     *
     * <p>不写这两格的旧产物保持「不知道」：{@code declared == resolved} 缺席时消费方只能记 INCOMPLETE。
     */
    /**
     * 把「客户端 jar + 版本清单声明的全部库」合成**一个源 jar**，之后走与客户端 jar 完全相同的投影路径。
     *
     * <p><b>为什么合成一个源而不是给库另写一条 remap</b>：库 jar 与客户端 jar 是同一个命名空间（官方混淆名），
     * 必须用同一张 {@link HostNameMappings} 投影。写成两条路径，早晚一条改了另一条不改，症状是库里的
     * {@code class_} 目标永远命中不了，而日志里一切看起来正常。
     *
     * <p><b>同名不同字节必须拒</b>：两份宿主编译成同一个条目却字节不同，说明我们不该在它们之间选一个。
     * 这里抛 {@link HostClassIndex.ConflictingClassException} 并点名两份来源（与 {@code HostClassIndex.ofSources}
     * 同一枚异常、同一句话），**不走 overlay 的并成员路径**——那条是给 Forge 补丁面用的，混用会把冲突变成静默覆盖。
     *
     * @return 合成后的临时源 jar（调用方负责删除；条目按名字排序，产物与输入顺序无关）
     */
    public static Path mergeLibrarySources(Path clientJar, List<Path> libraryJars) throws IOException {
        Objects.requireNonNull(clientJar, "clientJar");
        Objects.requireNonNull(libraryJars, "libraryJars");
        Map<String, byte[]> classes = new TreeMap<>();
        Map<String, String> origins = new LinkedHashMap<>();
        // 客户端 jar 的类记成「主源」：库同名的那些只有在事实相同才允许跳过，事实不同必须拒。
        java.util.Set<String> primary = new java.util.TreeSet<>();
        addSourceClasses(clientJar, classes, origins, primary);
        primary.addAll(classes.keySet());
        for (Path library : libraryJars) {
            addSourceClasses(requireFile(library, "libraryJar"), classes, origins, primary);
        }
        // 这个临时 jar 的**名字与时间戳都只属于内部**：名字是随机的，时间戳若取当前时刻，字节也每次不同。
        // 时间戳固定后，它至少是「同一组输入 ⇒ 同一份字节」，即便将来有人把它的 sha 记进别处也不会漂。
        // 但别把它的名字写进产物：产物名要按真 client jar 命名（见 {@link IndexSource}）。
        Path merged = Files.createTempFile("host-index-sources-", ".jar");
        try (ZipOutputStream sink = new ZipOutputStream(Files.newOutputStream(merged))) {
            for (Map.Entry<String, byte[]> entry : classes.entrySet()) {
                ZipEntry written = new ZipEntry(entry.getKey());
                written.setTimeLocal(FIXED_ENTRY_TIME);
                sink.putNextEntry(written);
                sink.write(entry.getValue());
                sink.closeEntry();
            }
        }
        return merged;
    }

    private static void addSourceClasses(
            Path jar,
            Map<String, byte[]> classes,
            Map<String, String> origins,
            java.util.Set<String> primary)
            throws IOException {
        try (ZipFile zip = new ZipFile(jar.toFile())) {
            for (ZipEntry entry : java.util.Collections.list(zip.entries())) {
                if (!entry.getName().endsWith(CLASS_SUFFIX)) {
                    continue;
                }
                // 只并「可索引的类」：`module-info.class`（含多版本 jar 的 `META-INF/versions/N/…`）是打包
                // 元数据，不是类型；两份库各带一份且字节不同是常态，把它们当冲突会把每次并库都判死。
                if (entry.getName().endsWith("module-info.class") || entry.getName().startsWith("META-INF/")) {
                    continue;
                }
                byte[] bytes;
                try (InputStream input = zip.getInputStream(entry)) {
                    bytes = input.readAllBytes();
                }
                String name = entry.getName();
                byte[] previous = classes.putIfAbsent(name, bytes);
                if (previous == null) {
                    origins.put(name, jar.getFileName().toString());
                    continue;
                }
                if (java.util.Arrays.equals(previous, bytes)) {
                    continue;
                }
                // 同名不同字节在真实库集里是常态（fat jar 自带 shade 过的 asm、同一坐标的多份复制）。
                // 判据与 {HostClassIndex} 一致：比**类的事实**（父类 / 接口 / 字段与方法签名），不比原始字节——
                // 两次编译同一份源码字节也会不同，比字节会把正常的库集判死。事实相同就留先到的那份并打印，
                // 事实不同才拒（那才是真的两份不同的类）。
                if (factsOf(previous).equals(factsOf(bytes))) {
                    System.out.println("library-list shadowed class=" + name
                            + " kept=" + origins.get(name) + " dropped=" + jar.getFileName());
                    continue;
                }
                // 宿主自己的类（客户端 jar 的那些）**不许**被库覆盖：那才是这道闸门要防的事
                // （索引说某个原版类有事实 X、真宿主是 Y，结论会集体指向模组）。
                if (primary.contains(name) || name.startsWith("net/minecraft/")) {
                    throw new HostClassIndex.ConflictingClassException(
                            name, origins.get(name), jar.getFileName().toString());
                }
                // 第三方库之间的同名不同事实（asm 9.6 与某个 fat jar 里 shade 的 asm）按 classpath 语义
                // **先到者胜**，并逐条打印：JVM 解析到的就是先到的那一份，索引必须与它一致。
                System.out.println("library-list shadowed class=" + name
                        + " kept=" + origins.get(name) + " dropped=" + jar.getFileName()
                        + " reason=facts-differ(classpath-first-wins)");
            }
        }
    }

    /**
     * 把产物里的**来源身份**改写成真正的客户端 jar。
     *
     * <p>为什么需要这一步：并库时投影器的输入是「客户端 jar + 各库合成出来的一个源」，
     * 而 provenance 的 {@code source.jar} / {@code source.jar.sha256} 会如实记下那份**合成源**——
     * 消费方拿真 client jar 的 sha 去比必然不一致（`scripts/host-index.sh` 的 provenance 自证就会红，
     * 这次正是它抓到的）。来源身份必须是**我们实际拿来当 client 的那份字节**，不是合成源、更不是任何库。
     *
     * <p>写完立刻回读核对：写入点与读取点必须同一份输入自证，只写一次数不核对等于没写。
     */
    public static void rewriteSourceIdentity(Path artifact, Path clientJar) throws IOException {
        Objects.requireNonNull(artifact, "artifact");
        Map<String, String> entries = sourceIdentityEntries(clientJar);
        writeProvenanceEntries(artifact, entries);
        Map<String, String> check = provenanceIfPresent(artifact).orElseThrow(() ->
                new IllegalStateException("改写后读不回 provenance: " + artifact.getFileName()));
        if (!entries.get("source.jar").equals(check.get("source.jar"))
                || !entries.get("source.jar.sha256").equals(check.get("source.jar.sha256"))) {
            throw new IllegalStateException("来源身份写回后与客户端 jar 不一致（读到的 "
                    + check.get("source.jar") + " / " + check.get("source.jar.sha256")
                    + "，期望 " + entries.get("source.jar") + " / " + entries.get("source.jar.sha256") + "）");
        }
    }

    /**
     * 来源身份两键：{@code source.jar}（文件名，不含路径——路径换机器就变）与 {@code source.jar.sha256}。
     *
     * <p>这两键<b>只有一个产出方</b>：按内容寻址那条路把它们当额外键在**命名之前**写进临时产物
     * （{@link #projectAddressed(IndexSource, Path, HostNameMappings, List, HostSrgMappings, HostNameMappings, HostNameMappings, Path, Path, Map)}），
     * 显式文件名那条路在写完之后覆盖（名字由调用方给，覆盖不会让名字失真）。两条路共用这一份构造，
     * 免得「按内容寻址时说的来源」与「写完之后改的来源」是两个值。
     */
    public static Map<String, String> sourceIdentityEntries(Path clientJar) throws IOException {
        Path file = requireFile(clientJar, "clientJar");
        return Map.of(
                "source.jar", file.getFileName().toString(),
                "source.jar.sha256", sha256(file));
    }

    /**
     * 把几条 provenance 写进**已产出**的索引 jar，写完立刻回读核对。
     *
     * <p>与 {@link #rewriteSourceIdentity} 同一套做法（同一个写入点 {@link #rewriteProvenance}、同一种
     * 「写完读回」）。只写一次不核对等于没写：{@code mapping.table.sha256} 这种键的全部价值在于
     * 消费方能拿它跟表自己的自述对撞，写进去的若不是我们要写的值，那一撞就是个哑炮。
     *
     * @param artifact 索引 jar（必须有 provenance，否则抛：没有清单的 jar 里塞这三行是凭空造身份）
     * @param entries  要写/覆盖的键值；键与值都不许为空——空值会让消费方把「我们没记」读成「本来没有」
     */
    public static void writeProvenanceEntries(Path artifact, Map<String, String> entries) throws IOException {
        Objects.requireNonNull(artifact, "artifact");
        Objects.requireNonNull(entries, "entries");
        for (Map.Entry<String, String> entry : entries.entrySet()) {
            if (entry.getKey() == null || entry.getKey().isBlank()
                    || entry.getValue() == null || entry.getValue().isBlank()) {
                throw new IllegalArgumentException("provenance 条目的键与值都不许为空：" + entry.getKey() + "=" + entry.getValue());
            }
        }
        Map<String, String> properties = provenanceIfPresent(artifact).orElseThrow(() ->
                new IllegalStateException("产物里没有 provenance，写不进额外身份: " + artifact.getFileName()));
        Map<String, String> updated = new java.util.LinkedHashMap<>(properties);
        updated.putAll(entries);
        rewriteProvenance(artifact, updated);
        Map<String, String> check = provenanceIfPresent(artifact).orElseThrow(() ->
                new IllegalStateException("改写后读不回 provenance: " + artifact.getFileName()));
        for (Map.Entry<String, String> entry : entries.entrySet()) {
            if (!entry.getValue().equals(check.get(entry.getKey()))) {
                throw new IllegalStateException("provenance 的 " + entry.getKey() + " 写回后读到的不是写进去的值（读到 "
                        + check.get(entry.getKey()) + "，期望 " + entry.getValue() + "）：读不回就不许说这份产物出自哪张表");
            }
        }
    }

    /** 覆盖写回 provenance 条目（其余条目原样保留，顺序不变）。 */
    private static void rewriteProvenance(Path artifact, Map<String, String> properties) throws IOException {
        List<String> lines = new java.util.ArrayList<>();
        lines.add("# 宿主类结构索引投影：只含类名、父类、声明方法/字段, 不是可运行宿主 jar");
        for (Map.Entry<String, String> entry : new java.util.TreeMap<>(properties).entrySet()) {
            lines.add(entry.getKey() + "=" + entry.getValue());
        }
        // 换行一律 '\n'，不用平台默认：用 System.lineSeparator() 时，同一份输入在 Windows 与 Linux 上
        // 产出的索引字节不同、sha 不同、内容寻址的名字也不同——「同一输入两次生成」跨平台就不再成立。
        byte[] body = (String.join("\n", lines) + "\n").getBytes(StandardCharsets.UTF_8);
        Path temp = Files.createTempFile(artifact.getParent(), "index-provenance-", ".tmp");
        try (ZipFile in = new ZipFile(artifact.toFile());
                ZipOutputStream out = new ZipOutputStream(Files.newOutputStream(temp))) {
            for (ZipEntry entry : java.util.Collections.list(in.entries())) {
                // 条目时间必须照抄原条目的：`new ZipEntry(name)` 会把时间设成**当前时刻**，
                // 于是同一个输入两次改写得到两个 sha——而这类产物的全部意义是「内容即身份」。
                // 实测：改写后 sha 每次都变，文件名里的 sha8 与内容对不上（2026-12-19 抓到的）。
                ZipEntry copy = new ZipEntry(entry.getName());
                copy.setTime(entry.getTime());
                out.putNextEntry(copy);
                if (PROVENANCE_ENTRY.equals(entry.getName())) {
                    out.write(body);
                } else {
                    try (InputStream input = in.getInputStream(entry)) {
                        out.write(input.readAllBytes());
                    }
                }
                out.closeEntry();
            }
        }
        Files.move(temp, artifact, java.nio.file.StandardCopyOption.REPLACE_EXISTING);
    }

    public static final String LIBRARIES_DECLARED = "source.libraries.declared";

    /** 见 {@link #LIBRARIES_DECLARED}。 */
    public static final String LIBRARIES_RESOLVED = "source.libraries.resolved";

    /**
     * 把库清单两格写进**已产出**的索引 jar。
     *
     * <p><b>这只属于「调用方指定文件名」那条路</b>：名字不是内容算出来的，所以写完再算 sha 不会让名字失真。
     * 按内容寻址那条路必须先写、再算 sha、再命名，用
     * {@link #projectAddressed(IndexSource, Path, HostNameMappings, List, HostSrgMappings, HostNameMappings, HostNameMappings, Path, Path, Map)}
     * 的额外键参数传进去（键值同样来自 {@link #libraryInventoryEntries}）。
     *
     * @param declared 版本清单声明的库条数
     * @param resolved 实际并进索引的库条数（{@code 0 <= resolved <= declared}）
     */
    public static void writeLibraryInventory(Path jar, int declared, int resolved) throws IOException {
        writeProvenanceEntries(requireFile(jar, "jar"), libraryInventoryEntries(declared, resolved));
    }

    /**
     * 库清单两键的**唯一产出方**：按内容寻址那条路在命名之前把它们当额外键写进临时产物，
     * 显式文件名那条路在写完之后覆盖。两条路共用这一份构造与同一条「0 <= resolved <= declared」判据。
     */
    public static Map<String, String> libraryInventoryEntries(int declared, int resolved) {
        if (declared < 0 || resolved < 0 || resolved > declared) {
            throw new IllegalArgumentException("库清单数不成立：declared=" + declared + " resolved=" + resolved
                    + "（要求 0 <= resolved <= declared）；声称并全了必须有据");
        }
        return Map.of(
                LIBRARIES_DECLARED, Integer.toString(declared),
                LIBRARIES_RESOLVED, Integer.toString(resolved));
    }

    public static java.util.Optional<Map<String, String>> provenanceIfPresent(Path jar) throws IOException {
        Path file = requireFile(jar, "jar");
        Map<String, String> properties = new LinkedHashMap<>();
        try (java.util.zip.ZipFile zip = new java.util.zip.ZipFile(file.toFile())) {
            ZipEntry entry = zip.getEntry(PROVENANCE_ENTRY);
            if (entry == null) {
                return java.util.Optional.empty();
            }
            try (InputStream raw = zip.getInputStream(entry)) {
                for (String line : new String(raw.readAllBytes(), StandardCharsets.UTF_8).split("\n")) {
                    String text = line.trim();
                    if (text.isEmpty() || text.startsWith("#") || !text.contains("=")) {
                        continue;
                    }
                    int eq = text.indexOf('=');
                    properties.put(text.substring(0, eq), text.substring(eq + 1));
                }
            }
        }
        return java.util.Optional.of(Map.copyOf(properties));
    }

    /**
     * 一次自证的单项：**哪一维、期望是什么、产物里记的是什么**——三样缺一，读日志的人就判不出该重建索引
     * 还是该查生成器。
     *
     * <p>它是「核对」这件事的最小单位：{@link #verifyProvenance} 拿它决定收不收，
     * {@link #provenanceState} 拿它决定三态，{@code --verify-tables} 拿它逐行印出来。三处的判据
     * 只有这一份——分开写就会一边说 PRESENT、一边说 mismatch，而两种标签在归因行里的意思相反。
     */
    public record ProvenanceCheck(String dimension, String expected, String actual) {

        /** 一维的三种结局。三态而不是布尔：**「写了但不同」与「根本没写」处置不同**，折成一个假值就分不清了。 */
        public enum State {
            /** 记的与期望一致。 */
            MATCH,
            /** 记了、但与期望不同：拿它当基准得出的结论会集体指向模组。**拒。** */
            MISMATCH,
            /** 没记：这份产物证明不了自己按哪一版建的。如实记「证明不了」，不当通过、也不拒。 */
            ABSENT
        }

        public State state() {
            if (actual == null || actual.isBlank()) {
                return State.ABSENT;
            }
            return expected != null && expected.equals(actual) ? State.MATCH : State.MISMATCH;
        }

        /** 对得上。{@code ABSENT} 不算对得上——证明不了就是证明不了。 */
        public boolean ok() {
            return state() == State.MATCH;
        }

        /** 这一维该不该拒消费：只有「写了但不同」拒。 */
        public boolean refuses() {
            return state() == State.MISMATCH;
        }

        /** 一行读数：{@code dimension=source.minecraft.version state=mismatch expected=1.20.1 actual=1.21.1}。 */
        public String describe() {
            return "dimension=" + dimension + " state=" + state().name().toLowerCase(java.util.Locale.ROOT)
                    + " expected=" + expected + " actual=" + (actual == null ? "absent" : actual);
        }
    }

    /**
     * 这份 provenance 的三条自证轴：格式、生成器指纹、来源版本。
     *
     * <p>前两条回答「按哪版判据读」，第三条回答「读的是哪一版的字节」。上一次真实事故（1.21.1 索引喂 1.20.1
     * 判据，未解析构造器 4 → 24，结论集体指向模组）正好落在第三条上：只核生成器时它就是全对。
     */
    public static List<ProvenanceCheck> provenanceChecks(Map<String, String> properties) throws IOException {
        java.util.Objects.requireNonNull(properties, "provenance");
        return List.of(
                new ProvenanceCheck("format", INDEX_FORMAT, properties.get("format")),
                new ProvenanceCheck(
                        "generator.class.sha256", generatorFingerprint(), properties.get("generator.class.sha256")),
                new ProvenanceCheck(
                        SOURCE_MINECRAFT_VERSION,
                        dev.unimute.versions.Versions.minecraft(),
                        properties.get(SOURCE_MINECRAFT_VERSION)));
    }

    /** provenance 里缺了哪些必填项：缺项与「值不一样」是两件事，读的人要分得开。 */
    public static List<String> missingProvenanceKeys(Map<String, String> properties) {
        java.util.Objects.requireNonNull(properties, "provenance");
        List<String> missing = new java.util.ArrayList<>();
        for (String key : PROVENANCE_KEYS) {
            if (!properties.containsKey(key)) {
                missing.add(key);
            }
        }
        return List.copyOf(missing);
    }

    /**
     * 读产物的 provenance，核对「这份产物能不能被消费」：必填项必须齐全，且格式、生成器指纹、来源版本
     * **三项都对得上**。
     *
     * <p>按内容寻址命名时文件名已经钉住内容，这一步是给**没有按内容命名**的旧产物兜底。任何一项不符都说明
     * 它不能当基准——拿它得出的结论会集体指向模组，而模组是对的。
     */
    public static Map<String, String> verifyProvenance(Path jar) throws IOException {
        Path file = requireFile(jar, "jar");
        Map<String, String> properties = provenanceIfPresent(file)
                .orElseThrow(() -> new IllegalStateException(
                        "索引 jar 里没有 " + PROVENANCE_ENTRY + "，无法自证来源: " + file));
        List<String> missing = missingProvenanceKeys(properties);
        if (!missing.isEmpty()) {
            throw new IllegalStateException("索引 jar 的 provenance 缺 " + String.join(", ", missing)
                    + "，无法分辨「接口本来没字段」与「加载器写漏了」，也证明不了它是按哪一版建的: " + file);
        }
        List<ProvenanceCheck> refused = provenanceChecks(properties).stream()
                .filter(ProvenanceCheck::refuses)
                .toList();
        if (!refused.isEmpty()) {
            throw new IllegalStateException("索引 jar 与本版判据不符（"
                    + refused.stream().map(ProvenanceCheck::describe).collect(java.util.stream.Collectors.joining("; "))
                    + "）：拿它当基准会得出「模组声明不存在」的假缺口，拒绝消费 " + file);
        }
        return Map.copyOf(properties);
    }

    /**
     * 产物里的垫片类清单（点分）；没有这张表时是空集合（老格式产物，消费方据此按 COVER 处理）。
     *
     * <p><b>读不出来抛 {@link java.io.UncheckedIOException}，不是返回空集合。</b>两个结局必须分开：
     * 「这张表本来就没有」（老格式产物）是一个事实，返回空集合；「表在、读不动」是我们的数据问题，
     * 返回空集合会让调用方把垫片类当宿主原文——那是归因错误的老路。
     *
     * <p>为什么是**非受检**：调用点之一 `HostClassIndex.mergeSource` 跑在并行流的 consumer 里，
     * 那里本来就不能抛受检异常（`1c96ddc48` 把它改成 static 时丢掉了 `throws`，编译当场红）。
     */
    public static java.util.Set<String> verifiedShimClassesOf(Path jar) {
        try {
            return tsvNamesOf(requireFile(jar, "jar"), SHIM_COMPLETE_ENTRY);
        } catch (IOException unreadable) {
            throw new java.io.UncheckedIOException("读不动 " + jar + " 里的 " + SHIM_COMPLETE_ENTRY
                    + "：" + unreadable.getMessage() + "；读不到垫片名单等于把垫片类当宿主原文，不许当空集合放过去",
                    unreadable);
        }
    }

    /** 读一只 jar 里的点名表（一行一个、忽略空行与 {@code #} 注释）；没有这张表就是空集合。 */
    private static Set<String> tsvNamesOf(Path jar, String entryName) throws IOException {
        Set<String> names = new TreeSet<>();
        try (java.util.zip.ZipFile zip = new java.util.zip.ZipFile(jar.toFile())) {
            ZipEntry entry = zip.getEntry(entryName);
            if (entry != null) {
                try (InputStream raw = zip.getInputStream(entry)) {
                    for (String line : new String(raw.readAllBytes(), StandardCharsets.UTF_8).split("\n")) {
                        String text = line.trim();
                        if (!text.isEmpty() && !text.startsWith("#")) {
                            names.add(text);
                        }
                    }
                }
            }
        }
        return Set.copyOf(names);
    }

    /**
     * 产物里的垫片类清单（点分）；没有这张表时是空集合（老格式产物）。
     *
     * <p>与 {@link #verifiedShimClassesOf(Path)} 同一条口径：**表本来没有** → 空集合；
     * **表在、读不动** → 抛 {@link java.io.UncheckedIOException}。理由与那条一样：读不到名单时返回空集合，
     * 会让调用方把垫片类当成宿主原文，归因从「我们没承载」翻成「模组声明不存在」。
     */
    public static java.util.Set<String> shimClassesOf(Path jar) {
        // requireFile 自己就把「文件不在」抛成 IllegalArgumentException（不返回空、不猜），所以这里不接它。
        Path file = requireFile(jar, "jar");
        java.util.Set<String> names = new java.util.TreeSet<>();
        try (java.util.zip.ZipFile zip = new java.util.zip.ZipFile(file.toFile())) {
            ZipEntry entry = zip.getEntry(SHIM_ENTRY);
            // 没有这张表就是空集合（老格式产物）：这是「选项缺席」，不是被守卫住然后静默返回的空分支。
            if (entry != null) {
                try (InputStream raw = zip.getInputStream(entry)) {
                    for (String line : new String(raw.readAllBytes(), StandardCharsets.UTF_8).split("\n")) {
                        String text = line.trim();
                        if (!text.isEmpty() && !text.startsWith("#")) {
                            names.add(text);
                        }
                    }
                }
            }
        } catch (IOException unreadable) {
            throw new java.io.UncheckedIOException("读不动 " + file + " 里的 " + SHIM_ENTRY + "："
                    + unreadable.getMessage() + "；读不到垫片名单等于把垫片类当宿主原文，不许当空集合放过去",
                    unreadable);
        }
        return java.util.Set.copyOf(names);
    }

    /** provenance 的三态结论：齐全且由当前生成器产出 / 根本没有清单 / 有清单却证明不了是哪一版。 */
    public enum ProvenanceState {
        PRESENT("present"),
        ABSENT("none"),
        FOREIGN("mismatch");

        private final String label;

        ProvenanceState(String label) {
            this.label = label;
        }

        /** 印进归因那一行的形态：{@code present} / {@code none} / {@code mismatch}。 */
        public String label() {
            return label;
        }
    }

    /**
     * 这份 jar 的 provenance 处于哪一态。<b>全仓只此一份判断</b>，消费方（注册表、{@code --alias} 刷新）都按它说。
     *
     * <p>与 {@link #verifyProvenance} 共用同一份解析（{@link #provenanceIfPresent}）与同一份必填清单
     * （{@link #PROVENANCE_KEYS}）：一个答「能不能消费」，一个答「处于哪一态」，判据不许分成两套。
     *
     * <p><b>有清单却缺必填项，归 {@link ProvenanceState#FOREIGN} 而不是 {@code ABSENT}</b>：
     * 那份 jar 自称是我们的产物，只是证明不了是哪一版生成的。把它印成 {@code none}，等于把「过期索引」
     * 藏进一行看起来正常的归因里——而「过期索引 + 我们的判据」得出的结论会集体指向模组。
     */
    public static ProvenanceState provenanceState(Path jar) throws IOException {
        java.util.Optional<Map<String, String>> claimed = provenanceIfPresent(requireFile(jar, "jar"));
        if (claimed.isEmpty()) {
            return ProvenanceState.ABSENT;
        }
        Map<String, String> properties = claimed.get();
        if (!missingProvenanceKeys(properties).isEmpty()) {
            return ProvenanceState.FOREIGN;
        }
        // 三条轴（格式 / 生成器指纹 / 来源版本）由 provenanceChecks 一处判：这里挑着比几个键，
        // 迟早出现「STATE 说 present、消费方按另一维拒掉」——两份判据并存时谁也说不清哪边错。
        boolean anyRefused = provenanceChecks(properties).stream().anyMatch(ProvenanceCheck::refuses);
        return anyRefused ? ProvenanceState.FOREIGN : ProvenanceState.PRESENT;
    }

    /** 产物的 sha256（小写十六进制），用于把「验过哪一份索引」写进文档而不是写路径。 */
    public static String sha256(Path file) throws IOException {
        MessageDigest digest;
        try {
            digest = MessageDigest.getInstance("SHA-256");
        } catch (NoSuchAlgorithmException unsupported) {
            throw new IllegalStateException("JVM 必须提供 SHA-256", unsupported);
        }
        try (InputStream in = Files.newInputStream(requireFile(file, "file"))) {
            byte[] buffer = new byte[1 << 16];
            int read = in.read(buffer);
            while (read > 0) {
                digest.update(buffer, 0, read);
                read = in.read(buffer);
            }
        }
        return HexFormat.of().formatHex(digest.digest());
    }

    /**
     * 一次源 jar 扫描的三种数：读成的类、jar 里 {@code .class} 条目的**原始条数**、以及「哪一条没收、为什么」。
     *
     * <p>三者缺一，{@code source.classes} 就又变成「我们收完的数」——自己给自己作证：静默跳过时两个数一起变小，
     * 任何断言都照样通过，而读者看到的仍然是一个漂亮的数。原始条数是从 zip 目录独立数出来的，与解析结果无关。
     */
    record SourceScan(Map<String, SourceClass> classes, int rawEntries, Map<String, String> excluded) {

        SourceScan {
            classes = Collections.unmodifiableMap(classes);
            excluded = Collections.unmodifiableMap(excluded);
        }

        /** 逐条写出「哪一条没收、为什么」；一项都没有时写 {@code none}，不写空串。 */
        String excludedNames() {
            if (excluded.isEmpty()) {
                return "none";
            }
            List<String> rows = new ArrayList<>();
            for (Map.Entry<String, String> entry : excluded.entrySet()) {
                rows.add(entry.getKey() + "(" + entry.getValue() + ")");
            }
            return String.join(",", rows);
        }
    }

    private static Map<String, SourceClass> readClasses(Path clientJar) throws IOException {
        return scanSource(clientJar).classes();
    }

    /**
     * 扫一个源 jar，并把「收不进来的条目」逐条留名。
     *
     * <p>三种收不进来的形态，以前都是静默跳过（连计数都没有）：{@code META-INF/} 下的 {@code .class}
     * （多版本载荷）、模块描述符、以及**两个条目声明同一个内部类名**（后者此前是 {@code put} 覆盖，
     * 先到的那个连同它的成员表一起消失，且没有任何痕迹）。前两种是规范允许的排除，第三种是缺陷形态；
     * 三种都必须能被读到，因为「少收了类」与「源里就没有这个类」在索引里长得一模一样。
     */
    static SourceScan scanSource(Path jar) throws IOException {
        Map<String, SourceClass> sources = new TreeMap<>();
        Map<String, String> excluded = new TreeMap<>();
        Map<String, String> firstEntryByClass = new LinkedHashMap<>();
        int[] raw = new int[1];
        try (InputStream rawStream = Files.newInputStream(jar);
                ZipInputStream zip = new ZipInputStream(rawStream)) {
            ZipEntry entry = zip.getNextEntry();
            while (entry != null) {
                String name = entry.getName();
                if (!entry.isDirectory() && name.endsWith(CLASS_SUFFIX)) {
                    raw[0]++;
                    if (name.startsWith(JAR_METADATA_PREFIX)) {
                        excluded.put(name, "位于 " + JAR_METADATA_PREFIX + " 下，按规范不投影");
                    } else {
                        ClassFactsReader reader = read(zip, name);
                        String first = firstEntryByClass.putIfAbsent(reader.className(), name);
                        if (MODULE_INFO.equals(reader.className())) {
                            excluded.put(name, "模块描述符，没有类事实可投影");
                        } else if (first != null) {
                            excluded.put(name, "与条目 " + first + " 声明同一个内部类名 " + reader.className());
                        } else {
                            sources.put(
                                    reader.className(),
                                    new SourceClass(
                                            reader.className(),
                                            reader.access(),
                                            reader.superName(),
                                            reader.isInterface(),
                                            reader.methods(),
                                            reader.fields(),
                                            reader.interfaces(),
                                            reader.nested()));
                        }
                    }
                }
                zip.closeEntry();
                entry = zip.getNextEntry();
            }
        }
        if (sources.isEmpty()) {
            throw new IllegalArgumentException("客户端 jar 里没有任何 class 条目，无法投影: " + jar.getFileName());
        }
        if (raw[0] != sources.size() + excluded.size()) {
            // 这条不等式成立的唯一可能是「有条目既没读成类、也没被记名」——静默少算的入口就在那里。
            throw new IllegalStateException("源 jar 的 .class 条目数对不上账: " + jar.getFileName() + " 原始条目 " + raw[0]
                    + "，读成类 " + sources.size() + "，留名排除 " + excluded.size()
                    + "。三者不等说明有条目在没人记录的地方消失了");
        }
        return new SourceScan(sources, raw[0], excluded);
    }

    private static ClassFactsReader read(ZipInputStream zip, String origin) throws IOException {
        byte[] bytes = zip.readAllBytes();
        ClassReader reader;
        try {
            reader = new ClassReader(bytes);
        } catch (RuntimeException malformed) {
            throw new HostClassIndex.CorruptClassException(origin, malformed);
        }
        ClassFactsReader facts = new ClassFactsReader();
        try {
            reader.accept(facts, FLAGS);
        } catch (RuntimeException malformed) {
            throw new HostClassIndex.CorruptClassException(origin, malformed);
        }
        return facts;
    }

    /**
     * 把 overlay 的成员并进基础类。**成员名必须先换到基础侧的命名空间再比**——这一条是全部要害。
     *
     * <p>补丁 jar 的形态是「名字 SRG、描述符 mojmap」，基础 jar 是「混淆名、经表投到 intermediary」。
     * 名字与描述符各在一套命名空间里，所以任何「名字 + 描述符」去查的 SRG 表都落空：实测把
     * `source.extra.members.added` 报成 30088，而真被补丁加上去的只有 137 条。
     * **「成员数暴涨」就是「没换命名空间」的指纹。**
     *
     * <p>换法：SRG 名走 {@code srg→intermediary} 表**按成员名**查（三档：本类+描述符 → 全表同名+描述符 →
     * 全表同名唯一），仍不唯一就按原名放行并计数，不猜；Forge 自己加的成员本来就没有 SRG 名，
     * 原样保留就是它的 identity。
     */
    private static SourceClass mergeMembers(
            SourceClass base,
            SourceClass overlay,
            HostNameMappings naming,
            HostNameMappings mojmapToIntermediary,
            HostNameMappings srgToIntermediary,
            int[] added,
            int[] accessChanged,
            int[] unresolved) {
        // 基础侧的成员文本是**原文**（混淆名），emit 时才投影；这里必须用同一口径先换过，
        // 否则拿「混淆名 + 混淆描述符」去比 overlay 的「intermediary 名 + 描述符」，
        // 任何类都一条也对不上——那正是「added ≈ 每类成员数」的来源。
        Map<String, SourceMember> methods = new LinkedHashMap<>();
        for (SourceMember member : base.methods()) {
            String text = member.text();
            int paren = text.indexOf('(');
            String mapped = naming.methodName(base.name(), text.substring(0, paren), text.substring(paren))
                    + naming.remapDescriptor(text.substring(paren));
            methods.put(mapped, new SourceMember(mapped, member.access()));
        }
        Map<String, SourceMember> fields = new LinkedHashMap<>();
        for (SourceMember member : base.fields()) {
            String text = member.text();
            int colon = text.indexOf(':');
            String mapped = naming.fieldName(base.name(), text.substring(0, colon), text.substring(colon + 1))
                    + ":" + naming.remapDescriptor(text.substring(colon + 1));
            fields.put(mapped, new SourceMember(mapped, member.access()));
        }
        for (SourceMember member : overlay.methods()) {
            mergeOne(methods, member, HostNameMappings.MemberKind.METHOD, mojmapToIntermediary, srgToIntermediary,
                    added, accessChanged, unresolved);
        }
        for (SourceMember member : overlay.fields()) {
            mergeOne(fields, member, HostNameMappings.MemberKind.FIELD, mojmapToIntermediary, srgToIntermediary,
                    added, accessChanged, unresolved);
        }
        return new SourceClass(
                base.name(),
                base.access(),
                base.superName(),
                base.declaredInterface(),
                List.copyOf(methods.values()),
                List.copyOf(fields.values()),
                base.interfaces(),
                base.nested());
    }

    private static void mergeOne(
            Map<String, SourceMember> target,
            SourceMember member,
            HostNameMappings.MemberKind kind,
            HostNameMappings mojmapToIntermediary,
            HostNameMappings srgToIntermediary,
            int[] added,
            int[] accessChanged,
            int[] unresolved) {
        String text = member.text();
        int paren = text.indexOf('(');
        boolean method = paren >= 0;
        int split = method ? paren : text.indexOf(':');
        String name = text.substring(0, split);
        String descriptor = text.substring(split);
        String targetName = name;
        if (srgToIntermediary != null && looksSrgMember(name)) {
            java.util.Optional<String> mapped = srgToIntermediary.mappedMemberGlobally(name, descriptor, kind);
            if (mapped.isEmpty()) {
                java.util.List<String> byName = srgToIntermediary.mappedMembersGlobally(name, kind);
                if (byName.size() == 1) {
                    mapped = java.util.Optional.of(byName.get(0));
                }
            }
            if (mapped.isPresent()) {
                targetName = mapped.get();
            } else {
                // 查不到就按原名放行并**计数**：这三万条里到底有多少是真新增，靠这一栏回答。
                unresolved[0]++;
            }
        }
        // 字段的描述符不带冒号：冒号是成员文本的分隔符，带进 Type.getType 会炸。
        String descriptorBody = method ? descriptor : text.substring(split + 1);
        String mappedDescriptor =
                mojmapToIntermediary == null ? descriptorBody : mojmapToIntermediary.remapDescriptor(descriptorBody);
        String key = method ? targetName + mappedDescriptor : targetName + ":" + mappedDescriptor;
        SourceMember existing = target.get(key);
        if (existing == null) {
            target.put(key, new SourceMember(key, member.access()));
            added[0]++;
            return;
        }
        if (existing.access() != member.access()) {
            // 补丁面是打过补丁之后的真相（提升可见性正是补丁常做的事），access 取它那一份并计数。
            target.put(key, new SourceMember(key, member.access()));
            accessChanged[0]++;
        }
    }

    /** {@code m_123_} / {@code f_123_}：SRG 只登记原版成员，别的名字原样保留就是它的 identity。 */
    private static boolean looksSrgMember(String name) {
        if (name.length() < 5) {
            return false;
        }
        char head = name.charAt(0);
        if (head != 'm' && head != 'f') {
            return false;
        }
        if (name.charAt(1) != '_' || name.charAt(name.length() - 1) != '_') {
            return false;
        }
        for (int index = 2; index < name.length() - 1; index++) {
            if (!Character.isDigit(name.charAt(index))) {
                return false;
            }
        }
        return true;
    }

    private static byte[] emit(HostNameMappings naming, SourceClass sourceClass, String mappedName) {
        return emit(naming, sourceClass, mappedName, null, new int[1]);
    }

    /**
     * 产出单个类的骨架字节。
     *
     * @param officialNames 非 null 时，overlay 类按 **mojmap 原名 + SRG→mojmap 成员名** 写入：
     *     Forge 的补丁 jar 里类名已经是 mojmap（补丁过程解了混淆），成员名却还是 SRG
     *     （实测 {@code PoseStack#m_85836_}）。{@code naming} 对这类成员查不到行，
     *     原样写出去就是一个「类名对、成员名谁都不认识」的骨架——编译期能看见类、看不见方法。
     * @param srgUnresolved 累计「SRG 名换不成 mojmap」的成员数，必须报出来，不许静默
     */
    private static byte[] emit(
            HostNameMappings naming,
            SourceClass sourceClass,
            String mappedName,
            HostSrgMappings officialNames,
            int[] srgUnresolved) {
        ClassWriter writer = new ClassWriter(0);
        // 类级访问位同样按源字节码原样带过去，不许一律 ACC_PUBLIC：`class_702$class_4091` 在原版里是
        // 外层的 private 成员（InnerClasses 写 `private static`，类自身 flags 是 INTERFACE|ABSTRACT），
        // 写成 public 会让「引用它当编译期类型」看起来可行，而真实公开面根本不是它。
        int classAccess = sourceClass.access();
        String superName = sourceClass.superName() == null ? null : naming.classNameOrSame(sourceClass.superName());
        String[] mappedInterfaces = sourceClass.interfaces().stream()
                .map(naming::classNameOrSame)
                .sorted()
                .toArray(String[]::new);
        writer.visit(Opcodes.V21, classAccess, mappedName, null, superName, mappedInterfaces);
        emitNested(writer, sourceClass.nested(), naming);
        for (SourceMember method : sourceClass.methods()) {
            String text = method.text();
            int paren = text.indexOf('(');
            String name = officialNames == null
                    ? naming.methodName(sourceClass.name(), text.substring(0, paren), text.substring(paren))
                    : officialName(officialNames, sourceClass.name(), text, srgUnresolved);
            String descriptor = officialNames == null ? naming.remapDescriptor(text.substring(paren)) : text.substring(paren);
            // 访问位按源字节码原样带过去：产物里一律 ACC_PUBLIC 时，下游访问裁决恒 ACCESSIBLE，
            // 那道闸就成了摆设（它从没拦过任何东西，而报表上一点异常都看不出来）。
            MethodVisitor visitor = writer.visitMethod(method.access(), name, descriptor, null, null);
            visitor.visitEnd();
        }
        for (SourceMember field : sourceClass.fields()) {
            String text = field.text();
            int colon = text.indexOf(':');
            String name = officialNames == null
                    ? naming.fieldName(sourceClass.name(), text.substring(0, colon), text.substring(colon + 1))
                    : officialName(officialNames, sourceClass.name(), text, srgUnresolved);
            String descriptor = officialNames == null ? naming.remapDescriptor(text.substring(colon + 1)) : text.substring(colon + 1);
            writer.visitField(field.access(), name, descriptor, null, null).visitEnd();
        }
        writer.visitEnd();
        return writer.toByteArray();
    }

    /**
     * 「同一类型的两个名字」的行，逐行升序。
     *
     * <p>输入是产物里的全部条目名（{@code *.class}）；每一条都拿去 mojmap→intermediary 表里问一次：
     * 有对照且与原名不同就写一行，同名（identity）与表里没有（absent）都不写。
     *
     * <p>absent 不写行是对的：它表示这个类在 mojmap 侧没有登记，也就是它本来就只有这一个名字。
     * 但**数出来**——provenance 的 {@code type.alias.rows} 就是写了多少行，读的人能据此判断有没有漏。
     */
    /**
     * overlay 类的规范键：有 mojmap→intermediary 行就按它落到规范键，没有行就按原名。
     *
     * <p>为什么必须投影：overlay jar 的类名是 mojmap（{@code com/mojang/blaze3d/pipeline/RenderTarget}），
     * 基础客户端 jar 的类名是 intermediary（{@code net/minecraft/class_276}）——同一个类。按条目名去重时
     * 两张名字对不上，产物里就出现<b>同一个类的两条条目</b>，下游按哪个名字命中都对，但成员判定会随
     * 「先命中哪一份」漂移，且 {@code index.classes} 把同一批类数了两遍（实测 1421 类双键）。
     *
     * <p>没有映射行的 overlay 类按原名：Mojang 的映射覆盖整个客户端 jar，「表里没有」等于「从未被混淆」，
     * 这一点与 {@code resolveClass} 的 {@code Absent} 在基础 jar 上的含义正好相反，所以这里不用 Absent 判丢。
     */
    /** overlay 类名的归位结果：要么给出目标命名空间里的名字，要么带一条原因拒绝（不许静默按原名写进去）。 */
    private record OverlayName(String canonical, String rejection) {}

    /**
     * overlay 类名归位：**一份产物只许一套命名空间**。
     *
     * <p>此前这里是「查不到就按原名返回」，于是 Forge 二进制补丁 jar 的 1400 多个 mojmap 名类
     * 与主 jar 投影出的 {@code class_*} 并排落进同一份索引：同一个身份两个键，消费方拿 mojmap 名查到空、
     * 拿 {@code class_*} 查到有，两边都「有证据」，而类其实只有一份。
     *
     * <p>判据分三档：
     * <ul>
     *   <li>表里查得到 → 用表里的目标名；</li>
     *   <li>不是 {@code net/minecraft/**} 的类（垫片、库、JDK 包）→ 保持原名：它们本来就不属于被投影的那一列；</li>
     *   <li>是 {@code net/minecraft/**} 却查不到（没给表、或表里没有这一行）→ **拒绝**，由调用方逐条点名并计数。</li>
     * </ul>
     */
    private static OverlayName overlayCanonicalName(
            String className, HostNameMappings naming, HostNameMappings mojmapToIntermediary) {
        if (mojmapToIntermediary != null) {
            HostNameMappings.ClassResolution resolution = mojmapToIntermediary.resolveClass(className);
            if (resolution instanceof HostNameMappings.ClassResolution.Mapped mapped) {
                return new OverlayName(mapped.target(), null);
            }
        }
        if (!className.startsWith(VANILLA_PACKAGE)) {
            return new OverlayName(naming.classNameOrSame(className), null);
        }
        return new OverlayName(null, mojmapToIntermediary == null ? "no-mapping-table" : "no-mapping-row");
    }

    /** yarn 表反向索引：intermediary → 全部 yarn 写法（一个类可以有多个 yarn 名，都是同一靶子）。 */
    private static Map<String, List<String>> yarnInverse(Map<String, byte[]> entries) {
        Map<String, List<String>> byTarget = new TreeMap<>();
        // 没有 yarn 表是合法形态（没给 --yarn-alias）：用 Optional 链表达「这一项不存在」，
        // 而不是一个 null 守卫——守卫分支与「表在但为空」在形式上再也分不开。
        java.util.Optional.ofNullable(entries.get(YARN_ALIAS_ENTRY))
                .ifPresent(bytes -> parseYarnInverse(bytes, byTarget));
        return byTarget;
    }

    private static void parseYarnInverse(byte[] bytes, Map<String, List<String>> byTarget) {
        for (String line : new String(bytes, StandardCharsets.UTF_8).split("\n")) {
            if (line.isBlank()) {
                continue;
            }
            int tab = line.indexOf('\t');
            if (tab <= 0 || tab == line.length() - 1) {
                continue;
            }
            byTarget.computeIfAbsent(line.substring(tab + 1), ignored -> new ArrayList<>())
                    .add(line.substring(0, tab));
        }
    }

    /** 名字表的一次产出：行（{@code 写法\t规范键}，升序）与被跳过的写法数。 */
    private record NameIndexRows(List<String> rows, int shadowed, boolean built) {

        static NameIndexRows none() {
            return new NameIndexRows(List.of(), 0, false);
        }
    }

    /**
     * 生成名字表：每个规范键的全部已知写法（mojmap + yarn）→ 规范键。
     *
     * <p>与 {@link #typeAliasRows} 的方向相反：那张表是「拿产物里的条目名去映射表里问一次」，
     * 这张表是「拿映射本身反过来问每个条目有哪些写法」，所以完整性由构造保证——实测旧表在 7413 个
     * 有条目的类里漏了 5992 个。
     *
     * <p>写法如果本身就是条目键，不写行（真名优先，写了也只是把同一个字符串映射到自己），计入 shadowed。
     */
    private static NameIndexRows nameIndexRows(
            java.util.Set<String> entryNames,
            HostNameMappings mojmapToIntermediary,
            Map<String, List<String>> yarnByTarget) {
        Set<String> canonical = new TreeSet<>();
        for (String entry : entryNames) {
            if (entry.endsWith(CLASS_SUFFIX)) {
                canonical.add(entry.substring(0, entry.length() - CLASS_SUFFIX.length()));
            }
        }
        Map<String, String> rows = new TreeMap<>();
        int shadowed = 0;
        for (String key : canonical) {
            String mojmap = mojmapToIntermediary.sourceClassNameOrSame(key);
            if (mojmap != null && !mojmap.equals(key)) {
                if (canonical.contains(mojmap)) {
                    shadowed++;
                } else {
                    rows.putIfAbsent(mojmap, key);
                }
            }
            for (String yarn : yarnByTarget.getOrDefault(key, List.of())) {
                if (yarn.equals(key)) {
                    continue;
                }
                if (canonical.contains(yarn)) {
                    shadowed++;
                    continue;
                }
                rows.putIfAbsent(yarn, key);
            }
        }
        List<String> lines = new ArrayList<>(rows.size());
        for (Map.Entry<String, String> row : rows.entrySet()) {
            lines.add(row.getKey() + "\t" + row.getValue());
        }
        return new NameIndexRows(List.copyOf(lines), shadowed, true);
    }

    private static List<String> typeAliasRows(java.util.Set<String> entryNames, HostNameMappings mojmapToIntermediary) {
        List<String> rows = new ArrayList<>();
        for (String entry : entryNames) {
            if (!entry.endsWith(CLASS_SUFFIX)) {
                continue;
            }
            String mojmapName = entry.substring(0, entry.length() - CLASS_SUFFIX.length());
            HostNameMappings.ClassResolution resolution = mojmapToIntermediary.resolveClass(mojmapName);
            if (resolution instanceof HostNameMappings.ClassResolution.Mapped mapped) {
                rows.add(mojmapName + "	" + mapped.target());
            }
        }
        Collections.sort(rows);
        return rows;
    }

    /**
     * 成员的正式名：SRG 名换成 mojmap，换不出来就<b>报数</b>并保留原名。
     *
     * <p>保留原名而不是丢弃，是因为丢弃会让产物里少一个成员、下游以为它不存在；
     * 保留原名至少让「这里有个成员、名字没换过来」这件事可见，而计数进 provenance 由自证行说明。
     */
    private static String officialName(
            HostSrgMappings officialNames, String owner, String memberText, int[] srgUnresolved) {
        if (memberText.startsWith("<")) {
            return memberText.substring(0, memberText.indexOf('('));
        }
        java.util.Optional<String> official = officialNames.officialMember(owner, memberText);
        if (official.isPresent()) {
            String translated = official.get();
            int stop = translated.indexOf('(');
            if (stop < 0) {
                stop = translated.indexOf(':');
            }
            return stop < 0 ? translated : translated.substring(0, stop);
        }
        if (HostSrgMappings.looksSrg(memberText)) {
            srgUnresolved[0]++;
        }
        int stop = memberText.indexOf('(');
        if (stop < 0) {
            stop = memberText.indexOf(':');
        }
        return stop < 0 ? memberText : memberText.substring(0, stop);
    }

    /**
     * 把「我是嵌套类」的四个属性按映射后的类名写回产物。
     *
     * <p>类名一律过 {@code classNameOrSame}：这些属性里写的是内部名，产物整体换了命名空间，
     * 原样抄过去会指向一个不存在的类——那种产物既能生成、也能读名字，唯独当不了编译期 classpath。
     * {@code EnclosingMethod} 的方法名与描述符同成员一样走映射，否则编译器在外层类上找不到那个方法。
     */
    private static void emitNested(ClassWriter writer, NestedFacts nested, HostNameMappings naming) {
        // 顺序按 ClassVisitor 的约定：visitNestHost → visitOuterClass → visitNestMember → visitInnerClass。
        // ClassWriter 本身不挑顺序，但 CheckClassAdapter 挑；照约定写，以后有人挂校验时不会突然红。
        if (nested.nestHost() != null) {
            writer.visitNestHost(naming.classNameOrSame(nested.nestHost()));
        }
        if (nested.enclosingOwner() != null) {
            String method = nested.enclosingMethod() == null
                    ? null
                    : naming.methodName(
                            nested.enclosingOwner(), nested.enclosingMethod(), nested.enclosingDescriptor());
            String descriptor = nested.enclosingDescriptor() == null
                    ? null
                    : naming.remapDescriptor(nested.enclosingDescriptor());
            writer.visitOuterClass(naming.classNameOrSame(nested.enclosingOwner()), method, descriptor);
        }
        for (String member : nested.nestMembers()) {
            writer.visitNestMember(naming.classNameOrSame(member));
        }
        for (InnerClassFacts inner : nested.innerClasses()) {
            String mapped = naming.classNameOrSame(inner.name());
            // 简单名必须跟着映射后的类名走：类名换成 class_2556$class_7602 而简单名还留着混淆的 a，
            // javac 就认「class_2556 里有个叫 a 的成员类」，源码里的 class_2556.class_7602 报找不到——
            // 而类文件就在那里、名字也对得上。匿名类的 simpleName 是 null，本来就没有简单名，保持 null。
            int dollar = mapped.lastIndexOf('$');
            String simple = inner.innerName() == null || dollar < 0
                    ? inner.innerName() : mapped.substring(dollar + 1);
            writer.visitInnerClass(
                    mapped,
                    inner.outerName() == null ? null : naming.classNameOrSame(inner.outerName()),
                    simple,
                    inner.access());
        }
    }

    /**
     * 按「换上的是不是映射名」判定成员覆盖：方法名含 {@code method_}、字段名含 {@code field_} 才算换上。
     *
     * <p>判定是「名字有没有被换掉」，不是「名字长什么样」：{@code method_} 这种前缀只在 intermediary 里成立，
     * 拿它判 mojmap 会得出「0% 映射」的假数（mojmap 名是 {@code render} 这类普通词）。名字没变即映射表没给名字——
     * 这个词在官方 intermediary jar 里同样是单字母，所以「没换」本身不是缺陷，只是必须可见。
     */
    private static MemberCoverage memberCoverage(Map<String, SourceClass> sources, HostNameMappings naming) {
        int mapped = 0;
        int total = 0;
        List<String> zero = new ArrayList<>();
        for (SourceClass sourceClass : sources.values()) {
            if (sourceClass.declaredInterface() && sourceClass.methods().isEmpty()
                    && sourceClass.fields().isEmpty()) {
                continue;
            }
            boolean ownerMapped = !naming.classNameOrSame(sourceClass.name()).equals(sourceClass.name());
            int classMapped = 0;
            for (SourceMember method : sourceClass.methods()) {
                String text = method.text();
                int paren = text.indexOf('(');
                String source = text.substring(0, paren);
                String name = naming.methodName(sourceClass.name(), source, text.substring(paren));
                total++;
                if (!name.equals(source)) {
                    classMapped++;
                }
            }
            for (SourceMember field : sourceClass.fields()) {
                String text = field.text();
                int colon = text.indexOf(':');
                String source = text.substring(0, colon);
                String name = naming.fieldName(sourceClass.name(), source, text.substring(colon + 1));
                total++;
                if (!name.equals(source)) {
                    classMapped++;
                }
            }
            mapped += classMapped;
            if (classMapped == 0 && ownerMapped) {
                zero.add(naming.classNameOrSame(sourceClass.name()).replace('/', '.'));
            }
        }
        Collections.sort(zero);
        return new MemberCoverage(mapped, total, zero);
    }

    /**
     * 数一份产物里有多少个方法带 {@code Code} 属性——按<b>字节</b>数，不看生成器怎么想。
     *
     * <p>这是 {@code index.kind} 的唯一来源：一条 {@code Code} 都没有才是骨架。将来真出全量索引时，
     * 这里会自己数出非零值，{@code index.kind} 随之变成 {@code FULL}，不需要另改一行判断。
     */
    /** 产物条目里的 {@code .class} 字节，按条目名升序，供"数方法体"这类按字节的自证使用。 */
    private static List<byte[]> classOnly(Map<String, byte[]> entries) {
        List<byte[]> classes = new ArrayList<>();
        for (Map.Entry<String, byte[]> entry : entries.entrySet()) {
            if (entry.getKey().endsWith(CLASS_SUFFIX)) {
                classes.add(entry.getValue());
            }
        }
        return classes;
    }

    /**
     * 源类在**本产物命名空间**里应该出现的成员键：方法 {@code name+descriptor}、字段 {@code name:descriptor}。
     *
     * <p>与 {@code emit()} 用的是同一套换算（同一个 {@link HostNameMappings}），否则比出来的是两套名字：
     * 源侧 {@code a(Lacq;)V}、产物侧 {@code method_40266(Lnet/minecraft/class_6862;)Ljava/util/Optional;}，
     * 直接比集合会把每一条都算成「缺」。
     */
    private static Set<String> expectedMemberKeys(HostNameMappings naming, SourceClass sourceClass) {
        Set<String> keys = new TreeSet<>();
        for (SourceMember method : sourceClass.methods()) {
            String text = method.text();
            int paren = text.indexOf('(');
            keys.add(naming.methodName(sourceClass.name(), text.substring(0, paren), text.substring(paren))
                    + naming.remapDescriptor(text.substring(paren)));
        }
        for (SourceMember field : sourceClass.fields()) {
            String text = field.text();
            int colon = text.indexOf(':');
            keys.add(naming.fieldName(sourceClass.name(), text.substring(0, colon), text.substring(colon + 1))
                    + ":" + naming.remapDescriptor(text.substring(colon + 1)));
        }
        return keys;
    }

    /**
     * 产物字节里每个类声明的成员键（方法 {@code name+descriptor}、字段 {@code name:descriptor}），按内部类名索引。
     *
     * <p>为什么是集合而不是条数：条数相等可以掩盖「丢一条、补一条」，而成员查询按「名字 + 描述符」定位，
     * 丢的那条正好会被读成「模组声明不存在」。
     */
    private static Map<String, Set<String>> memberKeys(Map<String, byte[]> entries) {
        Map<String, Set<String>> keys = new TreeMap<>();
        for (Map.Entry<String, byte[]> entry : entries.entrySet()) {
            if (!entry.getKey().endsWith(CLASS_SUFFIX)) {
                continue;
            }
            Set<String> members = new TreeSet<>();
            new ClassReader(entry.getValue()).accept(
                    new ClassVisitor(Opcodes.ASM9) {
                        @Override
                        public MethodVisitor visitMethod(
                                int access, String name, String descriptor, String signature, String[] exceptions) {
                            members.add(name + descriptor);
                            return null;
                        }

                        @Override
                        public FieldVisitor visitField(
                                int access, String name, String descriptor, String signature, Object value) {
                            members.add(name + ":" + descriptor);
                            return null;
                        }
                    },
                    ClassReader.SKIP_CODE | ClassReader.SKIP_DEBUG | ClassReader.SKIP_FRAMES);
            keys.put(entry.getKey().substring(0, entry.getKey().length() - CLASS_SUFFIX.length()), members);
        }
        return keys;
    }

    /**
     * 产物里带 {@code ACC_SYNTHETIC} 的方法数（lambda 体、bridge、编译器生成体）。
     *
     * <p>从**落盘前**的条目字节里数，与 {@code source.shim.classes} 同一口径：这一格是「我们有没有
     * 把合成成员带出来」的唯一凭据。合成成员被静默滤掉时，索引看起来仍然完好——只是那一类注入
     * 永远解析不到，而拒绝理由会指向模组。
     */
    private static int syntheticMembers(Iterable<byte[]> classes) {
        int[] total = new int[1];
        for (byte[] bytes : classes) {
            new ClassReader(bytes).accept(
                    new ClassVisitor(Opcodes.ASM9) {
                        @Override
                        public MethodVisitor visitMethod(
                                int access, String name, String descriptor, String signature, String[] exceptions) {
                            if ((access & Opcodes.ACC_SYNTHETIC) != 0) {
                                total[0]++;
                            }
                            return null;
                        }
                    },
                    ClassReader.SKIP_CODE | ClassReader.SKIP_DEBUG | ClassReader.SKIP_FRAMES);
        }
        return total[0];
    }

    private static int methodsWithCode(Iterable<byte[]> classes) {        int[] count = new int[1];
        for (byte[] bytes : classes) {
            // 列表来自我们自己的条目表，元素不可能是 null；真为 null 就是建表时漏了值，
            // 跳过它会把「这个类没有 Code」写成事实——那是把缺陷记成结论。
            java.util.Objects.requireNonNull(bytes, "类字节列表里不允许出现 null：静默跳过会把缺陷算成「没有方法体」");
            new ClassReader(bytes).accept(new ClassVisitor(Opcodes.ASM9) {
                @Override
                public MethodVisitor visitMethod(int access, String name, String descriptor, String signature,
                        String[] exceptions) {
                    return new MethodVisitor(Opcodes.ASM9) {
                        @Override
                        public void visitCode() {
                            count[0]++;
                        }
                    };
                }
            }, ClassReader.SKIP_DEBUG | ClassReader.SKIP_FRAMES);
        }
        return count[0];
    }

    /**
     * 同一套数法，但读的是<b>落盘文件</b>：这是消费方看到的那份字节，不是我们手里的那份。
     *
     * <p>包内可见，是为了让反向对照能走<b>同一份代码</b>：拿一份真带方法体的 jar 数出非零，
     * 才能证明 {@code index.kind=SKELETON} 不是「这个数法永远返回 0」。
     */
    static int methodsWithCodeInJar(Path jar) throws IOException {
        List<byte[]> classes = new ArrayList<>();
        try (ZipFile zip = new ZipFile(jar.toFile())) {
            Enumeration<? extends ZipEntry> items = zip.entries();
            while (items.hasMoreElements()) {
                ZipEntry entry = items.nextElement();
                if (!entry.isDirectory() && entry.getName().endsWith(CLASS_SUFFIX)) {
                    try (InputStream stream = zip.getInputStream(entry)) {
                        classes.add(stream.readAllBytes());
                    }
                }
            }
        }
        return methodsWithCode(classes);
    }

    /** 同一套数法，但读的是落盘文件：合成成员到底有没有进产物，以读者拿到的那份字节为准。 */
    static int syntheticMembersInJar(Path jar) throws IOException {
        List<byte[]> classes = new ArrayList<>();
        try (ZipFile zip = new ZipFile(jar.toFile())) {
            Enumeration<? extends ZipEntry> items = zip.entries();
            while (items.hasMoreElements()) {
                ZipEntry entry = items.nextElement();
                if (!entry.isDirectory() && entry.getName().endsWith(CLASS_SUFFIX)) {
                    try (InputStream stream = zip.getInputStream(entry)) {
                        classes.add(stream.readAllBytes());
                    }
                }
            }
        }
        return syntheticMembers(classes);
    }

    /**
     * 逐包记录：{@code rows} 是 {@code 包<TAB>源 类数<TAB>产物 类数}，{@code gaps} 是「缺的包 → 缺的类」。
     *
     * <p>两侧的口径写在名字里，免得再被拿错：<b>源侧</b>是「源类名按本次命名空间对照投影之后落在哪个包」，
     * <b>产物侧</b>是产物条目路径所在的包。用投影后的名字记录，是因为拿 {@code ehk} 这种混淆名跟
     * {@code net/minecraft/class_1011} 比包名，永远比不出任何有意义的东西：两边本来就是两套名字。
     */
    record PackageLedger(List<String> rows, Map<String, List<String>> gaps) {

        PackageLedger {
            rows = List.copyOf(rows);
            gaps = Collections.unmodifiableMap(gaps);
        }

        byte[] tsv() {
            StringBuilder text = new StringBuilder();
            text.append("# 逐包类数：包\t源 jar 类数\t产物类数（源侧按投影后的包计，产物侧按条目路径计）\n");
            for (String row : rows) {
                text.append(row).append('\n');
            }
            return text.toString().getBytes(StandardCharsets.UTF_8);
        }

        /** 差额的人话版本：哪个包、源几类、产物几类、少了哪几个类名（每包最多列 20 个，其余写条数）。 */
        String describeGap() {
            int missing = gaps.values().stream().mapToInt(List::size).sum();
            StringBuilder text = new StringBuilder(COVERAGE_GAP_CODE)
                    .append(": 索引产物比源 jar 少收 ")
                    .append(missing)
                    .append(" 个类，")
                    .append(gaps.size())
                    .append(" 个包的类数少于源 jar。逐包差额（源 / 产物）与缺类清单 = [");
            boolean first = true;
            for (Map.Entry<String, List<String>> gap : gaps.entrySet()) {
                String row = rowOf(gap.getKey());
                if (!first) {
                    text.append("; ");
                }
                first = false;
                text.append(gap.getKey()).append(' ').append(row);
                List<String> names = gap.getValue();
                if (!names.isEmpty()) {
                    List<String> shown = names.subList(0, Math.min(20, names.size()));
                    text.append(" 缺: ").append(String.join(", ", shown));
                    if (names.size() > shown.size()) {
                        text.append(" 其余 ").append(names.size() - shown.size()).append(" 条略");
                    }
                }
            }
            return text.append(']').toString();
        }

        /** 该包在记录表里的原文一行；表里没有这个包时写出「表里没有」，不编一个数。 */
        private String rowOf(String pkg) {
            for (String row : rows) {
                if (row.startsWith(pkg + "\t")) {
                    String[] cells = row.split("\t", -1);
                    return cells[1] + " / " + cells[2];
                }
            }
            return "表里没有这一行";
        }
    }

    /**
     * 算逐包记录，并在任何一包少于源 jar 时把它记成差额。
     *
     * <p>差额有两种来源，必须分开看：<b>逐类</b>缺（源类投影后的条目名不在产物里）能点名到类；
     * 只有<b>包计数</b>不足（丢了一个又补了一个同类）点不出名字，但也要把包列出来——它的存在说明
     * 产物里混进了不属于本次源的东西，或者某一步把条目换成了别的类。
     */
    static PackageLedger packageLedger(
            Map<String, SourceClass> sources, HostNameMappings naming, Set<String> productEntries) {
        Map<String, Integer> sourceCounts = new TreeMap<>();
        Map<String, List<String>> gaps = new TreeMap<>();
        for (SourceClass sourceClass : sources.values()) {
            String mapped = naming.classNameOrSame(sourceClass.name());
            sourceCounts.merge(packageOf(mapped), 1, Integer::sum);
            if (!productEntries.contains(mapped + CLASS_SUFFIX)) {
                gaps.computeIfAbsent(packageOf(mapped), key -> new ArrayList<>())
                        .add(sourceClass.name() + " -> " + mapped);
            }
        }
        Map<String, Integer> productCounts = new TreeMap<>();
        for (String entryName : productEntries) {
            if (entryName.endsWith(CLASS_SUFFIX)) {
                productCounts.merge(
                        packageOf(entryName.substring(0, entryName.length() - CLASS_SUFFIX.length())), 1, Integer::sum);
            }
        }
        Set<String> packages = new TreeSet<>(sourceCounts.keySet());
        packages.addAll(productCounts.keySet());
        List<String> rows = new ArrayList<>();
        for (String pkg : packages) {
            int fromSource = sourceCounts.getOrDefault(pkg, 0);
            int inProduct = productCounts.getOrDefault(pkg, 0);
            rows.add(pkg + "\t" + fromSource + "\t" + inProduct);
            if (inProduct < fromSource) {
                gaps.computeIfAbsent(pkg, key -> new ArrayList<>());
            }
        }
        return new PackageLedger(rows, gaps);
    }

    /**
     * 产物对源 jar 的覆盖，两栏：<b>逐类在场 + 逐包不少于源</b>（{@link #COVERAGE_GAP_CODE}），
     * 以及<b>每个类的成员条数不少于源</b>（{@link #MEMBER_GAP_CODE}）。
     *
     * <p>为什么产品里必须有这道闸门：索引少收一个类、或收了个只剩名字的空壳类，下游看到的是
     * 「模组请求的类/成员不存在」，而那句话会被记到模组头上——本仓库为这个形态付过代价。此前没有任何一步把
     * 「源 jar 有几个类、几个成员，产物有几个」对起来，于是「收漏了」与「源里本来就没有」在产物里长得一模一样。
     *
     * <p>两栏分开的理由：只做类级时，一个成员表全空的类会安静通过（类在、名字对，就是没有成员）；
     * 只做成员级时，类整个缺失只会反映成「这个名字查不到」，点不出是哪个源类没进来。
     *
     * @param sourceJar  源 jar（客户端 jar，或客户端 jar 与库合并后的合成源）
     * @param productJar 索引产物；读的是落盘文件，不是生成器手里那份
     * @throws IllegalStateException 带 {@link #COVERAGE_GAP_CODE} 或 {@link #MEMBER_GAP_CODE}
     */
    public static void verifyCoverage(Path sourceJar, Path productJar, HostNameMappings naming) throws IOException {
        Objects.requireNonNull(naming, "命名空间对照不得为空");
        SourceScan scan = scanSource(requireFile(sourceJar, "sourceJar"));
        verifyCoverage(scan.classes(), naming, productMemberKeys(requireFile(productJar, "productJar")));
    }

    private static void verifyCoverage(
            Map<String, SourceClass> sources, HostNameMappings naming, Map<String, Set<String>> product) {
        Set<String> productEntries = new TreeSet<>();
        product.keySet().forEach(name -> productEntries.add(name + CLASS_SUFFIX));
        PackageLedger ledger = packageLedger(sources, naming, productEntries);
        if (!ledger.gaps().isEmpty()) {
            for (String row : ledger.rows()) {
                System.out.println("coverage.package=" + row.replace('\t', ' '));
            }
            throw new IllegalStateException(ledger.describeGap());
        }
        // 成员这一栏的判据是**包含**：源每一条成员（映射到本产物命名空间后）都要在产物里找得到，少一条才红。
        // 产物多出来的那部分单列成 extra 并打印——overlay 增补、桥接、合成体都是正常现象，
        // 把它当失败会让任何合法增补都红，而红的时候读起来像「索引缺成员」，比假绿更难查。
        Map<String, List<String>> memberGaps = new TreeMap<>();
        Map<String, Integer> extraByPackage = new TreeMap<>();
        long sourceMembers = 0;
        long extraMembers = 0;
        for (SourceClass sourceClass : sources.values()) {
            String mapped = naming.classNameOrSame(sourceClass.name());
            Set<String> expected = expectedMemberKeys(naming, sourceClass);
            Set<String> emitted = product.getOrDefault(mapped, Set.of());
            sourceMembers += expected.size();
            for (String key : expected) {
                if (!emitted.contains(key)) {
                    memberGaps
                            .computeIfAbsent(packageOf(mapped), packageName -> new ArrayList<>())
                            .add(mapped + "#" + key);
                }
            }
            for (String key : emitted) {
                if (!expected.contains(key)) {
                    extraMembers++;
                    extraByPackage.merge(packageOf(mapped), 1, Integer::sum);
                }
            }
        }
        if (extraMembers > 0) {
            System.out.println("members.extra.from.source=" + extraMembers + " by.package=" + extraByPackage);
        }
        if (!memberGaps.isEmpty()) {
            throw new IllegalStateException(describeMemberGap(memberGaps, sourceMembers, extraMembers));
        }
    }

    /** 成员差额的人话版本：哪个包、哪个类、源几条 / 产物几条（每包最多列 20 条，其余写数量）。 */
    private static String describeMemberGap(
            Map<String, List<String>> gaps, long sourceMembers, long extraMembers) {
        int missing = gaps.values().stream().mapToInt(List::size).sum();
        StringBuilder text = new StringBuilder(MEMBER_GAP_CODE)
                .append(": 产物里有 ")
                .append(missing)
                .append(" 条源成员找不到（源成员 ")
                .append(sourceMembers)
                .append(" 条；产物多出来的 ")
                .append(extraMembers)
                .append(" 条不计入失败）。逐包差额 = [");
        boolean first = true;
        for (Map.Entry<String, List<String>> gap : gaps.entrySet()) {
            if (!first) {
                text.append("; ");
            }
            first = false;
            text.append(gap.getKey()).append(' ');
            List<String> names = gap.getValue();
            List<String> shown = names.subList(0, Math.min(20, names.size()));
            text.append(String.join(", ", shown));
            if (names.size() > shown.size()) {
                text.append(" 其余 ").append(names.size() - shown.size()).append(" 条略");
            }
        }
        return text.append(']').toString();
    }

    /** 一个 jar 的条目名（不含目录条目）：产物侧的包计数只读这个，不解析字节。 */
    /**
     * 产物里每个类声明的方法与字段条数：读的是落盘字节，不解析我们自己的模型。
     *
     * <p>只给条目名不够：「类在」与「类里还有成员」是两件事，而后者才决定下游能不能按名字找到成员。
     */
    /**
     * 产物里每个类的成员键集合（方法 {@code name+descriptor}、字段 {@code name:descriptor}）：读落盘字节。
     */
    private static Map<String, Set<String>> productMemberKeys(Path jar) throws IOException {
        Map<String, byte[]> classes = new TreeMap<>();
        try (ZipFile zip = new ZipFile(jar.toFile())) {
            for (ZipEntry entry : Collections.list(zip.entries())) {
                String name = entry.getName();
                if (entry.isDirectory() || !name.endsWith(CLASS_SUFFIX) || name.startsWith(JAR_METADATA_PREFIX)) {
                    continue;
                }
                try (InputStream input = zip.getInputStream(entry)) {
                    classes.put(name, input.readAllBytes());
                }
            }
        }
        return memberKeys(classes);
    }

    /** 内部名所在包；默认包（没有 {@code /}）单独一档，免得被并进空串后消失。 */
    private static String packageOf(String internalName) {
        int slash = internalName.lastIndexOf('/');
        return slash < 0 ? "(default)" : internalName.substring(0, slash);
    }

    private static String sha256Of(byte[] bytes) {
        try {
            return HexFormat.of().formatHex(MessageDigest.getInstance("SHA-256").digest(bytes));
        } catch (NoSuchAlgorithmException unsupported) {
            throw new IllegalStateException("JVM 必须提供 SHA-256", unsupported);
        }
    }

    private static byte[] provenance(
            Path clientJar,
            List<Path> overlays,
            int extraClasses,
            int dataPackageClasses,
            int mergedMembersAdded,
            int mergedAccessChanged,
            int mergeUnresolved,
            int extraSkipped,
            int extraRejected,
            int extraIdentitySkips,
            Map<String, Integer> rejectReasons,
            List<String> rejectedNames,
            int dualKeyClasses,
            List<String> identityNames,
            int srgUnresolved,
            boolean overlayOfficial,
            int aliasRows,
            boolean aliasTableSupplied,
            NameIndexRows nameIndex,
            int yarnAliasRows,
            String yarnAliasSha,

            Map<String, SourceClass> sources,
            HostNameMappings naming,
            MemberCoverage members,
            int methodsWithCode)
            throws IOException {
        StringBuilder text = new StringBuilder();
        text.append("# 宿主类结构索引投影：只含类名、父类、声明方法/字段 name+descriptor，不是可运行宿主 jar\n");
        text.append("format=unimute-host-index/2\n");
        // 这份 jar 是什么形态，由产物自身回答：`SKELETON` = 只有签名与成员表、方法体一个字节都没有，
        // 拿它当「可改写字节」必然造出无 Code 的类。`index.methods.with.code` 是数出来的实测值，
        // 两者由同一个数推出，不许各写一份。
        text.append("index.kind=").append(methodsWithCode == 0 ? "SKELETON" : "FULL").append('\n');
        text.append("index.methods.with.code=").append(methodsWithCode).append('\n');
        text.append("source.jar=").append(clientJar.getFileName()).append('\n');
        text.append("source.jar.sha256=").append(sha256(clientJar)).append('\n');
        // 来源维度（字节是哪一版）：与生成器指纹一起才是「能不能当基准」的完整凭据。
        // 值取自版本号的唯一来源，不在这里另写一个字面量。
        text.append(SOURCE_MINECRAFT_VERSION).append('=')
                .append(dev.unimute.versions.Versions.minecraft()).append('\n');
        text.append("source.classes=").append(sources.size()).append('\n');
        // datagen：原版客户端 jar 里这个前缀**只有 Main.class**（PackOutput / PathProvider 那些
        // 只存在于 dev / Forge patched 环境）。所以「索引缺 data 包」不是我们的缺口，
        // 是上游就没有——datagen 世代器本期不支持（主导者裁定）。
        text.append("source.namespace.data.package.classes=").append(dataPackageClasses)
                .append(dataPackageClasses <= 1
                        ? "（原版客户端 jar 里 net/minecraft/data/** 只有 Main.class：datagen 世代器本期不支持，不是索引缺口）"
                        : "（原版客户端 jar 里确有 data 包，datagen 是否支持另行裁定）")
                .append('\n');
        // 接口在 class 文件里的 super_class 就是 java/lang/Object，字段表通常为空。这两个数写在这里，
        // 读的人一眼就能分清「这批类本来就没有父类与字段（接口）」和「我们写漏了父类与字段」。
        // overlay：运行时存在、客户端 jar 里没有的类。每个 jar 写名字与 sha，总数与跳过数分开写——
        // 「补进来几个」与「因为已有所以没补几个」是两件事，合成一个数就分不清覆盖是否完整。
        text.append("source.extra.jars=").append(overlays.size()).append('\n');
        text.append("source.extra.classes.added=").append(extraClasses).append('\n');
        text.append("source.extra.members.added=").append(mergedMembersAdded).append('\n');
        text.append("source.extra.members.access.changed=").append(mergedAccessChanged).append('\n');
        text.append("source.extra.members.unresolved=").append(mergeUnresolved).append('\n');
        text.append("source.extra.classes.skipped.duplicate=").append(extraSkipped).append('\n');
        text.append("type.alias.yarn.rows=")
                .append(yarnAliasRows == 0 ? "none" : Integer.toString(yarnAliasRows))
                .append('\n');
        text.append("type.alias.yarn.table.sha256=").append(yarnAliasSha).append('\n');
        text.append("type.alias.rows=").append(aliasTableSupplied ? Integer.toString(aliasRows) : "none").append('\n');
        // 名字表：0 行与「没生成」是两个值。生成过但 0 行说明这份源数据里所有类都只有一个名字，
        // 那是事实；没生成说明这次根本没给它映射源，是另一件事。
        text.append("name.index.rows=")
                .append(nameIndex.built() ? Integer.toString(nameIndex.rows().size()) : "none")
                .append('\n');
        text.append("name.index.shadowed=").append(nameIndex.shadowed()).append('\n');
        // 一份产物只许一套命名空间：overlay 一律翻到本产物的命名空间，翻不过去的逐条拒绝并计数。
        // 这里写的是**产物里实际用的**那一套，不是 overlay 源文件长什么样。
        text.append("source.extra.namespace=mapped-to-").append(naming.namespace()).append('\n');
        text.append("source.extra.classes.rejected.namespace=").append(extraRejected).append('\n');
        text.append("source.extra.classes.skipped.identity=").append(extraIdentitySkips).append('\n');
        // 混命名空间的可测定义：产物里某个 net/minecraft/** 条目按表查出的目标名**与它不同**、**且也在产物里**
        // ——那就是同一个类的两个键。计数必须为 0；「class_ 与非 class_ 各自计数」只是代理指标，
        // 它会在两边同名的未混淆类（Main 这类）上造假。
        text.append("namespace.aliases=").append(dualKeyClasses).append('\n');
        text.append("namespace.identity.names=")
                .append(identityNames.isEmpty() ? "none" : String.join(",", identityNames))
                .append('\n');
        text.append("source.extra.rejected.names=")
                .append(rejectedNames.isEmpty() ? "none" : String.join(",", rejectedNames))
                .append('\n');
        text.append("source.extra.rejected.reasons=")
                .append(extraRejected == 0 ? "none" : rejectReasons.toString())
                .append('\n');
        text.append("source.extra.members.srg.unresolved=").append(srgUnresolved).append('\n');
        for (int index = 0; index < overlays.size(); index++) {
            Path overlay = overlays.get(index);
            text.append("source.extra.jar.").append(index).append('=')
                    .append(overlay.getFileName())
                    .append(" sha256=")
                    .append(sha256(overlay))
                    .append('\n');
        }
        text.append("source.interfaces=")
                .append(sources.values().stream().filter(SourceClass::declaredInterface).count())
                .append('\n');
        text.append("source.classes.with.fields=")
                .append(sources.values().stream()
                        .filter(sourceClass -> !sourceClass.declaredInterface() && !sourceClass.fields().isEmpty())
                        .count())
                .append('\n');
        text.append("generator=").append(GENERATOR).append('\n');
        text.append("generator.class.sha256=").append(generatorFingerprint()).append('\n');
        // 指纹盖了几个类：只给指纹值时，读的人没法分辨「它盖了整个生成器」与「它只盖了构建器自己」——
        // 后者正是过期索引能冒充基准的口子。旧产物没有这一行，读出来就是「不知道覆盖多少」。
        text.append("generator.classes=").append(generatorComponents().size()).append('\n');
        text.append("namespace=").append(naming.namespace()).append('\n');
        text.append("namespace.mapped.classes=").append(naming.classCount()).append('\n');
        text.append("mapped.member.ratio=").append(String.format(java.util.Locale.ROOT, "%.4f", members.ratio()))
                .append('\n');
        text.append("mapped.members=").append(members.mapped()).append('\n');
        text.append("total.members=").append(members.total()).append('\n');
        text.append("classes.with.zero.mapped.members=")
                .append(members.zeroMappedClasses().size())
                .append('\n');
        text.append("namespace.mapped.methods=").append(naming.methodCount()).append('\n');
        text.append("namespace.mapped.fields=").append(naming.fieldCount()).append('\n');
        return text.toString().getBytes(StandardCharsets.UTF_8);
    }

    /**
     * 生成器指纹覆盖的那个包：{@code preflight/host} 下的**全部**类。
     *
     * <p><b>为什么是整个包，而不是「我数出来的那几个参与生成的类」</b>：判据（映射怎么落、投影保留哪些事实）
     * 不是只写在 {@link HostIndexJarBuilder} 里——成员名投影在 {@link HostMemberProjection}、类事实读取在
     * {@link HostClassIndex}、映射表解析在 {@link HostNameMappings}。只哈希构建器自己那一个 class 时，
     * **改了映射或投影判据、指纹一动不动**，旧索引继续判 {@code provenance=present}，于是「这一版本来就没有这个成员」
     * 被集体读成结论、指向模组。手写一份「参与生成的类」名单是同一个病：名单漏掉哪一类，指纹就在那一处失明。
     * 覆盖整包是拿「偶尔多要一次重建」换「不会漏」，而这个方向上的代价是不对称的：多覆盖只浪费一次生成，
     * 少覆盖会让过期索引冒充基准。
     *
     * <p>覆盖范围刻意取自<b>本类所在的产物</b>（class 目录或 jar），不取 classpath 上所有同名包：
     * 测试类的包名与这里相同，按 classpath 枚举会把测试类也算进指纹，于是「改一条测试」就让所有索引变成过期。
     */
    public static final String GENERATOR_PACKAGE = "dev/unimute/preflight/host/";

    private static volatile Map<String, String> generatorComponentCache;
    private static volatile String generatorFingerprintCache;

    /**
     * 生成器指纹覆盖的每一个类：{@code 类文件相对名 → 规范化字节的 sha256}，按名字升序。
     *
     * <p>单独暴露这一层，是为了让「指纹到底盖住了什么」可被读出来而不是靠信：指纹本身只是下面这份表的一行汇总，
     * 判不出它盖了几个类、盖的是哪些。{@link #generatorFingerprint()} 直接由这张表算出（同一个 JVM 内结果稳定）。
     */
    public static Map<String, String> generatorComponents() throws IOException {
        Map<String, String> cached = generatorComponentCache;
        if (cached == null) {
            synchronized (HostIndexJarBuilder.class) {
                cached = generatorComponentCache;
                if (cached == null) {
                    cached = Collections.unmodifiableMap(new TreeMap<>(readGeneratorComponents()));
                    generatorComponentCache = cached;
                }
            }
        }
        return cached;
    }

    /**
     * 生成器自己的指纹：{@link #GENERATOR_PACKAGE} 下**全部**类的规范化 sha256 汇总。
     *
     * <p>只写 {@code source.jar.sha256} 时，产物只能自证「从哪份客户端 jar 来」，不能自证「由哪一版生成器产出」——
     * 生成器改过却拿到旧产物时，这条不一致根本不会出现，于是大家继续拿过期索引当基准。
     *
     * <p><b>为什么不是 class 字节的原样 sha256</b>：同一个源文件，`javac -g` 与 `javac -parameters` 编出来的
     * class 字节不同（实测同一份 `HostIndexJarBuilder` 两种 flags 分别是 {@code 8541cadc…} 与 {@code 7ae8881a…}）。
     * 指纹若是原样字节，**同一棵树在不同编译参数下会互相判成「过期索引」**——UNIM-70 与 UNIM-39 撞的
     * {@code HOST_INDEX_PROVENANCE_MISMATCH} 就是这个：不是索引陈旧，是比较的那把尺子随编译器变。
     *
     * <p>所以先规范化再取指纹：丢掉只影响调试的属性（SourceFile、行号、局部变量表、MethodParameters），
     * 保留语义面（类名/父类/接口/成员签名/注解/指令）。两边用同一份源编出来的规范化字节相同，
     * 只有代码真的改了才会变。指纹读不到就抛，不写一行「未知」蒙过去。
     */
    public static String generatorFingerprint() throws IOException {
        String cached = generatorFingerprintCache;
        if (cached == null) {
            StringBuilder text = new StringBuilder();
            for (Map.Entry<String, String> component : generatorComponents().entrySet()) {
                text.append(component.getKey()).append(' ').append(component.getValue()).append('\n');
            }
            cached = sha256Hex(text.toString().getBytes(StandardCharsets.UTF_8));
            generatorFingerprintCache = cached;
        }
        return cached;
    }

    /** 本类所在产物里、{@link #GENERATOR_PACKAGE} 下的全部 class：只认「和自己同一个产物」，不认 classpath 上的同名包。 */
    private static Map<String, String> readGeneratorComponents() throws IOException {
        java.net.URL self = HostIndexJarBuilder.class.getResource("HostIndexJarBuilder.class");
        if (self == null) {
            throw new IllegalStateException("读不到生成器自身的 class 位置，产物无法自证由哪一版产出: " + GENERATOR);
        }
        Map<String, String> digests = new TreeMap<>();
        if ("file".equals(self.getProtocol())) {
            Path packageDirectory = Path.of(uriOf(self)).getParent();
            if (packageDirectory == null) {
                throw new IllegalStateException("生成器的 class 目录算不出来: " + self);
            }
            try (java.util.stream.Stream<Path> files = Files.walk(packageDirectory)) {
                for (Path file : files.filter(Files::isRegularFile).sorted().toList()) {
                    String name = file.getFileName().toString();
                    if (!name.endsWith(CLASS_SUFFIX) || name.equals("module-info.class")) {
                        continue;
                    }
                    String relative = packageDirectory
                            .relativize(file)
                            .toString()
                            .replace(java.io.File.separatorChar, '/');
                    digests.put(relative, sha256Hex(normalizedClassBytes(Files.readAllBytes(file))));
                }
            }
        } else if ("jar".equals(self.getProtocol())) {
            java.net.JarURLConnection connection = (java.net.JarURLConnection) self.openConnection();
            // 关掉缓存：loader 若拿一份已经换了内容的 jar 复用旧句柄，指纹会答成上一次那一版。
            connection.setUseCaches(false);
            String entry = connection.getJarEntry().getName();
            String prefix = entry.substring(0, entry.lastIndexOf('/') + 1);
            if (!GENERATOR_PACKAGE.equals(prefix)) {
                throw new IllegalStateException("生成器不在 " + GENERATOR_PACKAGE + " 下（读到 " + entry
                        + "），指纹的覆盖范围算不出来");
            }
            try (java.util.jar.JarFile jar = connection.getJarFile()) {
                for (java.util.jar.JarEntry each : Collections.list(jar.entries())) {
                    String name = each.getName();
                    if (each.isDirectory() || !name.startsWith(prefix) || !name.endsWith(CLASS_SUFFIX)
                            || name.endsWith("module-info.class")) {
                        continue;
                    }
                    byte[] bytes;
                    try (InputStream raw = jar.getInputStream(each)) {
                        bytes = raw.readAllBytes();
                    }
                    digests.put(name.substring(prefix.length()), sha256Hex(normalizedClassBytes(bytes)));
                }
            }
        } else {
            throw new IllegalStateException("生成器的 class 位置协议不认识（" + self.getProtocol()
                    + "）：枚举不出覆盖范围就不许给一个「看起来像指纹」的值，产物无法自证由哪一版产出: " + self);
        }
        if (digests.isEmpty() || !digests.containsKey("HostIndexJarBuilder.class")) {
            throw new IllegalStateException("生成器指纹一个类都没盖上（" + digests.size() + " 个）：覆盖范围算错时"
                    + "不许退回「只哈希一个类」，那正是过期索引能冒充基准的入口");
        }
        return digests;
    }

    private static java.net.URI uriOf(java.net.URL url) {
        try {
            return url.toURI();
        } catch (java.net.URISyntaxException malformed) {
            throw new IllegalStateException("生成器的 class 位置不是合法 URI，指纹算不出来: " + url, malformed);
        }
    }

    private static String sha256Hex(byte[] bytes) {
        MessageDigest digest;
        try {
            digest = MessageDigest.getInstance("SHA-256");
        } catch (NoSuchAlgorithmException unsupported) {
            throw new IllegalStateException("JVM 必须提供 SHA-256", unsupported);
        }
        return HexFormat.of().formatHex(digest.digest(bytes));
    }

    /** 去掉调试面之后重新写一遍 class：编译参数变了，规范化字节不变。 */
    private static byte[] normalizedClassBytes(byte[] original) {
        org.objectweb.asm.ClassReader reader = new org.objectweb.asm.ClassReader(original);
        org.objectweb.asm.ClassWriter writer = new org.objectweb.asm.ClassWriter(0);
        reader.accept(new org.objectweb.asm.ClassVisitor(org.objectweb.asm.Opcodes.ASM9, writer) {
            @Override
            public void visitSource(String source, String debug) {
                // 源文件名与 SMAP 属于调试面：不进指纹。
            }

            @Override
            public org.objectweb.asm.MethodVisitor visitMethod(
                    int access, String name, String descriptor, String signature, String[] exceptions) {
                return new org.objectweb.asm.MethodVisitor(org.objectweb.asm.Opcodes.ASM9,
                        super.visitMethod(access, name, descriptor, signature, exceptions)) {
                    @Override
                    public void visitParameter(String parameterName, int parameterAccess) {
                        // -parameters 的产物：不进指纹。
                    }

                    @Override
                    public void visitLineNumber(int line, org.objectweb.asm.Label start) {
                        // 行号：不进指纹。
                    }

                    @Override
                    public void visitLocalVariable(
                            String localName, String localDescriptor, String localSignature,
                            org.objectweb.asm.Label start, org.objectweb.asm.Label end, int index) {
                        // 局部变量表：不进指纹。
                    }
                };
            }
        }, 0);
        return writer.toByteArray();
    }

    private static void writeJar(Path target, Map<String, byte[]> entries) throws IOException {
        Path temporary = target.resolveSibling(target.getFileName() + ".tmp");
        try (OutputStream raw = Files.newOutputStream(temporary);
                ZipOutputStream zip = new ZipOutputStream(raw)) {
            for (Map.Entry<String, byte[]> entry : entries.entrySet()) {
                ZipEntry zipEntry = new ZipEntry(entry.getKey());
                zipEntry.setTimeLocal(FIXED_ENTRY_TIME);
                zip.putNextEntry(zipEntry);
                zip.write(entry.getValue());
                zip.closeEntry();
            }
        }
        Files.move(temporary, target, StandardCopyOption.REPLACE_EXISTING);
    }

    private static Path requireFile(Path path, String field) {
        Objects.requireNonNull(path, "路径不得为空: " + field);
        Path absolute = path.toAbsolutePath().normalize();
        if (!Files.isRegularFile(absolute)) {
            throw new IllegalArgumentException("文件不存在或不是普通文件: " + field + " = " + absolute);
        }
        return absolute;
    }

    private static Path requireDirectory(Path path, String field) {
        Objects.requireNonNull(path, "路径不得为空: " + field);
        Path absolute = path.toAbsolutePath().normalize();
        try {
            Files.createDirectories(absolute);
        } catch (IOException failure) {
            throw new IllegalStateException("无法创建目录 " + absolute, failure);
        }
        if (!Files.isDirectory(absolute)) {
            throw new IllegalArgumentException("不是目录: " + field + " = " + absolute);
        }
        return absolute;
    }

    private static String requireText(String value, String field) {
        if (value == null || value.isBlank()) {
            throw new IllegalArgumentException("字段不得为空: " + field);
        }
        return value;
    }

    private static Path requireTarget(Path path, String field) {
        Objects.requireNonNull(path, "路径不得为空: " + field);
        Path absolute = path.toAbsolutePath().normalize();
        Path parent = absolute.getParent();
        if (parent == null) {
            throw new IllegalArgumentException("产物路径缺少父目录: " + field + " = " + absolute);
        }
        try {
            Files.createDirectories(parent);
        } catch (IOException failure) {
            throw new IllegalStateException("无法创建产物目录 " + parent, failure);
        }
        return absolute;
    }

    private static final class ClassFactsReader extends ClassVisitor {

        private final List<SourceMember> methods = new ArrayList<>();
        private final List<SourceMember> fields = new ArrayList<>();
        private final List<String> interfaces = new ArrayList<>();
        private final List<InnerClassFacts> innerClasses = new ArrayList<>();
        private final List<String> nestMembers = new ArrayList<>();
        private String className;
        private String superName;
        private boolean declaredInterface;
        private int access;
        private String nestHost;
        private String enclosingOwner;
        private String enclosingMethod;
        private String enclosingDescriptor;

        ClassFactsReader() {
            super(Opcodes.ASM9);
        }

        @Override
        public void visit(
                int version, int access, String name, String signature, String superName, String[] interfaces) {
            this.className = name;
            this.superName = superName;
            this.declaredInterface = (access & Opcodes.ACC_INTERFACE) != 0;
            this.access = access;
            if (interfaces != null) {
                this.interfaces.addAll(List.of(interfaces));
            }
        }

        @Override
        public MethodVisitor visitMethod(
                int access, String name, String descriptor, String signature, String[] exceptions) {
            methods.add(new SourceMember(name + descriptor, access));
            return null;
        }

        @Override
        public void visitInnerClass(String name, String outerName, String innerName, int access) {
            innerClasses.add(new InnerClassFacts(name, outerName, innerName, access));
        }

        @Override
        public void visitNestHost(String nestHost) {
            this.nestHost = nestHost;
        }

        @Override
        public void visitNestMember(String nestMember) {
            nestMembers.add(nestMember);
        }

        @Override
        public void visitOuterClass(String owner, String name, String descriptor) {
            this.enclosingOwner = owner;
            this.enclosingMethod = name;
            this.enclosingDescriptor = descriptor;
        }

        NestedFacts nested() {
            return new NestedFacts(
                    List.copyOf(innerClasses),
                    nestHost,
                    List.copyOf(nestMembers),
                    enclosingOwner,
                    enclosingMethod,
                    enclosingDescriptor);
        }

        int access() {
            return access;
        }

        String className() {
            return className;
        }

        String superName() {
            return superName;
        }

        boolean isInterface() {
            return declaredInterface;
        }

        @Override
        public org.objectweb.asm.FieldVisitor visitField(
                int access, String name, String descriptor, String signature, Object value) {
            fields.add(new SourceMember(name + ":" + descriptor, access));
            return null;
        }

        List<SourceMember> methods() {
            return methods;
        }

        List<SourceMember> fields() {
            return fields;
        }

        List<String> interfaces() {
            return interfaces;
        }
    }

    /** 一个类文件的事实：父类、接口、字段与方法签名（与 {@link HostClassIndex} 的判据同一形态）。 */
    private static String factsOf(byte[] bytes) {
        org.objectweb.asm.ClassReader reader = new org.objectweb.asm.ClassReader(bytes);
        StringBuilder facts = new StringBuilder();
        facts.append(reader.getSuperName()).append('|');
        facts.append(String.join(",", reader.getInterfaces())).append('|');
        java.util.Set<String> members = new java.util.TreeSet<>();
        reader.accept(new org.objectweb.asm.ClassVisitor(org.objectweb.asm.Opcodes.ASM9) {
            @Override
            public org.objectweb.asm.FieldVisitor visitField(
                    int access, String name, String descriptor, String signature, Object value) {
                members.add("F " + name + descriptor);
                return null;
            }

            @Override
            public org.objectweb.asm.MethodVisitor visitMethod(
                    int access, String name, String descriptor, String signature, String[] exceptions) {
                members.add("M " + name + descriptor);
                return null;
            }
        }, org.objectweb.asm.ClassReader.SKIP_CODE);
        facts.append(String.join(";", members));
        return facts.toString();
    }
}
