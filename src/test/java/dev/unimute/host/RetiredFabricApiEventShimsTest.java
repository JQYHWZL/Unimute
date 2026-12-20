package dev.unimute.host;

import static org.junit.jupiter.api.Assertions.assertInstanceOf;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertTrue;

import dev.unimute.depend.DependencyGraph;
import dev.unimute.depend.DependencySources;
import dev.unimute.failure.FailureKind;
import dev.unimute.ir.UmIr;
import java.util.List;
import org.junit.jupiter.api.Test;

/**
 * 撤掉 Fabric API 垫片之后的两条纪律（本批撤的是 {@code net/fabricmc/fabric/api/**} 下整族 36 个类：
 * {@code api/event/Event}、{@code api/event/EventFactory} 加上 import 它们的那 34 个）。
 *
 * <p><b>为什么撤</b>：Fabric API 由 `fabric-api` 那个独立模组自己提供（用户 2026-12-13 定），
 * 我们同名垫片 = 同一个类两份定义。撤掉之后，装了真 fabric-api 的玩家由模组派发事件。
 *
 * <p>为什么是 36 而不是 2：只撤 {@code Event}/{@code EventFactory} 编译不过——那 34 个类 import 它们。
 * 这 36 个构成最小可编译闭集（撤完 {@code compileJava} 零错误，且 {@code src/main} 里没有别的引用者）。
 *
 * <p>两条用例各钉一件事，缺一条这笔就不算完成：
 *
 * <ol>
 *   <li><b>我们不再提供这些类</b>：编译产物里应当**没有**它们的 class 条目（判据是类加载器资源，
 *       不是「源码里删了」——删源码但产物里还留着旧 class 就会假绿）；</li>
 *   <li><b>声明依赖却没装时带码拒绝</b>：制品写 `depends fabric-api`，而加载集合里没有它 →
 *       `DEPENDENCY_MISSING`（`ENVIRONMENT`，2026-12-20 起是第四档），**不是**运行期 `NoClassDefFoundError`。
 *       这一条正是「撤垫片」与「甩掉可用性」的分界。</li>
 * </ol>
 */
class RetiredFabricApiEventShimsTest {

    /** 本批撤掉的 36 个类（内部名），一个都不许再出现在我们的产物里。 */
    private static final List<String> RETIRED = List.of(
            "net/fabricmc/fabric/api/event/Event",
            "net/fabricmc/fabric/api/event/EventFactory",
            "net/fabricmc/fabric/api/client/command/v2/ClientCommandRegistrationCallback",
            "net/fabricmc/fabric/api/client/event/lifecycle/v1/ClientChunkEvents",
            "net/fabricmc/fabric/api/client/event/lifecycle/v1/ClientEntityEvents",
            "net/fabricmc/fabric/api/client/event/lifecycle/v1/ClientLifecycleEvents",
            "net/fabricmc/fabric/api/client/event/lifecycle/v1/ClientTickEvents",
            "net/fabricmc/fabric/api/client/item/v1/ItemTooltipCallback",
            "net/fabricmc/fabric/api/client/message/v1/ClientReceiveMessageEvents",
            "net/fabricmc/fabric/api/client/networking/v1/C2SPlayChannelEvents",
            "net/fabricmc/fabric/api/client/networking/v1/ClientLoginConnectionEvents",
            "net/fabricmc/fabric/api/client/networking/v1/ClientPlayConnectionEvents",
            "net/fabricmc/fabric/api/client/rendering/v1/HudRenderCallback",
            "net/fabricmc/fabric/api/client/rendering/v1/TooltipComponentCallback",
            "net/fabricmc/fabric/api/client/rendering/v1/WorldRenderEvents",
            "net/fabricmc/fabric/api/client/screen/v1/ScreenEvents",
            "net/fabricmc/fabric/api/client/screen/v1/ScreenKeyboardEvents",
            "net/fabricmc/fabric/api/client/screen/v1/ScreenMouseEvents",
            "net/fabricmc/fabric/api/command/v2/CommandRegistrationCallback",
            "net/fabricmc/fabric/api/event/lifecycle/v1/ServerChunkEvents",
            "net/fabricmc/fabric/api/event/lifecycle/v1/ServerEntityEvents",
            "net/fabricmc/fabric/api/event/lifecycle/v1/ServerLifecycleEvents",
            "net/fabricmc/fabric/api/event/lifecycle/v1/ServerTickEvents",
            "net/fabricmc/fabric/api/event/lifecycle/v1/ServerWorldEvents",
            "net/fabricmc/fabric/api/event/player/AttackBlockCallback",
            "net/fabricmc/fabric/api/event/player/AttackEntityCallback",
            "net/fabricmc/fabric/api/event/player/PlayerBlockBreakEvents",
            "net/fabricmc/fabric/api/event/player/UseBlockCallback",
            "net/fabricmc/fabric/api/event/player/UseEntityCallback",
            "net/fabricmc/fabric/api/event/player/UseItemCallback",
            "net/fabricmc/fabric/api/itemgroup/v1/ItemGroupEvents",
            "net/fabricmc/fabric/api/loot/v2/LootTableEvents",
            "net/fabricmc/fabric/api/networking/v1/EntityTrackingEvents",
            "net/fabricmc/fabric/api/networking/v1/S2CPlayChannelEvents",
            "net/fabricmc/fabric/api/networking/v1/ServerLoginConnectionEvents",
            "net/fabricmc/fabric/api/networking/v1/ServerPlayConnectionEvents");

