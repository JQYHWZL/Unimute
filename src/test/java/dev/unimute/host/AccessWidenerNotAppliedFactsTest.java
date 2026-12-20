package dev.unimute.host;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;

import dev.unimute.ir.UmIr;
import java.util.List;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.Test;
import org.objectweb.asm.ClassWriter;
import org.objectweb.asm.Opcodes;

/**
 * 一条 AW 声明**没落到字节上**时必须留一行事实，不许静默原样返回。
 *
 * <p>上游语义：access widener 只对**声明点名的那些类**生效，不在集合里的类原样返回字节。我们照做——
 * 但「原样返回」本身是对的，**一条声明没生效**不是。三种成因的修法完全不同，而折成一个
 * {@code unmatched-declarations=N} 之后它们在日志里长得一样：
 *
 * <ul>
 *   <li>{@code target-class-not-in-load}：这个类本次根本没被定义过（命名空间不符，或它在别处）；</li>
 *   <li>{@code member-absent}：类到了、声明的那种成员不在这一类里（名字拼错、版本差异）；</li>
 *   <li>{@code already-wide}：命中了、目标本来就够宽——<b>不算缺口</b>，不许进这份清单。</li>
 * </ul>
 *
 * <p>只做「有事实行」这一条是不够的：那样 {@code notApplied()} 可以退化成「把每条声明都列一遍」。
 * 所以这里两个方向都钉：该列的必须列且理由正确，不该列的（命中了的、本来就宽的）一条都不许出现。
 */
class AccessWidenerNotAppliedFactsTest {

    private static final String OWNER = "probe/FactsProbe";
    private static final String ABSENT_OWNER = "probe/NeverDefinedProbe";

    @AfterEach
    void clear() {
        AccessWidenerEngine.reset();
    }

    @Test
    void everyDeclarationWithoutEffectGetsOneFactLineWithItsOwnReason() {
        AccessWidenerEngine.install(List.of(new UmIr.AccessWidener(
                "META-INF/probe.accesswidener",
                List.of(
                        declaration("secretLjava/lang/String;"),
                        declaration("noSuchMember:I"),
                        new UmIr.AccessWidenerDeclaration(
                                UmIr.AccessModifier.ACCESSIBLE,
                                UmIr.AccessTargetKind.FIELD,
                                ABSENT_OWNER + "#field:I",
                                false)))));

        AccessWidenerEngine.apply(OWNER, probeClass());

        List<String> facts = AccessWidenerEngine.notApplied();
        assertEquals(2, facts.size(),
                "只有「没生效」的两条该出现；命中的那条不许出现: " + facts);
        assertTrue(
                facts.get(0).endsWith("reason=member-absent") && facts.get(0).contains("#noSuchMember:I")
                        || facts.get(1).endsWith("reason=member-absent") && facts.get(1).contains("#noSuchMember:I"),
                "类到了、成员不在这一类里 ⇒ member-absent: " + facts);
        assertTrue(facts.stream().anyMatch(fact -> fact.contains(ABSENT_OWNER) && fact.endsWith(
                        "reason=target-class-not-in-load")),
                "类根本没被我们定义过 ⇒ target-class-not-in-load（与成员缺失分开）: " + facts);
        assertTrue(facts.stream().noneMatch(fact -> fact.contains("#secret")),
                "命中的那条已经落到字节上了，不许出现在「没生效」清单里: " + facts);
        facts.forEach(fact -> assertTrue(fact.startsWith("access-widener not-applied target="),
                "一行一条、字段名固定，脚本才读得到: " + fact));
    }

    /** 命中了、而且本来就够宽：既不是缺口、也不许进清单——否则每一件用 AW 的正常模组都会背上债。 */
    @Test
    void alreadyWideTargetIsNotReportedAsNotApplied() {
        AccessWidenerEngine.install(List.of(new UmIr.AccessWidener(
                "META-INF/probe.accesswidener",
                List.of(declaration("visibleLjava/lang/String;")))));

        AccessWidenerEngine.apply(OWNER, alreadyWideClass());

        assertTrue(AccessWidenerEngine.notApplied().isEmpty(),
                "目标本来就是 public 时这一条已经生效（幂等），不许记成缺口: " + AccessWidenerEngine.notApplied());
    }

    private static UmIr.AccessWidenerDeclaration declaration(String member) {
        return new UmIr.AccessWidenerDeclaration(
                UmIr.AccessModifier.ACCESSIBLE, UmIr.AccessTargetKind.FIELD, OWNER + "#" + member, false);
    }

    /** 私有字段 {@code secret}：声明命中的就是它。 */
    private static byte[] probeClass() {
        ClassWriter writer = new ClassWriter(0);
        writer.visit(Opcodes.V17, Opcodes.ACC_PUBLIC, OWNER, null, "java/lang/Object", null);
        writer.visitField(Opcodes.ACC_PRIVATE, "secret", "Ljava/lang/String;", null, null).visitEnd();
        writer.visitEnd();
        return writer.toByteArray();
    }

    /** 同一个类，字段已是 public：命中但无需改位。 */
    private static byte[] alreadyWideClass() {
        ClassWriter writer = new ClassWriter(0);
        writer.visit(Opcodes.V17, Opcodes.ACC_PUBLIC, OWNER, null, "java/lang/Object", null);
        writer.visitField(Opcodes.ACC_PUBLIC, "visible", "Ljava/lang/String;", null, null).visitEnd();
        writer.visitEnd();
        return writer.toByteArray();
    }
}
