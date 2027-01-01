package dev.unimute.host;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

import dev.unimute.preflight.host.HostNameMappings;
import dev.unimute.preflight.host.ModProjectionTables;
import java.io.IOException;
import java.nio.file.Path;
import java.util.Collection;
import java.util.List;
import net.fabricmc.loader.api.FabricLoader;
import net.fabricmc.loader.api.MappingResolver;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;

/**
 * {@code MappingResolver} 的真实现（{@link HostMappingResolver}）：答案来自宿主本次装配的映射表，不是编的。
 *
 * <p>判据逐条对着上游 {@code fabric-loader 0.15.11} 的 {@code MappingResolver.java} 注释与
 * {@code MappingResolverImpl.java} 实现：{@code map*Name(namespace, …)} 是「{@code namespace} → 运行期命名空间」，
 * {@code unmapClassName(targetNamespace, …)} 是反向；表里没有这一条就原样返回入参；类名带斜杠按上游
 * 抛 {@code IllegalArgumentException}。所有映射样本都出自随仓真表（{@code libs/maps/}）：
 * <ul>
 *   <li>{@code official-mojmap-intermediary-d725f882.tiny}：{@code ResourceKey} ↔ {@code class_5321}、
 *       {@code location} ↔ {@code field_25138}、{@code isFor} ↔ {@code method_31163}；</li>
 *   <li>{@code yarn-intermediary-fe354e7a.tiny}：{@code BellBlockEntity} ↔ {@code class_3721}、
 *       {@code lastRingTime} ↔ {@code field_19155}、{@code serverTick} ↔ {@code method_31659}。</li>
 * </ul>
 */
class HostMappingResolverTest {

    private static final String MOJMAP_RESOURCE_KEY = "net.minecraft.resources.ResourceKey";
    private static final String MOJMAP_RESOURCE_KEY_INTERNAL = "net/minecraft/resources/ResourceKey";
    private static final String INTERMEDIARY_RESOURCE_KEY = "net.minecraft.class_5321";

    private static final String NAMED_BELL = "net.minecraft.block.entity.BellBlockEntity";
    private static final String NAMED_BELL_INTERNAL = "net/minecraft/block/entity/BellBlockEntity";
    private static final String INTERMEDIARY_BELL = "net.minecraft.class_3721";

    private String previousTarget;

    @BeforeEach
    void pinRuntimeNamespaceAndCleanState() {
        previousTarget = System.getProperty(ModByteProjection.TARGET_PROPERTY);
        System.setProperty(ModByteProjection.TARGET_PROPERTY, "intermediary");
        ModByteProjection.resetForTest();
        HostMappingResolver.resetForTest();
    }

    @AfterEach
    void restore() {
        ModByteProjection.resetForTest();
        HostMappingResolver.resetForTest();
        if (previousTarget == null) {
            System.clearProperty(ModByteProjection.TARGET_PROPERTY);
        } else {
            System.setProperty(ModByteProjection.TARGET_PROPERTY, previousTarget);
        }
    }

    /** 装真实的一套投影表：主表（mojmap → intermediary）+ 配套 srg → intermediary，与产品装配同一份文件。 */
    private static void installRealProjectionSet() throws IOException {
        ModProjectionTables.Assembled assembled =
                ModProjectionTables.assemble(RealHostInputs.mappings());
        assertTrue(assembled.projectionTables().size() >= 1, "随仓主表必须能装出一张投影表");
        ModByteProjection.installTablesForTest(assembled.projectionTables(), null);
    }

    /** official → intermediary 表：就是随仓主表按「第一列（official）→ intermediary」读出来的那一份。 */
    private static HostNameMappings officialTable() throws IOException {
        return HostNameMappings.fromTinyV2("intermediary", RealHostInputs.mappings());
    }

    @Test
    void runtimeNamespaceIsTheHostProjectionTargetAndIdentityThere() {
        MappingResolver resolver = FabricLoader.getInstance().getMappingResolver();
        assertEquals("intermediary", resolver.getCurrentRuntimeNamespace(),
                "1.20.1 线宿主把原版类装载成 intermediary：运行期命名空间必须如实回答");

        assertEquals(INTERMEDIARY_RESOURCE_KEY, resolver.mapClassName("intermediary", INTERMEDIARY_RESOURCE_KEY),
                "运行期命名空间内 mapClassName 是恒等（不读表、不换成别的名字）");
        assertEquals("method_29177",
                resolver.mapMethodName("intermediary", INTERMEDIARY_RESOURCE_KEY, "method_29177",
                        "()Lnet/minecraft/class_2960;"),
                "运行期命名空间内 mapMethodName 是恒等");
        assertEquals("field_25138",
                resolver.mapFieldName("intermediary", INTERMEDIARY_RESOURCE_KEY, "field_25138",
                        "Lnet/minecraft/class_2960;"),
                "运行期命名空间内 mapFieldName 是恒等");
        assertEquals(INTERMEDIARY_RESOURCE_KEY, resolver.unmapClassName("intermediary", INTERMEDIARY_RESOURCE_KEY),
                "unmapClassName 目标就是运行期命名空间时恒等");
    }

