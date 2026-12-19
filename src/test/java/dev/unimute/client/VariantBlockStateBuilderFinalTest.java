package dev.unimute.client;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.io.InputStream;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.List;
import org.junit.jupiter.api.Test;
import org.objectweb.asm.ClassReader;
import org.objectweb.asm.ClassVisitor;
import org.objectweb.asm.MethodVisitor;
import org.objectweb.asm.Opcodes;

/**
 * 垫片成员**不许被我们自己加 {@code final}**——上游没有 {@code final} 的方法被我们封住，
 * 模组覆写它就在运行期踩 {@code VerifyError}（模组是按上游编译的，编译期看不见）。
 *
 * <p>事故（2026-12-18，{@code reports/upstream-static-audit.md} §2.2 第 4 行，语料引用 10 次）：
 * `VariantBlockStateBuilder#forAllStatesExcept` 我们写成 {@code public final}，上游是 {@code public}。
 * 连带那条 {@code @SafeVarargs} 也必须去掉——Java 只允许 final/static/private 方法带它，上游同样没有。
 *
 * <p><b>为什么用 ASM</b>：该类的成员签名引用原版类型（{@code class_2769}），测试运行期加载会先撞
 * {@code NoClassDefFoundError}，那时测的是类加载失败而不是修饰符。读 {@code build/classes/java/main}
 * 里的字节码，判据输入就是编译器实际产出的那份产物。
 *
 * <p>判据两个方向：该方法不许 {@code final}；用带 {@code final} 的对照方法证明判据看得见 {@code final}。
 */
class VariantBlockStateBuilderFinalTest {

    private static final String OWNER =
            "net/minecraftforge/client/model/generators/VariantBlockStateBuilder";

    private record MethodFacts(String name, String descriptor, int access) {
        boolean isFinal() {
            return (access & Opcodes.ACC_FINAL) != 0;
        }
    }

    private static List<MethodFacts> methodsOf(String sourceset, String internalName) throws Exception {
        Path file = Path.of("build", "classes", "java", sourceset, internalName + ".class");
        assertTrue(Files.exists(file), "找不到编译产物: " + file + "（先跑 compileJava）");
        try (InputStream in = Files.newInputStream(file)) {
            List<MethodFacts> found = new ArrayList<>();
            new ClassReader(in).accept(new ClassVisitor(Opcodes.ASM9) {
                @Override
                public MethodVisitor visitMethod(int access, String name, String descriptor,
                        String signature, String[] exceptions) {
                    found.add(new MethodFacts(name, descriptor, access));
                    return null;
                }
            }, ClassReader.SKIP_CODE);
            return found;
        }
    }

    @Test
    void theJudgementCanSeeFinalAtAll() throws Exception {
        MethodFacts control = methodsOf("test",
                "dev/unimute/client/VariantBlockStateBuilderFinalTest$FinalControl")
                .stream()
                .filter(m -> m.name().equals("finalMethod"))
                .findFirst()
                .orElseThrow();
        assertTrue(control.isFinal(), "判据看不见 final 的话下面那条断言恒真——先证明这条判据有效");
    }

    @Test
    void forAllStatesExceptIsNotFinal() throws Exception {
        List<MethodFacts> overloads = methodsOf("main", OWNER).stream()
                .filter(m -> m.name().equals("forAllStatesExcept"))
                .toList();
        assertFalse(overloads.isEmpty(), "一个 forAllStatesExcept 都没找到：判据输入错了（不是「都合格」）");
        List<String> offenders = overloads.stream()
                .filter(MethodFacts::isFinal)
                .map(m -> m.name() + m.descriptor())
                .toList();
        assertEquals(List.of(), offenders,
                "forAllStatesExcept 被我们加了 final；上游是 public 非 final，"
                        + "模组覆写它会在运行期踩 VerifyError（语料引用 10 次）");
    }

    /** 对照类：这个方法带 final，判据必须看得见。 */
    static final class FinalControl {

        final void finalMethod() {
        }
    }
}
