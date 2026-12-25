package dev.unimute.preflight.host;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertInstanceOf;
import static org.junit.jupiter.api.Assertions.assertNotEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;

import dev.unimute.failure.FailureKind;
import dev.unimute.failure.LoadRefusal;
import dev.unimute.ir.UmIr;
import dev.unimute.preflight.InjectionTargetRegistry;
import dev.unimute.preflight.MixinPreflight;
import dev.unimute.testsupport.IrFixtures;
import dev.unimute.testsupport.ModJarBuilder;
import java.io.IOException;
import java.nio.file.Path;
import java.util.List;
import java.util.Map;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;

/**
 * 「不许缺席的注入目标缺失」这一档**两条归因路都要产出一次**，唯一变量是 {@code classCoverage}。
 *
 * <h2>为什么这一条必须存在</h2>
 *
 * <p>这两档曾经都从没产出过：一条是 {@code classCoverage} 没有产出点（接口 default 恒 {@code UNKNOWN}），
 * 另一条是码算得出来、却被分类器降级成 {@code ATTRIBUTION_UNPROVEN} 走了残余分支。报表上看起来分类一直在
 * 工作，实际上从来没有一次真的分过类。**只做一条的用例是单向偏置**：只做 {@code COMPLETE} 那条，判据会
 * 永远答「模组写错」；只做非 {@code COMPLETE} 那条，判据会永远答「我们没证」。
 *
 * <p>所以这里的两个用例用的是**同一份索引、同一条目标、同一件制品**，唯一不同的那一格是
 * 「这一次的类表能不能为『本版本没有这个类』背书」：
 *
 * <ul>
 *   <li>清单解析过（声明 0 条、解析 0 条——零条也是正面证据）→ {@code COMPLETE}
 *       → {@code MIXIN_REQUIRED_TARGET_UNRESOLVED}，归模组；</li>
 *   <li>没拿到清单 → {@code INCOMPLETE} → {@code MIXIN_REQUIRED_TARGET_NOT_PROVEN_ABSENT}，归我方。</li>
 * </ul>
 */
class MixinTargetCoverageTiersTest {

    /**
     * 目标类故意选一个**不在**宿主索引里的原版类：它缺席与覆盖度无关，只与「我们敢不敢说它不在」有关。
     *
     * <p>写成 intermediary 拼写（{@code net.minecraft.class_99999}）不是风格：官方名的缺席会先走
     * 「名字没投过去」那一档（{@code MIXIN_TARGET_NAME_NOT_PROJECTED}），那就验不到本用例要验的这两档了。
     */
    private static final String ABSENT_VANILLA = "net.minecraft.class_99999";

    @Test
    void aCompleteIndexChargesTheMod(@TempDir Path directory) throws IOException {
        JarInjectionTargetRegistry registry = registry(directory, new JarInjectionTargetRegistry.LibraryInventory(0, 0));
        assertEquals(
                InjectionTargetRegistry.ClassCoverage.COMPLETE,
                registry.classCoverage(ABSENT_VANILLA),
                "清单解析过（声明 0 条 / 解析 0 条）就该是 COMPLETE：零条是正面事实，不是缺证据");

        LoadRefusal refusal = refusedTarget(registry);
        assertEquals("MIXIN_REQUIRED_TARGET_UNRESOLVED", refusal.code(),
                "索引完整时「没有这个类」是可以判的否定，归模组：" + refusal.detail());
        assertEquals(FailureKind.MOD_DEFECT, refusal.kind(), "这一档必须是模组缺陷，不是我们的债");
    }

    @Test
    void anIncompleteIndexKeepsTheBlameOnUs(@TempDir Path directory) throws IOException {
        JarInjectionTargetRegistry registry = registry(directory, null);
        assertEquals(
                InjectionTargetRegistry.ClassCoverage.INCOMPLETE,
                registry.classCoverage(ABSENT_VANILLA),
                "没拿到库清单时，「本版本没有别的库」这句话没有依据，覆盖度只能是 INCOMPLETE");

        LoadRefusal refusal = refusedTarget(registry);
        assertEquals("MIXIN_REQUIRED_TARGET_NOT_PROVEN_ABSENT", refusal.code(),
                "同一件事在视野不足时只能记我们的债：" + refusal.detail());
        assertEquals(FailureKind.LOADER_DEFECT, refusal.kind(), "这一档必须归加载器缺陷，不是模组写错");
    }

