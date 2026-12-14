package dev.unimute.convert;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertInstanceOf;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.nio.charset.StandardCharsets;
import org.junit.jupiter.api.Test;

/**
 * 裸名选择器按**制品自己的 refmap** 投影：三态各归各的，不许折成一个「成员不存在」。
 *
 * <p>现场（`run 49326541171` / head `afd69fed`，`fabric-api-0.92.12+1.20.1.jar.detail.txt` 第 268/269 行）：
 * `@Inject(method = "tick")` 被记成 `TARGET_MEMBER_UNRESOLVED`「在 class_3218 的成员表里没有任何同名方法」，
 * 而同一件制品的 refmap 里就写着 `"tick": "Lnet/minecraft/class_3218;method_18765(...)V"` —— 我们没投影，
 * 却把结论写成了模组的错。同形态在语料里 456 条 / 17 件。
 *
 * <p>三个方向各一条用例：
 *
 * <ol>
 *   <li>refmap 有 → {@code Projected}，成员就是那条 {@code method_18765(…)}；</li>
 *   <li>refmap 里没有这个名字 → {@code NotCovered}（我们的债，不是模组写错）；</li>
 *   <li>refmap 有但声明在别的类上 → {@code ForeignOwner}（不投影，但必须可见）。</li>
 * </ol>
 *
 * <p><b>证伪形态</b>：把 refmap 里 {@code tick} 那一条删掉，第 1 条必须变成第 2 条——证明修的是「按 refmap 投影」，
 * 不是「按名字硬猜」。refmap 不是免检通行证：它指向的成员在类里真没有时，仍由下游按成员表拒绝。
 */
class RefMapBareNameProjectionTest {

    private static final String MIXIN = "net/fabricmc/fabric/mixin/event/lifecycle/ServerWorldMixin";
    private static final String TARGET = "net/minecraft/class_3218";

    /** 真实 refmap 的形态：键是混合类（点分），值带 {@code Lowner;name(desc)} 全量描述符。 */
    private static RefMap refMap(String tickValue) throws Exception {
        String json = "{\"mappings\":{\"" + MIXIN.replace('/', '.') + "\":{\"startWorldTick\":\""
                + "Lnet/minecraft/class_3218;method_39252(Lnet/minecraft/class_3218;)V\",\"tick\":\"" + tickValue
                + "\"}}}";
        return RefMap.parse(json.getBytes(StandardCharsets.UTF_8));
    }

    @Test
    void aBareNameCoveredByTheArtifactsRefMapIsProjected() throws Exception {
        RefMap map = refMap("Lnet/minecraft/class_3218;method_18765(Ljava/util/function/BooleanSupplier;)V");

        RefMap.BareProjection projection = map.projectBareName(MIXIN, TARGET, "tick");

        RefMap.BareProjection.Projected projected =
                assertInstanceOf(RefMap.BareProjection.Projected.class, projection, projection::toString);
        assertEquals(TARGET, projected.ownerClass());
        assertTrue(
                projected.member().startsWith("method_18765("),
                () -> "投影结果必须是 refmap 里那条宿主成员：" + projected.member());
    }

    /**
     * 证伪形态：删掉 refmap 里 {@code tick} → 不再是 {@code Projected}，而是「refmap 没覆盖」。
     *
     * <p>这一条同时钉住「不许按名字硬猜」：若实现退化成「名字不在 refmap 里就放过」，这里会变成通过类而不是
     * {@code NotCovered}。
     */
    @Test
    void aBareNameMissingFromTheRefMapIsNotCovered() throws Exception {
        RefMap map = refMap("Lnet/minecraft/class_3218;method_18765(Ljava/util/function/BooleanSupplier;)V");

        RefMap.BareProjection projection = map.projectBareName(MIXIN, TARGET, "endWorldTick");

        RefMap.BareProjection.NotCovered missing =
                assertInstanceOf(RefMap.BareProjection.NotCovered.class, projection, projection::toString);
        assertEquals("endWorldTick", missing.name());
    }

    /** 混合类的两种键写法（内部名 / 点分）都要能查到同一条——refmap 的 JSON 键没有统一形态。 */
    @Test
    void theMixinKeyIsLookedUpInBothSpellings() throws Exception {
        RefMap map = refMap("Lnet/minecraft/class_3218;method_18765(Ljava/util/function/BooleanSupplier;)V");

        assertInstanceOf(
                RefMap.BareProjection.Projected.class, map.projectBareName(MIXIN, TARGET, "tick"), "点分键");
        assertInstanceOf(
                RefMap.BareProjection.Projected.class,
                map.projectBareName(MIXIN.replace('/', '.'), TARGET, "tick"),
                "内部名键");
    }

    /** refmap 说这条属于别的类：不投影，且必须能被读的人看见（调用方据此落一行）。 */
    @Test
    void aBareNameDeclaredOnAnotherClassIsForeignOwner() throws Exception {
        RefMap map = refMap("Lnet/minecraft/class_1132;method_3748(Z)V");

        RefMap.BareProjection projection = map.projectBareName(MIXIN, TARGET, "tick");

        RefMap.BareProjection.ForeignOwner foreign =
                assertInstanceOf(RefMap.BareProjection.ForeignOwner.class, projection, projection::toString);
        assertEquals("net/minecraft/class_1132", foreign.ownerClass(), "要带上 refmap 声明的那个类，读的人才查得出来");
    }
}