    @Test
    void theRetiredClassesAreNoLongerInOurBuildOutput() {
        ClassLoader loader = getClass().getClassLoader();
        for (String name : RETIRED) {
            assertNull(
                    loader.getResource(name + ".class"),
                    "这个类已撤出（Fabric API 由模组提供），我们的产物里不许再有它：" + name);
        }
        // 反方向：我们**仍然**提供的那一栏（fabric-loader 面）必须还在，否则这条用例会因为「全删干净了」而假绿。
        assertNotNull(
                loader.getResource("net/fabricmc/api/ModInitializer.class"),
                "撤的是 Fabric API 那一栏；fabric-loader 面仍由我们作答，ModInitializer 必须还在产物里");
    }

    @Test
    void declaringAFabricApiDependencyWithoutItIsACodedRefusal() {
        UmIr.Mod mod = new UmIr.Mod(
                UmIr.VERSION,
                "fabric",
                UmIr.Side.BOTH,
                new UmIr.Artifact("needy.jar", "0".repeat(64), 1L),
                new UmIr.Identity("needy", "1.0.0", "needy", List.of(), List.of()),
                List.of(),
                List.of(),
                List.of(new UmIr.Dependency(
                        "fabric-api",
                        UmIr.DependencyKind.REQUIRED,
                        "*",
                        new UmIr.Origin("fabric", "needy.jar!/fabric.mod.json", "/depends/fabric-api"))),
                List.of());

        DependencyGraph.Verdict verdict = DependencyGraph.resolve(
                        List.of(mod),
                        new DependencySources(
                                DependencySources.loadedOnly(List.of(mod)).candidates(), java.util.Map.of(), true))
                .verdict();

        DependencyGraph.Verdict.Refused refused = (DependencyGraph.Verdict.Refused) verdict;
        assertTrue(
                refused.refusals().get(0).code().equals(DependencyGraph.CODE_DEPENDENCY_MISSING),
                "声明依赖 fabric-api 而集合里没有 → 依赖缺失那枚码，不是运行期 NoClassDefFoundError："
                        + refused.refusals());
        assertTrue(
                refused.refusals().get(0).kind() == FailureKind.ENVIRONMENT,
                "归因是安装侧缺件（它要求的东西没装），既不是我们的加载器缺陷、也不是模组写错："
                        + refused.refusals());
        assertTrue(
                refused.refusals().get(0).detail().contains("fabric-api"),
                "理由必须点名缺的是 fabric-api：" + refused.refusals());
    }

