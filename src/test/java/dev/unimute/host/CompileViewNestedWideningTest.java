package dev.unimute.host;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;
import org.objectweb.asm.ClassReader;
import org.objectweb.asm.ClassVisitor;
import org.objectweb.asm.ClassWriter;
import org.objectweb.asm.Opcodes;

/**
 * 放宽**嵌套类**必须同时改外层那份字节的 {@code InnerClasses} 条目。
 *
 * <p>181 的判决性实验：只把外层 {@code class_778} 的 {@code InnerClasses} 里 {@code class_780} 那条
 * 的 {@code inner_class_access_flags} 由 {@code 0x000a} 改成 {@code 0x000b}，其余一字节不动，
 * 最小用例 `new net.minecraft.class_778.class_780()` 才编得过；不补那两字节就报
 * 「class_780 在 class_778 中是 private 访问控制」。而内层类自己的 {@code access_flags} 早就是
 * {@code 0x0020 → 0x0021} 了——**javac 判嵌套成员类型可见性读的是外层那一条**。
 *
 * <p>三条判据：
 * <ol>
 *   <li>内层类自己的 {@code access_flags} 变 {@code public}（原本就对）；</li>
 *   <li>**外层**文件里 {@code InnerClasses} 列它的那一条变 {@code public}（本笔补的）；</li>
 *   <li><b>反向</b>：没有在清单里点名的嵌套类，外层表里那一条仍是 {@code private}——
 *       这条证明我们不是「把整张 InnerClasses 表一起放开」。</li>
 * </ol>
 */
class CompileViewNestedWideningTest {

    private static final String OUTER = "net/minecraft/class_778";
    private static final String WIDENED_INNER = "net/minecraft/class_778$class_780";
    private static final String UNLISTED_INNER = "net/minecraft/class_778$class_781";

    @AfterEach
    void clear() {
        AccessWidenerEngine.reset();
    }

    @Test
    void theOuterInnerClassesEntryIsWidenedOnlyForTheDeclaredNestedClass(@TempDir Path directory)
            throws IOException {
        Path aw = directory.resolve("nested.accesswidener");
        Files.writeString(aw, String.join("\n",
                "accessWidener\tv2\tintermediary",
                "accessible\tclass\t" + WIDENED_INNER,
                ""), StandardCharsets.UTF_8);
        assertEquals(1, CompileView.installAccessWideners(java.util.List.of(aw)));

        byte[] widenedInner = AccessWidenerEngine.apply(WIDENED_INNER, innerClass(WIDENED_INNER, OUTER));
        byte[] widenedOuter = AccessWidenerEngine.apply(OUTER, outerClass(OUTER, WIDENED_INNER, UNLISTED_INNER));

        assertTrue((classAccess(widenedInner) & Opcodes.ACC_PUBLIC) != 0,
                "内层类自己的 access_flags 要变 public");
        assertEquals(Opcodes.ACC_PUBLIC, innerEntryAccess(widenedInner, WIDENED_INNER) & Opcodes.ACC_PUBLIC,
                "内层类文件里列自己的那条 InnerClasses 也要变 public");
        assertEquals(Opcodes.ACC_PUBLIC, innerEntryAccess(widenedOuter, WIDENED_INNER) & Opcodes.ACC_PUBLIC,
                "**外层**那份 InnerClasses 里对应那条必须变 public——javac 判嵌套成员可见性读的就是它");
        assertEquals(0, innerEntryAccess(widenedOuter, UNLISTED_INNER) & Opcodes.ACC_PUBLIC,
                "没在清单里点名的嵌套类必须仍是 private：这条通道只放开被点名的那几条，不是整张表");
        assertEquals(1, AccessWidenerEngine.innerEntriesWidened(), "被改过的 InnerClasses 条目数要数得出来");
        assertEquals(0, AccessWidenerEngine.changedDeclarationCount() - 1,
                "同一条声明在「内层自己的条目」与「外层列它的条目」上命中两次，但按声明只算一条改过");
    }

    // ---- 夹具 ----------------------------------------------------------------

    /** 内层类文件：自己的类上挂一条指向自己的 {@code InnerClasses} 条目（private static）。 */
    private static byte[] innerClass(String self, String outer) {
        ClassWriter writer = new ClassWriter(0);
        writer.visit(Opcodes.V21, Opcodes.ACC_SUPER, self, null, "java/lang/Object", null);
        writer.visitInnerClass(self, outer, self.substring(self.lastIndexOf('$') + 1),
                Opcodes.ACC_PRIVATE | Opcodes.ACC_STATIC);
        writer.visitEnd();
        return writer.toByteArray();
    }

    /** 外层类文件：{@code InnerClasses} 里列出两个嵌套类，都是 private static。 */
    private static byte[] outerClass(String self, String... inners) {
        ClassWriter writer = new ClassWriter(0);
        writer.visit(Opcodes.V21, Opcodes.ACC_PUBLIC | Opcodes.ACC_SUPER, self, null, "java/lang/Object", null);
        for (String inner : inners) {
            writer.visitInnerClass(inner, self, inner.substring(inner.lastIndexOf('$') + 1),
                    Opcodes.ACC_PRIVATE | Opcodes.ACC_STATIC);
        }
        writer.visitEnd();
        return writer.toByteArray();
    }

    private static int classAccess(byte[] bytes) {
        int[] access = new int[1];
        new ClassReader(bytes).accept(new ClassVisitor(Opcodes.ASM9) {
            @Override
            public void visit(int version, int bits, String name, String signature, String superName,
                    String[] interfaces) {
                access[0] = bits;
            }
        }, ClassReader.SKIP_CODE | ClassReader.SKIP_DEBUG | ClassReader.SKIP_FRAMES);
        return access[0];
    }

    private static int innerEntryAccess(byte[] bytes, String entryName) {
        int[] access = new int[] {-1};
        new ClassReader(bytes).accept(new ClassVisitor(Opcodes.ASM9) {
            @Override
            public void visitInnerClass(String name, String outerName, String innerName, int bits) {
                if (name.equals(entryName)) {
                    access[0] = bits;
                }
            }
        }, ClassReader.SKIP_CODE | ClassReader.SKIP_DEBUG | ClassReader.SKIP_FRAMES);
        if (access[0] < 0) {
            throw new AssertionError("InnerClasses 里没有 " + entryName + " 这一条：夹具写错了");
        }
        return access[0];
    }
}
