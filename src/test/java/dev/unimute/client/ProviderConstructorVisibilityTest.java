package dev.unimute.client;

import static org.junit.jupiter.api.Assertions.assertEquals;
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
 * 数据生成 provider 的构造器必须像上游一样是 {@code public}——模组要 {@code new} 它。
 *
 * <p>事故（2026-12-18，{@code reports/upstream-static-audit.md} 第四条）：`BlockStateProvider` 与
 * `ItemModelProvider` 的构造器我们写成 {@code protected}，上游是
 * {@code public (PackOutput, String, ExistingFileHelper)}。后果不是我们崩，而是**模组根本 {@code new} 不出来**
 * ——它们在自己的 {@code DataProvider} 里直接构造这两个 provider。
 *
 * <p><b>为什么用 ASM 读 class 文件</b>：构造器参数里有 {@code class_7784}（原版类型），测试运行期加载这个类
 * 会先撞 {@code NoClassDefFoundError}，那时测的是类加载失败而不是可见性。直接读
 * {@code build/classes/java/main} 里的字节码，判据输入就是编译器实际产出的那份产物。
 *
 * <p>判据两个方向：两个构造器**必须是 public**；另用一个 {@code protected} 的对照构造器证明这条判据
 * 分得清 public 与 protected（否则可能是常量）。
 */
class ProviderConstructorVisibilityTest {

    private record MethodFacts(String name, String descriptor, int access) {
        boolean isPublic() {
            return (access & Opcodes.ACC_PUBLIC) != 0;
        }

        boolean isProtected() {
            return (access & Opcodes.ACC_PROTECTED) != 0;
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

    private static MethodFacts constructorOf(String internalName) throws Exception {
        return methodsOf("main", internalName).stream()
                .filter(m -> m.name().equals("<init>"))
                .filter(m -> m.descriptor().startsWith("(Lnet/minecraft/"))
                .findFirst()
                .orElseThrow(() -> new AssertionError("没找到构造器: " + internalName));
    }

    @Test
    void blockStateProviderConstructorIsPublic() throws Exception {
        MethodFacts ctor = constructorOf("net/minecraftforge/client/model/generators/BlockStateProvider");
        assertTrue(ctor.isPublic(), "BlockStateProvider 的三个参数构造器必须是 public（上游就是 public）：模组要 new 它");
    }

    @Test
    void itemModelProviderConstructorIsPublic() throws Exception {
        MethodFacts ctor = constructorOf("net/minecraftforge/client/model/generators/ItemModelProvider");
        assertTrue(ctor.isPublic(), "ItemModelProvider 的三个参数构造器必须是 public（上游就是 public）：模组要 new 它");
    }

    @Test
    void theJudgementCanTellProtectedFromPublic() throws Exception {
        MethodFacts control = methodsOf("test", "dev/unimute/client/ProviderConstructorVisibilityTest$ProtectedControl")
                .stream()
                .filter(m -> m.name().equals("<init>") && m.isProtected())
                .findFirst()
                .orElseThrow();
        assertEquals(true, control.isProtected(), "对照构造器应该是 protected");
        assertEquals(false, control.isPublic(), "判据必须分得清 protected 与 public，否则上面两条是常量");
    }

    /** 对照：这个构造器是 protected。 */
    static class ProtectedControl {

        protected ProtectedControl() {
        }
    }
}