    @Test
    void theTwoTiersDifferOnlyByCoverage(@TempDir Path directory) throws IOException {
        JarInjectionTargetRegistry complete =
                registry(directory, new JarInjectionTargetRegistry.LibraryInventory(0, 0));
        JarInjectionTargetRegistry incomplete = registry(directory, null);

        assertNotEquals(complete.classCoverage(ABSENT_VANILLA), incomplete.classCoverage(ABSENT_VANILLA),
                "两个注册表的覆盖度必须真的不同——否则下面那两条归因差别证明不了任何事");
        assertEquals(complete.index().classNames(), incomplete.index().classNames(),
                "两份注册表的类表必须逐类相同：唯一的变量是覆盖度");
        assertEquals(
                complete.resolve(ABSENT_VANILLA, IrFixtures.TICK).getClass(),
                incomplete.resolve(ABSENT_VANILLA, IrFixtures.TICK).getClass(),
                "同一条目标在两份注册表上必须落到同一档解析结局（缺席），差别只允许出现在归因上");
    }

    /** 同一份宿主索引：一个原版类，声明了 {@code tick()V}；目标类不在里面。 */
    private static JarInjectionTargetRegistry registry(
            Path directory, JarInjectionTargetRegistry.LibraryInventory inventory) throws IOException {
        Path host = ModJarBuilder.write(
                directory.resolve("host"),
                "host.jar",
                Map.of(
                        IrFixtures.MINECRAFT.replace('.', '/') + ".class",
                        ModJarBuilder.classBytes(IrFixtures.MINECRAFT),
                        "net/minecraft/world/entity/Entity.class",
                        ModJarBuilder.classBytes(IrFixtures.MINECRAFT)));
        HostClassIndex index = HostClassIndex.ofJar(host);
        // 制品表也要接上：`coverage()` 里「没看过制品表」是 INCOMPLETE 的一档，缺它这条用例验不到 COMPLETE。
        HostClassIndex artifacts = HostClassIndex.ofJar(ModJarBuilder.write(
                directory.resolve("artifact"),
                "examplemod.jar",
                Map.of("com/example/mod/ExampleMod.class", ModJarBuilder.classBytes(IrFixtures.MINECRAFT))));
        return JarInjectionTargetRegistry.fromClientSources(
                        List.of(HostClassIndex.IndexSource.host(host)), identity(), null, inventory)
                .withArtifactClasses(artifacts);
    }

    /**
     * 不做类名换算的命名空间：索引里的名字就是终态名字。
     *
     * <p>用一张**自映射**的 ProGuard 文本而不是「随手拿一份真表」：真表会把 stub 类改名，于是这条用例验的
     * 就不再是归因分档，而是映射表内容。（空表不行：映射表自己要求至少一条类行，那是它自己的判据。）
     */
    private static HostNameMappings identity() throws IOException {
        String tiny = "tiny\t2\t0\tofficial\tmojmap\tintermediary\n"
                + "c\t" + internal(IrFixtures.MINECRAFT) + "\t" + internal(IrFixtures.MINECRAFT) + "\n"
                + "c\t" + internal(ABSENT_VANILLA) + "\t" + internal(ABSENT_VANILLA) + "\n";
        return HostNameMappings.fromTinyV2("mojmap", tiny, "identity");
    }

    private static String internal(String dotted) {
        return dotted.replace('.', '/');
    }

    private static LoadRefusal refusedTarget(JarInjectionTargetRegistry registry) {
        UmIr.Mod mod = IrFixtures.mod(
                "examplemod",
                List.of(IrFixtures.target(ABSENT_VANILLA, IrFixtures.TICK, UmIr.InjectionStrategy.OVERWRITE)));
        // 唯一变量是 classCoverage：把 targetOrigin 固定成 UNKNOWN（「这个类在不在我们答不出」），
        // 否则 ABSENT 会按「本批没装的模组提供」那一档直接接受并留缺席行（见 MixinRequiredTargetAbsentOriginTest）。
        InjectionTargetRegistry byCoverage = new InjectionTargetRegistry() {
            @Override
            public ClassCoverage classCoverage(String targetClass) {
                return registry.classCoverage(targetClass);
            }

            @Override
            public InjectionTargetRegistry.Resolution resolve(String targetClass, String member) {
                return registry.resolve(targetClass, member);
            }

            @Override
            public dev.unimute.preflight.host.HostClassBoundary.Origin targetOrigin(String targetClass) {
                return dev.unimute.preflight.host.HostClassBoundary.Origin.UNKNOWN;
            }
        };
        MixinPreflight.Result.Refused refused = assertInstanceOf(
                MixinPreflight.Result.Refused.class, new MixinPreflight().check(List.of(mod), byCoverage));
        assertTrue(!refused.refusals().isEmpty(), "一条拒绝都没产生时，这条用例什么也没证明");
        return refused.refusals().get(0);
    }
}
