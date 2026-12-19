package dev.unimute.host;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertInstanceOf;
import static org.junit.jupiter.api.Assertions.assertTrue;

import dev.unimute.failure.AttributionTable;
import dev.unimute.failure.FailureKind;
import dev.unimute.failure.LoadRefusal;
import dev.unimute.failure.ViewEvidence;
import dev.unimute.preflight.InjectionTargetRegistry;
import dev.unimute.preflight.InjectionTargetRegistry.Resolution;
import dev.unimute.preflight.host.JarInjectionTargetRegistry;
import dev.unimute.testsupport.HostViews;
import dev.unimute.testsupport.ModJarBuilder;
import java.io.IOException;
import java.nio.file.Path;
import java.util.LinkedHashMap;
import java.util.Map;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;

/**
 * 测试镜像与产品注册表记的是同一件事：同一份输入同码同归因，做不到同输入的那一档就断言「没有第二张表」。
 *
 * <p>为什么必须有这一条：{@code ViewTargetRegistry} 是测试专用镜像（产品走 {@code JarInjectionTargetRegistry}），
 * 而「产品走 A、测试走 B」这条账在本仓库记过——它的正确修法是对账断言，不是删掉镜像：删掉只是把差异藏起来。
 *
 * <p><b>能做到真同输入的那一档是类缺席</b>：两侧都从同一个 {@code host-1.0.0.jar} 出发，类集合相同，
 * 覆盖证据取<b>同一份</b>——产品侧的凭据由注册表自己算（这一只裸 jar 没有库清单、也没有 provenance，
 * 算出来是「未证」，`8f153a3d0` 起它就是真的按这个判，不再硬编码 {@code COMPLETE}），
 * 镜像侧的凭据由调用方传，于是调用方必须传同一档 {@code UNKNOWN}。
 * 于是同码（{@code MIXIN_TARGET_COVERAGE_UNPROVEN}）、同归因、同条款。
 * <p>此前这条用例给镜像传 {@code COMPLETE}、而产品侧其实没有任何覆盖证据——那不是「同输入」，
 * 那是拿一个我们并不具备的凭据去要求产品给出「模组有罪」。库数与来源只进 detail 的一行自述，不进判据。
 *
 * <p><b>成员级这一档做不到真同输入</b>：产品注册表带投影表、对「成员不在」答 {@code MemberAbsent}；
 * 镜像的视图（{@code HostViews.fromJar}）没有投影表，只能答 {@code Uncovered}。那是两个不同的输入，
 * 硬比会把「视图没投影」记成「归因分叉」。所以那一档改成断言「镜像的码正是产品码的对侧码、两侧归因都是
 * 同一张表 `AttributionTable` 在各自覆盖证据下的取值」——防的是「有人另写一张表」。
 */
class ViewTargetMirrorTest {

    private static final String MINECRAFT = "net.minecraft.client.MinecraftClient";
    private static final String TICK = "tick()V";
    /** 一个没有任何映射表认得的名字：两侧都只能答「宿主里没有」，落类缺席那一档。 */
    private static final String ABSENT_CLASS = "com.example.missing.Absent";


