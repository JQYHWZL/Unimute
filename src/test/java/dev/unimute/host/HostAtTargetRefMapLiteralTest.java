package dev.unimute.host;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;

import dev.unimute.convert.RefMap;
import dev.unimute.inject.TargetNameTranslation;
import dev.unimute.inject.injectAt.AtTarget;
import dev.unimute.preflight.host.MappingProfile;
import java.nio.charset.StandardCharsets;
import java.util.Map;
import java.util.Optional;
import org.junit.jupiter.api.Test;

/**
 * {@code @At} 落点必须按 refmap 的三段（owner + 名字 + 描述符）翻，而且 owner 要用 refmap 声明的那个。
 *
 * <p><b>为什么这条用例存在</b>：fabric-api 在装配阶段崩过一次（阻断级，不是带码拒绝）——
 * {@code IllegalArgumentException: atTarget.name 不是合法的方法名:
 * method_7926(Lnet/minecraft/class_1304;)Lcom/google/common/collect/Multimap;}，栈第一帧是
 * {@code injectAt/AtTarget.<init>}，调用点是 {@code inject/ParseContext.java:76}。真因不是制品坏：
 * refmap 的值是<b>整条目标字面量</b>，成员名那一层把它原样当成「名字」交回，落点构造函数按合法方法名
 * 一校验就抛了。制品原样（fabric-api-0.92.2+1.20.1.jar 内嵌 fabric-item-api-v1 的 refmap）：

 * <pre>
 * "getAttributeModifiers": "Lnet/minecraft/class_1799;method_7926(Lnet/minecraft/class_1304;)Lcom/google/common/collect/Multimap;"
 * </pre>
 *
 * <p>同一条注解原文（javap 读 {@code ItemStackMixin}）写的是另一套命名空间：
 * {@code @At(value="INVOKE", target="Lnet/minecraft/item/Item;getAttributeModifiers(Lnet/minecraft/entity/EquipmentSlot;)Lcom/google/common/collect/Multimap;")}。
 * 所以这条用例钉两件事，缺一条这个修法就不成立：
 *
 * <ol>
 *   <li>名字要拆成裸名 {@code method_7926}，描述符要换成 refmap 那份 {@code (…class_1304…)…}；</li>
 *   <li>owner 要换成 refmap 声明的 {@code class_1799}——注解写的是 {@code Item}，只换名字不看 owner 时
 *       落点照样「合法」，只是宿主里一条都对不上：崩溃会被换成更难查的「注入点一处都没匹配」。</li>
 * </ol>
 */
class HostAtTargetRefMapLiteralTest {

    private static final String MIXIN = "net/fabricmc/fabric/mixin/item/ItemStackMixin";
    private static final String DECLARED_OWNER = "net/minecraft/class_1799";
    private static final String MEMBER = "getAttributeModifiers";
    private static final String ANNOTATED_DESCRIPTOR =
            "(Lnet/minecraft/entity/EquipmentSlot;)Lcom/google/common/collect/Multimap;";
    private static final String EXPECTED_TARGET = "Lnet/minecraft/class_1799;method_7926"
            + "(Lnet/minecraft/class_1304;)Lcom/google/common/collect/Multimap;";

    @Test
    void theWholeRefMapLiteralIsSplitIntoOwnerNameAndDescriptor() throws Exception {
        TargetNameTranslation translation = translation();

        Optional<AtTarget> target = translation.translateAtTarget(
                MIXIN, DECLARED_OWNER, MEMBER, ANNOTATED_DESCRIPTOR);

        assertTrue(target.isPresent(), "refmap 里有这一条：落点必须翻出来，不是「这一处我不翻」");
        assertEquals(EXPECTED_TARGET, target.get().describe(),
                "三段一起翻：owner=class_1799、name=method_7926、描述符取 refmap 那份（宿主命名空间）");
        assertEquals("method_7926", target.get().name(), "名字是裸名，不许把描述符粘在名字上");
        assertEquals("(Lnet/minecraft/class_1304;)Lcom/google/common/collect/Multimap;",
                target.get().descriptor(), "描述符来自 refmap 的值，不是注解原文那份");
    }

    @Test
    void theNameOnlyEntryPointNeverReturnsADescriptorGluedToTheName() throws Exception {
        TargetNameTranslation translation = translation();

        Optional<String> name = translation.translateMemberName(
                MIXIN, DECLARED_OWNER, MEMBER, ANNOTATED_DESCRIPTOR);

        assertEquals(Optional.of("method_7926"), name,
                "translateMemberName 的契约是「进名字、出名字」：调用方拿到它会再拼一次描述符，"
                        + "粘着描述符回来就会拼出不存在的成员（真实事故里它先炸在 @At 落点的构造函数上）");
    }

    /** 只有这一条 refmap 的真实翻译：宿主类表里放两个类，够 `translate` 把 owner 判成「已在宿主命名空间」。 */
    private static TargetNameTranslation translation() throws Exception {
        RefMap map = RefMap.parse(
                """
                { "mappings": { "%s": { "%s": "%s" } } }
                """.formatted(MIXIN, MEMBER, EXPECTED_TARGET).getBytes(StandardCharsets.UTF_8),
                Optional.empty(),
                MappingProfile.minecraft1201());
        return HostNamespaceTranslation.forHost(
                Map.of(DECLARED_OWNER, new byte[0], "net/minecraft/class_1792", new byte[0]),
                Map.of(MIXIN, map));
    }
}
