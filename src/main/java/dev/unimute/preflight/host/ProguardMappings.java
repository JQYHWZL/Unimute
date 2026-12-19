package dev.unimute.preflight.host;

import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.Set;
import java.util.TreeSet;

/**
 * ProGuard 文本（Mojang 的 {@code client-mappings.txt}）作为映射来源的后端。
 *
 * <h2>它和 tiny 后端的区别，说清楚而不是抹平</h2>
 *
 * <p>载体不同：tiny 是一张带表头的行式表；ProGuard 是「类块 + 成员行」的嵌套文本，**没有表头**——
 * 方向由调用方的 {@code targetNamespace} 指定（原版名 → 目标名），这是它自己的语义，不是 tiny 的子集。
 * 所以本类只实现 {@link MappingQueries} 的**查询语义**，解析交给
 * {@link HostNameMappings#fromProguardText}（ProGuard 的唯一解析实现），不另写一份。
 *
 * <h2>它是「外部表」</h2>
 *
 * <p>{@code --mojmap} 收的是玩家从 Mojang 版本清单里取的文本，**永远不在我们随仓的清单里**。
 * 所以它归「外部表」那一档：按原样用、判定继续，但来历必须打出来（见 {@code LoaderMain} 的
 * {@code mojmap-source=external} 行）。把它当「已核」是撒谎，当「没有」是误杀。
 *
 * <h2>读不懂就带码</h2>
 *
 * <p>解析失败抛 {@link MappingQueries.Unreadable}（带码），**不许**回落成「没有映射」——
 * 那会把「我们没读懂这份表」写成「模组的目标类不存在」。
 */
public final class ProguardMappings implements MappingQueries {

    /** 后端标识：日志与报表按它区分「这条答案来自哪种格式」。 */
    public static final String BACKEND = "proguard";

    /** ProGuard 文本的源命名空间（左边是混淆名）：类块第一列。 */
    public static final String SOURCE_NAMESPACE = "official";

    private final String targetNamespace;
    private final HostNameMappings mapping;
    private final List<String> namespaces;

    private ProguardMappings(String targetNamespace, HostNameMappings mapping) {
        this.targetNamespace = targetNamespace;
        this.mapping = mapping;
        this.namespaces = List.of(SOURCE_NAMESPACE, targetNamespace);
    }

    /**
     * 读一份 ProGuard 文本；读不懂时抛 {@link MappingQueries.Unreadable}（带码）。
     *
     * <p>码用登记过的 {@code MAPPING_TABLE_SHA_MISMATCH} 家族的「表坏了」语义？不——那是「字节与声明不符」。
     * 这里用调用方给的 {@code code}（{@code LoaderMain} 传 {@code MAPPING_TABLE_UNPINNED} 之外的那一条），
     * 默认 {@link MappingTables#ABSENT_CODE}：**没有可用的表**，与「表里没这个名字」是两件事。
     */
    public static ProguardMappings open(Path file, String targetNamespace) throws IOException {
        return open(file, targetNamespace, MappingTables.ABSENT_CODE);
    }

    public static ProguardMappings open(Path file, String targetNamespace, String unreadableCode)
            throws IOException {
        HostNameMappings parsed;
        try {
            parsed = HostNameMappings.fromProguardText(targetNamespace, file);
        } catch (IOException unreadable) {
            throw new MappingQueries.Unreadable(unreadableCode,
                    "ProGuard 映射文本读不出来（" + file.getFileName() + "）：" + unreadable, unreadable);
        } catch (IllegalArgumentException malformed) {
            throw new MappingQueries.Unreadable(unreadableCode,
                    "ProGuard 映射文本格式不成立（" + file.getFileName() + "）：" + malformed, malformed);
        }
        return new ProguardMappings(targetNamespace, parsed);
    }

    /** 下游需要 {@code HostNameMappings} 形态时（{@code HostMemberProjection.join} 那类）用它，不另解析。 */
    public HostNameMappings asNameMappings() {
        return mapping;
    }

    @Override
    public String backend() {
        return BACKEND;
    }

    @Override
    public List<String> namespaces() {
        return namespaces;
    }

    @Override
    public Set<String> classNames(String namespace) {
        requireNamespace(namespace);
        if (namespace.equals(SOURCE_NAMESPACE)) {
            return Set.copyOf(new TreeSet<>(mapping.sourceClassNames()));
        }
        // 目标侧（原版名）：类对照的 value 集合。
        return Set.copyOf(new TreeSet<>(mapping.classTable().values()));
    }

    @Override
    public Optional<String> classIn(String namespace, String className) {
        String internal = className.replace('.', '/');
        return classNames(namespace).contains(internal) ? Optional.of(internal) : Optional.empty();
    }

    @Override
    public Optional<String> project(String from, String to, String className) {
        requireNamespace(from);
        requireNamespace(to);
        String internal = className.replace('.', '/');
        if (from.equals(SOURCE_NAMESPACE)) {
            return Optional.ofNullable(mapping.classTable().get(internal));
        }
        return mapping.sourceClassName(internal);
    }

    @Override
    public List<MappingLibrary.MemberFact> members(String namespace, String className) {
        requireNamespace(namespace);
        String owner = className.replace('.', '/');
        List<MappingLibrary.MemberFact> facts = new ArrayList<>();
        for (HostNameMappings.MemberEntry entry : mapping.memberEntries()) {
            if (namespace.equals(SOURCE_NAMESPACE) && entry.owner().equals(owner)) {
                facts.add(new MappingLibrary.MemberFact(entry.name(), entry.descriptor(), MappingQueries.kindOf(entry.descriptor())));
                continue;
            }
            // 目标侧：owner 与名字都换成原版名；没有对照的按同名（identity 是常态，不是缺口）。
            if (!namespace.equals(SOURCE_NAMESPACE)
                    && mapping.classNameOrSame(entry.owner()).equals(owner)) {
                facts.add(new MappingLibrary.MemberFact(
                        entry.mappedName(), entry.descriptor(), MappingQueries.kindOf(entry.descriptor())));
            }
        }
        return MappingQueries.sorted(facts);
    }

    @Override
    public MappingLibrary.Coverage coverage(String namespace, String prefix) {
        requireNamespace(namespace);
        List<String> classes = List.copyOf(classNames(namespace));
        return MappingQueries.coverageOf(namespace, prefix, SOURCE_NAMESPACE, classes,
                List.copyOf(new LinkedHashSet<>(mapping.classTable().keySet())));
    }

    /** 一律走「外部表」那一档：来历行由 {@code LoaderMain} 打，形状与 tiny 那档一致。 */
    public String originLine(Path file) {
        return "mojmap-source=external code=" + MappingTables.UNPINNED_CODE + " file=" + file.getFileName()
                + " kind=" + BACKEND + " namespaces=" + String.join(",", namespaces)
                + " —— 不是加载器声明的那份快照（ProGuard 文本来自 Mojang 版本清单），未经核验；按原样使用，判定继续";
    }

    /** 断言：两个命名空间都在（构造期就成立，这里是给读者看的显式事实）。 */
    static Map<String, String> directions(String targetNamespace) {
        return Map.of(SOURCE_NAMESPACE + "->" + targetNamespace, BACKEND);
    }

    /** 读一份文本（用例与离线核查用）：与 {@link #open(Path, String)} 同一条解析路径。 */
    public static ProguardMappings of(Path file, String targetNamespace) throws IOException {
        if (!Files.isRegularFile(file)) {
            throw new MappingQueries.Unreadable(MappingTables.ABSENT_CODE,
                    "ProGuard 映射文本不在：" + file, null);
        }
        return open(file, targetNamespace);
    }
}