    /**
     * 成员级这一档**不能**做同输入对账，改成「同一张归因表」的对账——原因写在下面，别当成省事。
     *
     * <p>为什么不能：产品那个注册表带着投影表（{@code HostClassIndex} + mojmap↔intermediary），对
     * 「成员不在」答 {@code MemberAbsent}；镜像这边的视图由 {@code HostViews.fromJar} 建，没有投影表，
     * 成员级只能答 {@code Uncovered}（我们没探到）。两侧的**视图**就是不同的输入，硬比就是拿两个不同的
     * 问题问同一个答案——那会把「视图没投影」记成「归因分叉」。
     *
     * <p>所以退一步，断言「没有第二份判断」：镜像给出的是产品那个码的**对侧码**
     * （{@code AttributionTable.counterpartOf}），且两侧的归因都等于同一张表在各自覆盖证据下的取值。
     * 差一位就说明有人另写了一张表——那才是要防的形态。类缺席那一档（{@link
     * #absentClassGivesTheSameCodeAndAttributionOnBothSides}）视图输入相同，仍然做真同输入对账。
     */
    @Test
    void absentMemberDivergesOnlyThroughTheViewsOwnAnswerNotThroughASecondTable(@TempDir Path directory)
            throws IOException {
        Path host = hostJar(directory);

        LoadRefusal product = refusalOf(JarInjectionTargetRegistry.fromHostJar(host), "jump()V");
        LoadRefusal mirror = refusalOf(
                ViewTargetRegistry.over(HostViews.fromJar(host), completeView()), "jump()V");

        assertEquals("MIXIN_TARGET_MEMBER_UNRESOLVED", product.code(),
                "产品侧这一档的码先钉住；它变了说明这份对账的比较对象换了");
        assertEquals(
                AttributionTable.counterpartOf(product.code()).orElseThrow(),
                mirror.code(),
                "镜像侧的码必须正是产品侧码的对侧码：不是对侧就说明有第二份判断");
        assertEquals(FailureKind.MOD_DEFECT, product.kind(),
                "产品侧：类的事实表在手上，正面否定记模组");
        assertEquals(FailureKind.LOADER_DEFECT, mirror.kind(),
                "镜像侧：视图答的是「没探到」，只能记我方");
        assertEquals(AttributionTable.Debt.MOD_DEFECT, AttributionTable.of(product.code(), true),
                "产品侧的归因必须等于同一张表在「视野完整」下的取值");
        assertEquals(AttributionTable.Debt.OUR_DEBT, AttributionTable.of(mirror.code(), false),
                "镜像侧的归因也必须来自同一张表：两侧不许各自判一份");
    }

    @Test
    void absentClassGivesTheSameCodeAndAttributionOnBothSides(@TempDir Path directory) throws IOException {
        Path host = hostJar(directory);

        LoadRefusal product = refusalOf(JarInjectionTargetRegistry.fromHostJar(host),
                ABSENT_CLASS, TICK);
        // 同一档证据：产品侧对这只裸 jar 没有覆盖凭据，镜像侧就必须拿到同样的 UNKNOWN。
        LoadRefusal mirror = refusalOf(ViewTargetRegistry.over(HostViews.fromJar(host), unknownView()),
                ABSENT_CLASS, TICK);

        assertEquals("MIXIN_TARGET_COVERAGE_UNPROVEN", product.code(),
                "产品侧这一档的码先钉住：没有覆盖证据时「索引里没有它」只许记加载器未证");
        assertEquals(product.code(), mirror.code(), "类缺席这一档两侧也必须同码");
        assertEquals(product.kind(), mirror.kind(), "类缺席时归因也不许分叉");
        assertEquals(product.clause(), mirror.clause());
        // 两侧的 detail 都必须留着「索引里没有这个类」这条事实，否则同码就只是同了一个伞码。
        assertTrue(product.detail().contains("degraded-from=MIXIN_TARGET_CLASS_UNRESOLVED"),
                "产品侧降级必须留原码: " + product.detail());
        assertTrue(product.detail().contains(ABSENT_CLASS),
                "产品侧 detail 必须点名被查的类: " + product.detail());
    }

    private static LoadRefusal refusalOf(InjectionTargetRegistry registry, String member) {
        return refusalOf(registry, MINECRAFT, member);
    }

    private static LoadRefusal refusalOf(InjectionTargetRegistry registry, String targetClass, String member) {
        Resolution resolution = registry.resolve(targetClass, member);
        return assertInstanceOf(Resolution.Unresolved.class, resolution).refusal();
    }

    /** 镜像侧的覆盖证据：产品侧对同一输入自报 {@code COMPLETE}（凭据是那个类自己的事实表）。 */
    private static ViewEvidence completeView() {
        return new ViewEvidence(ViewEvidence.Completeness.COMPLETE, 0, "host-jar");
    }

    /** 同一档「未证」：一只裸宿主 jar 没有库清单、没有 provenance，产品侧算出来就是这一档。 */
    private static ViewEvidence unknownView() {
        return new ViewEvidence(ViewEvidence.Completeness.UNKNOWN, -1, "host-jar");
    }

    /** 与产品侧同一构造的宿主桩：一个类、一个方法，见 {@code HostInjectionTargetTest}。 */
    private static Path hostJar(Path directory) throws IOException {
        Map<String, byte[]> entries = new LinkedHashMap<>();
        entries.put(MINECRAFT.replace('.', '/') + ".class", ModJarBuilder.classBytes(MINECRAFT));
        return ModJarBuilder.write(directory, "host-1.0.0.jar", entries);
    }
}