    /**
     * 反例一：{@code fabricloader} 仍由我们作答，声明它而集合里没有**不是**依赖缺失。
     *
     * <p>这是「按前缀猜」最先会踩坏的那一格：{@code fabric-loader} 与 {@code fabric-api} 都以
     * {@code fabric-} 开头，但前者是我们（启动器）自己也提供的身份，后者由独立模组提供。
     */
    @Test
    void fabricLoaderDependencyIsStillAnsweredByThePlatform() {
        DependencyGraph.Verdict verdict = resolveWithOnlyDependency("fabricloader");

        assertTrue(
                verdict instanceof DependencyGraph.Verdict.Accepted,
                "fabricloader 是平台身份、由加载器作答，不许因为集合里没有它就拒：" + verdict);
    }

    /**
     * 反例二：名字像平台的普通模组（{@code fabric-language-kotlin}）不许被当成平台模块放过，
     * 也不许被算成我们的债——缺了就是安装侧没装。
     */
    @Test
    void plainFabricEcosystemModIsNotMistakenForAPlatformModule() {
        DependencyGraph.Verdict verdict = resolveWithOnlyDependency("fabric-language-kotlin");

        DependencyGraph.Verdict.Refused refused = assertInstanceOf(
                DependencyGraph.Verdict.Refused.class,
                verdict,
                "名字以 fabric- 开头的普通模组缺了也必须拒，不许因为名字被当成平台面：" + verdict);
        assertTrue(
                refused.refusals().get(0).code().equals(DependencyGraph.CODE_DEPENDENCY_MISSING),
                "缺的是玩家没装的普通模组 → 依赖缺失：" + refused.refusals());
        assertTrue(
                refused.refusals().get(0).kind() == FailureKind.ENVIRONMENT,
                "归因是安装侧缺件（它要求的东西没装），不是我们的债：" + refused.refusals());
    }

    /**
     * 反例三：{@code forge} / {@code neoforge} 依赖缺了**不拒**，且依据是**身份表**而不是名字前缀。
     *
     * <p>crew 的命名空间三分：Fabric API 由模组提供，<b>Forge / NeoForge 的 API 面由本加载器提供</b>
     * （{@code net/minecraftforge/**}、{@code net/neoforged/**} 是我们垫的），原版由 Minecraft 提供。
     * 所以这两个 id 在 {@code PLATFORM_IDENTITIES} 里按身份作答，缺同名制品不构成缺依赖。
     *
     * <p>不用 {@code forge-*} 前缀作答是有读数的：1.20.1 那 45 件真实制品的 depends/provides 里，
     * 模块 id 只有 {@code forge}（19 处）、{@code neoforge}（1 处）与 {@code forgeconfigapiport}
     * （普通模组，1 处），一条 {@code forge-*} / {@code neoforge-*} 都没有——前缀判据从没被真实输入触发过。
     */
    @Test
    void forgeAndNeoForgeIdentitiesAreAnsweredByTheLoader() {
        for (String id : List.of("forge", "neoforge")) {
            DependencyGraph.Verdict verdict = resolveWithOnlyDependency(id);
            assertTrue(
                    verdict instanceof DependencyGraph.Verdict.Accepted,
                    "Forge / NeoForge 身份由本加载器作答，缺同名制品不是缺依赖：" + id + " → " + verdict);
        }
    }

    /** 一个只声明 {@code dependencyId} 为必需依赖的模组，装载集合里只有它自己。 */    private static DependencyGraph.Verdict resolveWithOnlyDependency(String dependencyId) {
        UmIr.Mod mod = new UmIr.Mod(
                UmIr.VERSION,
                "fabric",
                UmIr.Side.BOTH,
                new UmIr.Artifact("needy.jar", "0".repeat(64), 1L),
                new UmIr.Identity("needy", "1.0.0", "needy", List.of(), List.of()),
                List.of(),
                List.of(),
                List.of(new UmIr.Dependency(
                        dependencyId,
                        UmIr.DependencyKind.REQUIRED,
                        "*",
                        new UmIr.Origin("fabric", "needy.jar!/fabric.mod.json", "/depends/" + dependencyId))),
                List.of());
        return DependencyGraph.resolve(
                        List.of(mod),
                        new DependencySources(
                                DependencySources.loadedOnly(List.of(mod)).candidates(), java.util.Map.of(), true))
                .verdict();
    }
}
