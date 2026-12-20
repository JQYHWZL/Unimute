package dev.unimute.depend;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertInstanceOf;
import static org.junit.jupiter.api.Assertions.assertTrue;

import dev.unimute.failure.Attribution;
import dev.unimute.failure.FailureKind;
import dev.unimute.failure.LoadRefusal;
import dev.unimute.ir.UmIr;
import java.util.List;
import org.junit.jupiter.api.Test;

/**
 * 素材不全（{@code inventory=incomplete}）这一档**不许记在模组头上**。
 *
 * <p>文件名的来由与含义：{@code records/round20/decision-2001.json}（DEC-2001，已冻结、`records/**` 只增不改）
 * 的 {@code supersedes} 指明这条旧口径就在本文件里，所以<b>这个路径必须继续存在</b>。类名里的
 * {@code doesNotRefuse} 说的是「不以模组缺陷的名义拒绝」，不是「不拒绝」：2026-12-20 之后这一档的结局
 * 从「继续加载」改成了「拒绝启动」（必需依赖缺失一律拒绝），但**归因没变**——它是加载器的视野缺口。
 *
 * <p>两个相邻的口径各有归属，本文件不重复它们：
 * <ul>
 *   <li>「素材不全 vs 素材完整」两档的对照在 {@code DependencyMaterialCompletenessTest}；</li>
 *   <li>「改 providedIds 不改平台表」在 {@code PlatformIdentityDependencyTest}。</li>
 * </ul>
 *
 * <p>这里钉的是判决<b>落账</b>的那一半：归因必须是「可脱离任何模组复现的加载器缺陷」，
 * 否则同一个「找不到」会被统计成玩家的安装问题（或模组缺陷），而那是最贵的一类误判。
 */
class InventoryIncompleteDoesNotRefuseTest {

    private static final String MISSING = "hostprovided";

    @Test
    void incompleteMaterialRefusalIsChargedToTheLoaderNotToTheMod() {
        UmIr.Mod mod = mod("s5probe", MISSING);

        DependencyGraph.Verdict.Refused refused = assertInstanceOf(
                DependencyGraph.Verdict.Refused.class,
                DependencyGraph.evaluate(List.of(mod)),
                "素材不全时「找不到」只能说明我们没看全，不许放行：这条例外已经作废");

        assertEquals(1, refused.refusals().size(), "一次落空就是一条拒绝记录，不许按依赖条数各记一遍");
        LoadRefusal refusal = refused.refusals().get(0);
        assertEquals(DependencyGraph.CODE_DEPENDENCY_UNRESOLVABLE, refusal.code(),
                "码要说「我们查不到」，不是「玩家没装」：" + refusal);
        assertEquals(FailureKind.LOADER_DEFECT, refusal.kind(), "性质是我方债：" + refusal);
        assertTrue(refusal.detail().startsWith("inventory=incomplete"),
                "理由行必须以这个事实开头，读的人才分得清这一条的前提：" + refusal.detail());

        Attribution.LoaderInternal attribution = assertInstanceOf(
                Attribution.LoaderInternal.class,
                refusal.attribution(),
                "归因必须是加载器内部：素材被判成不全与任何一件制品都无关：" + refusal);
        assertTrue(attribution.reproducibleWithoutAnyMod(),
                "这一档必须标成「不带任何模组也能复现」——它不是某件制品的行为：" + attribution);
        assertTrue(refusal.detail().contains("加载器的接线缺口"),
                "理由要明说这是接线缺口，否则读的人会去补模组：" + refusal.detail());
    }

    private static UmIr.Mod mod(String id, String dependencyId) {
        return new UmIr.Mod(
                UmIr.VERSION,
                "fabric",
                UmIr.Side.BOTH,
                new UmIr.Artifact(id + ".jar", "0".repeat(64), 1L),
                new UmIr.Identity(id, "1.0.0", id, List.of(), List.of()),
                List.of(),
                List.of(),
                List.of(new UmIr.Dependency(
                        dependencyId,
                        UmIr.DependencyKind.REQUIRED,
                        "*",
                        new UmIr.Origin("fabric", "fabric.mod.json", "/depends/" + dependencyId))),
                List.of());
    }
}
