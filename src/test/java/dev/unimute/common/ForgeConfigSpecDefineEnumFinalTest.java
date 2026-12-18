package dev.unimute.common;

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
 * 配置模组就覆写不了，运行期是 {@code VerifyError}（不是编译期：模组是按上游编译的）。
 *
 * <p>事故（2026-12-18，{@code reports/upstream-static-audit.md} 第三条）：`Builder#defineEnum` 的四个
 * varargs 重载我们写了 {@code final}，上游 20 个 {@code defineEnum} **一个 final 都没有**；
 * 语料里这 4 个重载被引用 6×4 次，配置模组普遍覆写 {@code defineEnum}。
 *
 * <p><b>为什么用 ASM 读 class 文件而不是反射</b>：`ForgeConfigSpec.Builder` 的成员签名引用了
 * `commons-lang3` 的 `Pair`，而它在主源里是 `compileOnly`——测试运行期加载这个类会先撞
 * `NoClassDefFoundError: org/apache/commons/lang3/tuple/Pair`，那时测的是「类加载失败」，不是「有没有 final」。
 * 直接读 `build/classes/java/main` 里的字节码，判据才是编译器实际产出的那份产物。
 *
 * <p>判据两个方向：{@code defineEnum} 的全部重载都不许 final；同时用一个已知带 final 的方法做对照，
 * 证明「这条判据看得见 final」——否则断言可能一直是常量。
 */
class ForgeConfigSpecDefineEnumFinalTest {

    private static final String OWNER = "net/minecraftforge/common/ForgeConfigSpec$Builder";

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
    void reflectionCanSeeFinalAtAll() throws Exception {
        List<MethodFacts> methods = methodsOf("test", "dev/unimute/common/ForgeConfigSpecDefineEnumFinalTest$FinalControl");
        MethodFacts control = methods.stream()
                .filter(m -> m.name().equals("finalMethod"))
                .findFirst()
                .orElseThrow();
        assertTrue(control.isFinal(), "判据看不见 final 的话下面那条断言恒真——先证明这条判据有效");
    }

    @Test
    void noDefineEnumOverloadIsFinal() throws Exception {
        List<MethodFacts> overloads = methodsOf("main", OWNER).stream()
                .filter(m -> m.name().equals("defineEnum"))
                .toList();
        assertFalse(overloads.isEmpty(), "一个 defineEnum 都没找到：判据输入错了（不是「都合格」）");
        List<String> offenders = overloads.stream()
                .filter(MethodFacts::isFinal)
                .map(m -> m.name() + m.descriptor())
                .toList();
        assertEquals(List.of(), offenders,
                "这些 defineEnum 重载被我们加了 final；上游 20 个重载一个 final 都没有，"
                        + "配置模组覆写它会在运行期踩 VerifyError");
    }

    /** 对照类：这个方法带 final，判据必须看得见。 */
    static final class FinalControl {

        final void finalMethod() {
        }
    }
}