    @Test
    void namedNamespaceAnswersFromTheYarnTable() throws IOException {
        installRealProjectionSet();
        MappingResolver resolver = FabricLoader.getInstance().getMappingResolver();

        assertEquals("net.minecraft.class_3721", resolver.mapClassName("named", NAMED_BELL),
                "named（Yarn 名）→ 运行期 intermediary 的类名");
        assertEquals(NAMED_BELL, resolver.unmapClassName("named", INTERMEDIARY_BELL),
                "运行期 intermediary → named 的类名（unmapClassName 的反向）");

        assertEquals("field_19155",
                resolver.mapFieldName("named", NAMED_BELL, "lastRingTime", "J"),
                "named 字段名 → 运行期字段名");
        // 描述符用 named 写法（World/BlockPos/BlockState/BellBlockEntity）：解析器必须先换到宿主命名空间再查。
        assertEquals("method_31659",
                resolver.mapMethodName("named", NAMED_BELL, "serverTick",
                        "(Lnet/minecraft/world/World;Lnet/minecraft/util/math/BlockPos;"
                                + "Lnet/minecraft/block/BlockState;Lnet/minecraft/block/entity/BellBlockEntity;)V"),
                "named 方法名 → 运行期方法名（描述符是 named 拼写也要命中）");
    }

    @Test
    void mojmapNamespaceAnswersFromTheInstalledProjectionTable() throws IOException {
        installRealProjectionSet();
        MappingResolver resolver = FabricLoader.getInstance().getMappingResolver();

        assertEquals(INTERMEDIARY_RESOURCE_KEY, resolver.mapClassName("mojmap", MOJMAP_RESOURCE_KEY),
                "mojmap → intermediary 的类名");
        assertEquals(MOJMAP_RESOURCE_KEY, resolver.unmapClassName("mojmap", INTERMEDIARY_RESOURCE_KEY),
                "intermediary → mojmap 的类名（unmapClassName 的反向）");
        assertEquals("field_25138",
                resolver.mapFieldName("mojmap", MOJMAP_RESOURCE_KEY, "location",
                        "Lnet/minecraft/resources/ResourceLocation;"),
                "mojmap 字段名（描述符是 mojmap 拼写）→ 运行期字段名");
        assertEquals("method_31163",
                resolver.mapMethodName("mojmap", MOJMAP_RESOURCE_KEY, "isFor",
                        "(Lnet/minecraft/resources/ResourceKey;)Z"),
                "mojmap 方法名（描述符是 mojmap 拼写）→ 运行期方法名");
    }

    @Test
    void officialNamespaceAnswersOnlyWhenTheOfficialTableWasRegistered() throws IOException {
        MappingResolver resolver = FabricLoader.getInstance().getMappingResolver();
        assertEquals("acp", resolver.mapClassName("official", "acp"),
                "没有登记 official 表时，official 命名空间没有数据，必须原样返回入参");

        HostMappingResolver.installOfficial(officialTable());
        assertEquals("net.minecraft.class_5321", resolver.mapClassName("official", "acp"),
                "official（obf）类名 → 运行期 intermediary 类名");
        assertEquals("acp", resolver.unmapClassName("official", INTERMEDIARY_RESOURCE_KEY),
                "运行期 intermediary → official 类名");
        assertEquals("field_25138", resolver.mapFieldName("official", "acp", "c", "Lacq;"),
                "official 字段名（描述符是 official 拼写）→ 运行期字段名");
        assertEquals("method_31163", resolver.mapMethodName("official", "acp", "b", "(Lacp;)Z"),
                "official 方法名 → 运行期方法名");
    }

