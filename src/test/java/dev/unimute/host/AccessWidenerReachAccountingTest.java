package dev.unimute.host;

import static org.junit.jupiter.api.Assertions.assertTrue;

import dev.unimute.ir.UmIr;
import java.util.List;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.Test;
import org.objectweb.asm.ClassWriter;
import org.objectweb.asm.Opcodes;

/**
 * AW 记账里的 {@code reached}：把「这条路径没走到」与「走到了但没有可改的位」分开。
 *
 * <p>为什么需要这一条：{@code declared>0 且 applied=0} 有两种完全不同的原因，而在旧的自证行里长得一模一样——
 *
 * <ol>
 *   <li><b>没走到</b>：{@code apply} 从未被这个类调用（安装晚于类定义，或该类走了别的加载路径）；</li>
 *   <li><b>走到了但没有可改的位</b>：声明命中了，字节里那个成员本来就不需要放宽。</li>
 * </ol>
 *
 * <p>判据就是这里的两个方向：计划里有的类进 {@code apply} 必须让 {@code reached} 涨，计划里没有的类不许涨。
 * 只有一条的话（比如只验「涨」），{@code reached} 可以退化成「每次 apply 都涨」而没人发现。
 */
class AccessWidenerReachAccountingTest {

    private static final String OWNER = "probe/ReachProbe";

    @AfterEach
    void clear() {
        AccessWidenerEngine.reset();
    }

    @Test
    void reachedSeparatesNotOnThisPathFromNothingToWiden() {
        AccessWidenerEngine.install(List.of(new UmIr.AccessWidener(
                "META-INF/probe.accesswidener",
                List.of(new UmIr.AccessWidenerDeclaration(
                        UmIr.AccessModifier.ACCESSIBLE,
                        UmIr.AccessTargetKind.FIELD,
                        OWNER + "#secretLjava/lang/String;",
                        false)))));

        // 计划里有的类：reached 必须涨（说明这条路径真的走到了）。
        AccessWidenerEngine.apply(OWNER, probeClass());
        assertTrue(AccessWidenerEngine.summary("test").contains("reached=1"),
                "走到 apply 的带声明类必须记进 reached：" + AccessWidenerEngine.summary("test"));
        // 计划里没有的类：reached 不涨（不把「没走这条路」混进「没声明」）。
        AccessWidenerEngine.apply("probe/Unrelated", probeClass());
        assertTrue(AccessWidenerEngine.summary("test").contains("reached=1"),
                "没声明的类不该让 reached 涨：" + AccessWidenerEngine.summary("test"));
    }

    /** 一个最小类：私有字段 {@code secret}——声明命中的就是它。 */
    private static byte[] probeClass() {
        ClassWriter writer = new ClassWriter(0);
        writer.visit(Opcodes.V17, Opcodes.ACC_PUBLIC, OWNER, null, "java/lang/Object", null);
        writer.visitField(Opcodes.ACC_PRIVATE, "secret", "Ljava/lang/String;", null, null).visitEnd();
        writer.visitEnd();
        return writer.toByteArray();
    }
}
