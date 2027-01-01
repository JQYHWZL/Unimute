package dev.unimute.host;

import dev.unimute.preflight.host.HostNameMappings;
import dev.unimute.preflight.selector.YarnMemberTable;
import java.util.Collection;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Objects;
import java.util.Optional;
import java.util.Set;
import net.fabricmc.loader.api.MappingResolver;

/**
 * 上游 {@code fabric-loader 0.15.11} 的 {@code MappingResolver} 面，由**宿主已有映射表**作答。
 *
 * <h2>方向与语义（照上游源码，不凭印象）</h2>
 *
 * <p>依据 {@code fabric-loader-0.15.11-sources.jar} 的 {@code MappingResolver.java} 与
 * {@code MappingResolverImpl.java}：
 * <ul>
 *   <li>{@code mapClassName(namespace, className)} / {@code mapMethodName} / {@code mapFieldName}：
 *       入参在 {@code namespace} 那一侧，输出**运行期命名空间**那一侧；表里没有这一条就原样返回入参。
 *       类名是点分二进制名（{@code net.minecraft.class_5321} / {@code a.b.C$D}），带斜杠按上游抛
 *       {@link IllegalArgumentException}；</li>
 *   <li>{@code unmapClassName(targetNamespace, className)}：入参在运行期命名空间，输出
 *       {@code targetNamespace} 那一侧；没有对照原样返回；</li>
 *   <li>{@code getCurrentRuntimeNamespace()}：本次进程实际运行在哪套名字上；</li>
 *   <li>{@code getNamespaces()}：本解析器真的答得出来的命名空间全集。</li>
 * </ul>
 *
 * <h2>运行期命名空间是哪一个</h2>
 *
 * <p>{@code ModByteProjection.projectionTarget()}——宿主把原版类装载成哪个命名空间就答哪个：
 * 1.20.1 线是 {@code intermediary}（{@code IntermediaryNames} 把官方名改写成 intermediary 再
 * {@code defineClass}）；26.x 去混淆线是 {@code mojmap}。这里不写死「intermediary」也不猜。
 *
 * <h2>每个命名空间的数据来源（各自的表，不互相冒充）</h2>
 *
 * <ul>
 *   <li>运行期命名空间：恒等（照上游 {@code LazyMappingResolver} 的短路：同命名空间不读表）；</li>
 *   <li>{@code mojmap} / {@code srg} / 其它<b>装进来的表的源列</b>：{@code ModByteProjection} 本次启动
 *       实际装配的投影表（{@code InstalledTable} 带着源列命名空间）。宿主没有把
 *       {@code official} 列留在投影表里（只留了 {@code mojmap} 与 {@code srg} 两对），所以
 *       {@code official} 另由 {@link IntermediaryNames#load} 交来的
 *       {@code official → intermediary} 表作答（只有表头第一列字面是 {@code official} 时才登记）；</li>
 *   <li>{@code named}：上游 Fabric 的 {@code named} 是 Yarn 名，仓库与发行物里的
 *       {@code yarn-intermediary-*.tiny} 表头就是 {@code intermediary named}，运行期读者是
 *       {@link YarnMemberTable}（与选择器解析同一份表、同一条读口）。只在本宿主运行期是
 *       {@code intermediary} 且这张表真取得到时列出与作答；取不到就按「没有这一条」原样返回；</li>
 *   <li>其它任何命名空间（含空串）与未知名字：没有数据就没有映射，返回入参——与上游
 *       {@code MappingResolver} 的 javadoc「or {@code className} if no such mapping is present」一致；
 *       <b>绝不</b>把别的命名空间的名字硬套上来。</li>
 * </ul>
 *
 * <h2>为什么不自己读 tiny 文件</h2>
 *
 * <p>读法只有一处：装进来的表由 {@code ModByteProjection} 装配（{@code --mappings} 指定的那份 + 同套配套表），
 * 本类只按 {@code InstalledTable.sourceNamespace} 与哪张表对上号。重读文件会得到「解析器用一套、投影用另一套」
 * 的分叉，而名字错一格就是注入打在别的成员上。
 */
public final class HostMappingResolver implements MappingResolver {

    /** 宿主运行期命名空间（1.20.1 线）。 */
    static final String INTERMEDIARY = "intermediary";

    /** 上游 Fabric 的 {@code named}：Yarn 名（不是 mojmap，见类注释）。 */
    static final String NAMED = "named";

