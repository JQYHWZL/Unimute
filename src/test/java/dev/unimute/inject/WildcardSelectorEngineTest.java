package dev.unimute.inject;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;

import dev.unimute.inject.injectAt.TransformFixtures;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.TreeSet;
import org.junit.jupiter.api.Test;
import org.objectweb.asm.Opcodes;

/**
 * 通配选择器在注入侧必须真的展开成「全部命中、全部应用」。
 *
 * <p>上游 {@code MemberInfo} 的 {@code name*} 语义就是该前缀下的全部方法；只挑一条、或者记一条缺口不注入，
 * 都是替模组少做——玩家丢掉的是本来该有的那几处功能，而台账上只留一行「我们没承载」。
 */
class WildcardSelectorEngineTest {

    private static final String HOST_CLASS = "bench.Host";
    private static final String MIXIN_CLASS = "com.example.mixin.RenderMixin";

    @Test
    void prefixWildcardAppliesEveryMatchingMethod() {
        byte[] host = TransformFixtures.classFile(HOST_CLASS, "java/lang/Object", List.of(), List.of(
                new TransformFixtures.MethodSpec("tick", "()V", Opcodes.ACC_PUBLIC, TransformFixtures.EMPTY_VOID),
                new TransformFixtures.MethodSpec("render", "()V", Opcodes.ACC_PUBLIC, TransformFixtures.EMPTY_VOID),
                new TransformFixtures.MethodSpec("render", "(I)V", Opcodes.ACC_PUBLIC, TransformFixtures.EMPTY_VOID),
                new TransformFixtures.MethodSpec("renderAll", "()V", Opcodes.ACC_PUBLIC, TransformFixtures.EMPTY_VOID)));

        InjectionEngine.Outcome outcome = InjectionEngine.applyPerSource(
                List.of(new InjectionEngine.MixinSource(MIXIN_CLASS, MixinFixture.of(MIXIN_CLASS)
                        .targets(HOST_CLASS)
                        .handler("onRender", "()V", Opcodes.ACC_PUBLIC | Opcodes.ACC_STATIC, MixinFixture.INJECT,
                                elements -> elements.selectors("render*").at("HEAD"))
                        .build(), 0)),
                InjectionEngine.Targets.ofHosts(Map.of(HOST_CLASS.replace('.', '/'), host)));

        assertTrue(outcome.transformedClasses().containsKey(HOST_CLASS.replace('.', '/')),
                "三条命中都要真的写进字节码：" + outcome.ledger());
        Set<String> applied = new TreeSet<>(outcome.of(InjectionEngine.Status.APPLIED).stream()
                .map(InjectionEngine.LedgerEntry::targetMember)
                .toList());
        assertEquals(new TreeSet<>(List.of("render()V", "render(I)V")), applied,
                "`render*` 命中名为 render 的全部重载；renderAll 名字不同，不在命中里：" + outcome.ledger());
        assertTrue(outcome.complete(), "没有拒绝与缺口时台账才算把话说完：" + outcome.ledger());
    }

    @Test
    void plusQuantifierWithZeroMatchesIsAModSideFailure() {
        byte[] host = TransformFixtures.host("tick", "()V", TransformFixtures.EMPTY_VOID);

        InjectionEngine.Outcome outcome = InjectionEngine.applyPerSource(
                List.of(new InjectionEngine.MixinSource(MIXIN_CLASS, MixinFixture.of(MIXIN_CLASS)
                        .targets(HOST_CLASS)
                        .handler("onRender", "()V", Opcodes.ACC_PUBLIC | Opcodes.ACC_STATIC, MixinFixture.INJECT,
                                elements -> elements.selectors("render+").at("HEAD"))
                        .build(), 0)),
                InjectionEngine.Targets.ofHosts(Map.of(HOST_CLASS.replace('.', '/'), host)));

        assertTrue(outcome.transformedClasses().isEmpty(), "零命中不许返回半成品字节");
        List<String> codes = outcome.of(InjectionEngine.Status.REFUSED).stream()
                .map(InjectionEngine.LedgerEntry::code)
                .toList();
        // 台账码走 InjectionEngine.ledgerCodeOf：拒绝码 TARGET_METHOD_ABSENT 在台账里登记成
        // LedgerCodes.TARGET_MEMBER_UNRESOLVED（同一条事实的台账写法），断言按台账读。
        assertTrue(codes.contains(LedgerCodes.TARGET_MEMBER_UNRESOLVED),
                "量词 + 要求至少一处，零命中是模组侧不成立：" + outcome.ledger());
    }

    @Test
    void starQuantifierWithZeroMatchesIsSkippedNotRefused() {
        byte[] host = TransformFixtures.host("tick", "()V", TransformFixtures.EMPTY_VOID);

        InjectionEngine.Outcome outcome = InjectionEngine.applyPerSource(
                List.of(new InjectionEngine.MixinSource(MIXIN_CLASS, MixinFixture.of(MIXIN_CLASS)
                        .targets(HOST_CLASS)
                        .handler("onRender", "()V", Opcodes.ACC_PUBLIC | Opcodes.ACC_STATIC, MixinFixture.INJECT,
                                elements -> elements.selectors("render*").at("HEAD"))
                        .build(), 0)),
                InjectionEngine.Targets.ofHosts(Map.of(HOST_CLASS.replace('.', '/'), host)));

        assertTrue(outcome.of(InjectionEngine.Status.REFUSED).isEmpty(),
                "量词 * 允许零命中，不许把合法形态判成模组写坏：" + outcome.ledger());
        assertTrue(outcome.of(InjectionEngine.Status.SKIPPED).stream()
                        .anyMatch(entry -> "TARGET_METHOD_ABSENT".equals(entry.code())),
                "零命中必须在台账上留下跳过行，不许静默少做：" + outcome.ledger());
    }
}