    @Test
    void unknownNamesUnknownOrEmptyNamespacesReturnTheInputUnchanged() throws IOException {
        installRealProjectionSet();
        MappingResolver resolver = FabricLoader.getInstance().getMappingResolver();

        assertEquals("com.example.NotInAnyTable", resolver.mapClassName("named", "com.example.NotInAnyTable"),
                "表里没有这个类 → 返回入参");
        assertEquals("net.minecraft.DoesNotExist", resolver.mapClassName("mojmap", "net.minecraft.DoesNotExist"),
                "别的命名空间里没有这个类 → 返回入参");
        assertEquals("noSuchMethod",
                resolver.mapMethodName("named", NAMED_BELL, "noSuchMethod", "()V"),
                "表里没有这个方法 → 返回入参");
        assertEquals("serverTick",
                resolver.mapMethodName("named", NAMED_BELL, "serverTick", "()V"),
                "名字在、描述符对不上（不唯一/不匹配）不猜，返回入参");
        assertEquals("noSuchField",
                resolver.mapFieldName("mojmap", MOJMAP_RESOURCE_KEY, "noSuchField", "I"),
                "表里没有这个字段 → 返回入参");

        // 空 / 未知命名空间：没有数据，不拿别的命名空间硬套。
        assertEquals(INTERMEDIARY_RESOURCE_KEY, resolver.mapClassName("", INTERMEDIARY_RESOURCE_KEY),
                "空命名空间 → 返回入参");
        assertEquals(INTERMEDIARY_RESOURCE_KEY,
                resolver.mapClassName("not-a-real-namespace", INTERMEDIARY_RESOURCE_KEY),
                "未知命名空间 → 返回入参");
        assertEquals(INTERMEDIARY_RESOURCE_KEY, resolver.unmapClassName("not-a-real-namespace", INTERMEDIARY_RESOURCE_KEY),
                "unmapClassName 未知命名空间 → 返回入参");
        assertEquals("foo",
                resolver.mapMethodName("not-a-real-namespace", NAMED_BELL, "foo", "()V"),
                "mapMethodName 未知命名空间 → 返回入参");
        assertEquals("bar",
                resolver.mapFieldName("", NAMED_BELL, "bar", "I"),
                "mapFieldName 空命名空间 → 返回入参");
        assertEquals(INTERMEDIARY_RESOURCE_KEY, resolver.mapClassName("official", INTERMEDIARY_RESOURCE_KEY),
                "未登记 official 表时 official 命名空间 → 返回入参");
    }

    @Test
    void slashesInClassNamesAreRefusedLikeUpstream() {
        MappingResolver resolver = FabricLoader.getInstance().getMappingResolver();
        IllegalArgumentException className = assertThrows(IllegalArgumentException.class,
                () -> resolver.mapClassName("named", NAMED_BELL_INTERNAL),
                "上游 MappingResolverImpl 要求点分二进制名，带斜杠即拒");
        assertTrue(className.getMessage().contains(NAMED_BELL_INTERNAL), "拒绝要点名入参：" + className.getMessage());
        assertThrows(IllegalArgumentException.class,
                () -> resolver.mapMethodName("named", NAMED_BELL_INTERNAL, "serverTick", "()V"),
                "owner 带斜杠按上游拒绝");
        assertThrows(IllegalArgumentException.class,
                () -> resolver.mapFieldName("named", NAMED_BELL_INTERNAL, "lastRingTime", "J"),
                "字段的 owner 带斜杠按上游拒绝");
        assertThrows(IllegalArgumentException.class,
                () -> resolver.unmapClassName("named", "net/minecraft/class_3721"),
                "unmapClassName 的类名带斜杠按上游拒绝");
    }

    @Test
    void namespacesListOnlyWhatTheResolverCanActuallyAnswer() throws IOException {
        installRealProjectionSet();
        HostMappingResolver.installOfficial(officialTable());
        MappingResolver resolver = FabricLoader.getInstance().getMappingResolver();

        Collection<String> namespaces = resolver.getNamespaces();
        assertTrue(namespaces.contains("intermediary"), "运行期命名空间必须在列：" + namespaces);
        assertTrue(namespaces.contains("mojmap"), "装进来的主表源列 mojmap 必须在列：" + namespaces);
        assertTrue(namespaces.contains("srg"), "装进来的配套表源列 srg 必须在列：" + namespaces);
        assertTrue(namespaces.contains("named"), "Yarn 表可用时 named 必须在列：" + namespaces);
        assertTrue(namespaces.contains("official"), "official 表登记后 official 必须在列：" + namespaces);
        assertFalse(namespaces.contains(""), "空串不是命名空间，不许列出来：" + namespaces);
    }

    /** 没装任何表时：运行期命名空间照样如实回答、恒等照旧；其它命名空间没有数据 → 返回入参（不编）。 */
    @Test
    void withoutAnyTableOnlyTheRuntimeNamespaceIdentityIsAnswered() {
        ModByteProjection.resetForTest();
        MappingResolver resolver = FabricLoader.getInstance().getMappingResolver();
        assertEquals("intermediary", resolver.getCurrentRuntimeNamespace(), "没有表也不影响运行期命名空间这个事实");
        assertEquals(INTERMEDIARY_RESOURCE_KEY, resolver.mapClassName("intermediary", INTERMEDIARY_RESOURCE_KEY),
                "没有表时运行期命名空间内仍是恒等");
        assertEquals(MOJMAP_RESOURCE_KEY, resolver.mapClassName("mojmap", MOJMAP_RESOURCE_KEY),
                "没有 mojmap 表时 mojmap 名字原样返回（不编一个 intermediary 名）");
        assertEquals(List.of("intermediary"),
                List.copyOf(resolver.getNamespaces()).subList(0, 1),
                "没有表时第一个名字仍是运行期命名空间");
        assertFalse(resolver.getNamespaces().contains("mojmap"), "没有表就不许声称能答 mojmap：" + resolver.getNamespaces());
    }
}