    /** 宿主装配的官方名（mojmap）列名：与 {@code ModByteProjection} 的 {@code MOJMAP} 同一个词。 */
    static final String MOJMAP = "mojmap";

    /** 宿主装配的 SRG 列名。 */
    static final String SRG = "srg";

    /** 上游 Fabric 的 {@code official}（obf）命名空间名。 */
    static final String OFFICIAL = "official";

    private static final HostMappingResolver SHARED = new HostMappingResolver();

    /**
     * {@code official → intermediary} 表（第一列字面是 {@code official} 的那张；由
     * {@link IntermediaryNames#load} 在启动期登记）。未登记 = 宿主本次没拿到 official 列。
     */
    private static volatile HostNameMappings official;

    private HostMappingResolver() {}

    /** {@code FabricLoader.getInstance().getMappingResolver()} 的唯一实例。 */
    public static MappingResolver shared() {
        return SHARED;
    }

    /**
     * 启动期登记 official 表：只认「源列（第 0 列）字面是 official、目标列是 intermediary」的那张，
     * 由 {@link IntermediaryNames#load} 核过表头才交进来。
     */
    static void installOfficial(HostNameMappings officialToIntermediary) {
        official = Objects.requireNonNull(officialToIntermediary, "officialToIntermediary");
    }

    /** 用例复位：静态状态在同一个 JVM 里会串味。产品路径不调。 */
    static void resetForTest() {
        official = null;
    }

    @Override
    public Collection<String> getNamespaces() {
        Set<String> namespaces = new LinkedHashSet<>();
        String runtime = runtimeNamespace();
        namespaces.add(runtime);
        for (ModByteProjection.InstalledTable table : ModByteProjection.installedProjectionTables()) {
            if (!table.sourceNamespace().isEmpty()) {
                namespaces.add(table.sourceNamespace());
            }
        }
        if (namedAvailable(runtime)) {
            namespaces.add(NAMED);
        }
        if (officialTable(runtime).isPresent()) {
            namespaces.add(OFFICIAL);
        }
        return List.copyOf(namespaces);
    }

    @Override
    public String getCurrentRuntimeNamespace() {
        return runtimeNamespace();
    }

    @Override
    public String mapClassName(String namespace, String className) {
        Objects.requireNonNull(namespace, "namespace");
        Objects.requireNonNull(className, "className");
        requireDotFormat(className);
        String runtime = runtimeNamespace();
        if (namespace.equals(runtime)) {
            // 与上游 LazyMappingResolver 同一个短路：同命名空间就是恒等，不读表。
            return className;
        }
        return classToRuntime(namespace, className.replace('.', '/'))
                .map(mapped -> mapped.replace('/', '.'))
                .orElse(className);
    }

    @Override
    public String unmapClassName(String targetNamespace, String className) {
        Objects.requireNonNull(targetNamespace, "targetNamespace");
        Objects.requireNonNull(className, "className");
        requireDotFormat(className);
        String runtime = runtimeNamespace();
        if (targetNamespace.equals(runtime)) {
            return className;
        }
        return classFromRuntime(targetNamespace, className.replace('.', '/'))
                .map(mapped -> mapped.replace('/', '.'))
                .orElse(className);
    }

    @Override
    public String mapFieldName(String namespace, String owner, String name, String descriptor) {
        return mapMemberName(namespace, owner, name, descriptor, HostNameMappings.MemberKind.FIELD);
    }

    @Override
    public String mapMethodName(String namespace, String owner, String name, String descriptor) {
        return mapMemberName(namespace, owner, name, descriptor, HostNameMappings.MemberKind.METHOD);
    }

    /**
     * 成员名从 {@code namespace} 投到运行期命名空间：查不到（或同名多条不唯一）就返回入参。
     *
     * <p>唯一性判据不在这里另写：装进来的表用 {@link HostNameMappings#mappedMember} 的精确坐标，
     * Yarn 表用 {@link YarnMemberTable#member} 的唯一性命中（同名多描述符且描述符对不上就不答）。
     */
    private String mapMemberName(
            String namespace, String owner, String name, String descriptor, HostNameMappings.MemberKind kind) {
        Objects.requireNonNull(namespace, "namespace");
        Objects.requireNonNull(owner, "owner");
        Objects.requireNonNull(name, "name");
        requireDotFormat(owner);
        String runtime = runtimeNamespace();
        if (namespace.equals(runtime)) {
            return name;
        }
        if (descriptor == null || descriptor.isEmpty()) {
            // 上游按 (owner, name, descriptor) 查表：没有描述符就没有成员坐标，查不到 → 原样返回。
            return name;
        }
        return memberToRuntime(namespace, owner.replace('.', '/'), name, descriptor, kind).orElse(name);
    }

    private static String runtimeNamespace() {
        return ModByteProjection.projectionTarget();
    }

    /** 某张装进来的表的源列恰好是 {@code namespace}（空串与运行期命名空间不在此路）。 */
    private static Optional<HostNameMappings> installedTableFor(String namespace) {
        if (namespace.isEmpty()) {
            return Optional.empty();
        }
        for (ModByteProjection.InstalledTable table : ModByteProjection.installedProjectionTables()) {
            if (table.sourceNamespace().equals(namespace)) {
                return Optional.of(table.table());
            }
        }
        return Optional.empty();
    }

    /** {@code namespace → 运行期} 的类名（内部名进、内部名出）。 */
    private static Optional<String> classToRuntime(String namespace, String internal) {
        String runtime = runtimeNamespace();
        if (NAMED.equals(namespace)) {
            if (!namedAvailable(runtime)) {
                return Optional.empty();
            }
            // Yarn 表是 intermediary ↔ named：named → intermediary 是它的逆向，intermediaryClass 两向都认。
            return YarnMemberTable.shared().flatMap(yarn -> yarn.intermediaryClass(internal));
        }
        if (OFFICIAL.equals(namespace)) {
            return officialTable(runtime)
                    .filter(table -> table.covers(internal))
                    .map(table -> table.classNameOrSame(internal));
        }
        return installedTableFor(namespace)
                .filter(table -> table.covers(internal))
                .map(table -> table.classNameOrSame(internal));
    }

    /** 运行期 → {@code namespace} 的类名（内部名进、内部名出）。 */
    private static Optional<String> classFromRuntime(String namespace, String internal) {
        String runtime = runtimeNamespace();
        if (NAMED.equals(namespace)) {
            if (!namedAvailable(runtime)) {
                return Optional.empty();
            }
            return YarnMemberTable.shared().flatMap(yarn -> yarn.namedClass(internal));
        }
        if (OFFICIAL.equals(namespace)) {
            return officialTable(runtime).flatMap(table -> table.sourceClassName(internal));
        }
        return installedTableFor(namespace).flatMap(table -> table.sourceClassName(internal));
    }

    /** {@code namespace} 一侧的成员名 → 运行期命名空间一侧的名字；查不到/不唯一给空。 */
    private static Optional<String> memberToRuntime(
            String namespace, String ownerInternal, String name, String descriptor, HostNameMappings.MemberKind kind) {
        String runtime = runtimeNamespace();
        if (NAMED.equals(namespace)) {
            if (!namedAvailable(runtime)) {
                return Optional.empty();
            }
            return YarnMemberTable.shared().flatMap(yarn -> {
                // Yarn tiny 的描述符列是 intermediary 那一套（ns0），查询描述符是 named 写法：
                // 先换到宿主命名空间再查，否则带原版类型参数的成员永远对不上。
                String intermediaryDescriptor = yarn.descriptorInIntermediary(descriptor);
                return yarn.member(ownerInternal, name, intermediaryDescriptor)
                        .map(YarnMemberTable.Member::intermediaryName);
            });
        }
        if (OFFICIAL.equals(namespace)) {
            return officialTable(runtime).flatMap(table -> table.mappedMember(ownerInternal, name, descriptor, kind));
        }
        return installedTableFor(namespace).flatMap(table -> table.mappedMember(ownerInternal, name, descriptor, kind));
    }

    /** Yarn 表只描述 {@code intermediary ↔ named}：运行期不是 intermediary、或表取不到时 {@code named} 不作答。 */
    private static boolean namedAvailable(String runtime) {
        return INTERMEDIARY.equals(runtime) && YarnMemberTable.shared().isPresent();
    }

    /** official 表只在运行期是 intermediary 时有意义（它是 {@code official → intermediary}）。 */
    private static Optional<HostNameMappings> officialTable(String runtime) {
        return INTERMEDIARY.equals(runtime) ? Optional.ofNullable(official) : Optional.empty();
    }

    /** 上游 {@code MappingResolverImpl}：类名必须是点分二进制名，带斜杠即拒。 */
    private static void requireDotFormat(String className) {
        if (className.indexOf('/') >= 0) {
            throw new IllegalArgumentException("Class names must be provided in dot format: " + className);
        }
    }
}
