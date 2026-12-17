package dev.unimute.host;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.io.IOException;
import java.io.InputStream;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.Collections;
import java.util.Map;
import java.util.TreeMap;
import java.util.zip.ZipEntry;
import java.util.zip.ZipFile;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;
import org.objectweb.asm.ClassReader;
import org.objectweb.asm.ClassVisitor;
import org.objectweb.asm.ClassWriter;
import org.objectweb.asm.MethodVisitor;
import org.objectweb.asm.Opcodes;

/**
 * 编译视图的 access widener 通道：上游靠自带 AW 放宽的私有成员，编译期也必须是放宽的。
 *
 * <p>这条通道此前断得安静：{@link CompileView} 里 {@code AccessWidenerEngine.apply} 早在与 AT 同一条链上
 * 被调用，但那个进程里**从来没有人 install 过计划**，于是它恒是 no-op——「能力已有、输入从未提供」。
 * 症状是 181 写 {@code VanillaAoHelper} 时调 {@code class_778.method_3364} 在编译面报
 * {@code private 访问控制}，而运行期上游是能调到的。
 *
 * <p>三条判据，正反各一：
 * <ol>
 *   <li><b>编译期可见</b>：清单里的 {@code method_3364} 在编译视图这一步之后访问位变 {@code public}；</li>
 *   <li><b>两边一致</b>：运行期宽视图走的是同一次 {@code install} + {@code apply}（{@code HostClassLoader}
 *       定义原版类之前那一步），两边必须落出**同一个**访问位；</li>
 *   <li><b>不是全放开</b>：同类里不在清单内的私有方法仍是 {@code private}。</li>
 * </ol>
 *
 * <p>判据作用在 {@code CompileView.installAccessWideners} + {@code AccessWidenerEngine.apply} 这两步上，
 * 因为那正是 {@code generate} 对每个类做的事（同一份代码，不另写一条镜像路径）；
 * 「给了清单却一条没命中就拒」由 {@link #aListThatWidensNothingIsVisibleAsZeroApplied} 钉住同一个条件。
 */
class CompileViewAccessWidenerTest {

    private static final String OWNER = "net/minecraft/class_778";
    private static final String WIDENED = "method_3364";
    private static final String NOT_LISTED = "method_9999";
    private static final String DESCRIPTOR = "()V";

    private static final String AW_TEXT = String.join("\n",
            "accessWidener\tv2\tintermediary",
            "accessible\tmethod\tnet/minecraft/class_778\tmethod_3364\t()V",
            "");

    @AfterEach
    void clear() {
        AccessWidenerEngine.reset();
    }

    @Test
    void theWidenedMemberIsPublicOnBothSidesAndTheRestStayPrivate(@TempDir Path directory) throws IOException {
        Path aw = directory.resolve("fixture.accesswidener");
        Files.writeString(aw, AW_TEXT, StandardCharsets.UTF_8);

        int declared = CompileView.installAccessWideners(java.util.List.of(aw));
        assertEquals(1, declared, "这份清单一条声明：解析器把行数读成别的数就说明格式没认对");

        byte[] widened = AccessWidenerEngine.apply(OWNER, probeClass(Opcodes.ACC_PRIVATE, WIDENED, NOT_LISTED));
        Map<String, Integer> access = accessOf(widened);

        assertEquals(Opcodes.ACC_PUBLIC, access.get(WIDENED + DESCRIPTOR) & Opcodes.ACC_PUBLIC,
                "清单里的成员必须被放宽成 public，否则 javac 仍然报 private 访问控制");
        assertEquals(0, access.get(NOT_LISTED + DESCRIPTOR) & Opcodes.ACC_PUBLIC,
                "不在清单里的私有成员必须仍然是 private：这条通道只放宽清单点名的成员，不是全放开");
        assertEquals(1, AccessWidenerEngine.appliedCount(),
                "放宽条数必须是数出来的 1（编译期与运行期读的是同一个计数）");
        assertEquals(1, AccessWidenerEngine.reachedCount(), "这一类必须真的走到 apply，否则 applied 的 1 无处可来");
    }

    @Test
    void aListThatWidensNothingIsVisibleAsZeroApplied(@TempDir Path directory) throws IOException {
        Path aw = directory.resolve("points-elsewhere.accesswidener");
        Files.writeString(aw, String.join("\n",
                "accessWidener\tv2\tintermediary",
                "accessible\tmethod\tnet/minecraft/class_999\tmethod_4040\t()V",
                ""), StandardCharsets.UTF_8);

        assertEquals(1, CompileView.installAccessWideners(java.util.List.of(aw)));
        AccessWidenerEngine.apply(OWNER, probeClass(Opcodes.ACC_PRIVATE, WIDENED));

        assertEquals(0, AccessWidenerEngine.matchedDeclarationCount(),
                "名单指向别的类时一条声明都不该命中——`COMPILE_VIEW_AW_UNWIDENED` 判据读的就是这个数，"
                        + "它一旦恒 >0，「给了清单却没生效」就永远不会被发现");
        assertEquals(0, AccessWidenerEngine.appliedCount(), "没命中的声明不该产生任何改动");
        assertEquals(0, AccessWidenerEngine.reachedCount(), "没命中的类不该被记成「走到了」");
    }

    /**
     * 嵌套类：**外层**那份字节的 {@code InnerClasses} 条目也要放宽。
     *
     * <p>javac 判「嵌套成员类型可不可见」读的是外层类的 {@code inner_class_access_flags}，不是内层类自己的
     * {@code access_flags}。只改内层时 `javap` 看起来已经变成 {@code public class}，而
     * {@code new Outer.Inner()} 仍然报 {@code private 访问控制}（181 实测的形态）。
     */
    @Test
    void wideningANestedClassAlsoWidensTheOuterInnerClassesEntry(@TempDir Path directory) throws IOException {
        String outer = "net/minecraft/class_778";
        String inner = "net/minecraft/class_778$class_780";
        Path aw = directory.resolve("nested.accesswidener");
        Files.writeString(aw, String.join("\n",
                "accessWidener\tv2\tintermediary",
                "accessible\tclass\t" + inner,
                ""), StandardCharsets.UTF_8);
        assertEquals(1, CompileView.installAccessWideners(java.util.List.of(aw)));

        byte[] widenedInner = AccessWidenerEngine.apply(inner, nestedClass(inner, outer, true));
        byte[] widenedOuter = AccessWidenerEngine.apply(outer, nestedClass(outer, inner, false));

        assertTrue((classAccess(widenedInner) & Opcodes.ACC_PUBLIC) != 0,
                "内层类自己的 access_flags 要变 public");
        assertEquals(Opcodes.ACC_PUBLIC, innerEntryAccess(widenedInner, inner) & Opcodes.ACC_PUBLIC,
                "内层类文件里列自己的那条 InnerClasses 也要变 public");
        assertEquals(Opcodes.ACC_PUBLIC, innerEntryAccess(widenedOuter, inner) & Opcodes.ACC_PUBLIC,
                "**外层**那份 InnerClasses 里对应那条必须变 public——javac 判嵌套成员可见性读的就是它");
        assertEquals(1, AccessWidenerEngine.innerEntriesWidened(),
                "被改过的 InnerClasses 条目数要数得出来（外层那一条）");
    }

    @Test
    void aMissingListFileIsRefusedInsteadOfBeingTreatedAsAbsent(@TempDir Path directory) {
        IllegalStateException refused = org.junit.jupiter.api.Assertions.assertThrows(
                IllegalStateException.class,
                () -> CompileView.installAccessWideners(java.util.List.of(directory.resolve("nope.accesswidener"))),
                "「没给这个参数」与「给了一个不存在的路径」是两件事：后者静默当成没给，调用方会以为放宽已生效");
        assertTrue(refused.getMessage().startsWith("COMPILE_VIEW_AW_ABSENT"), refused.getMessage());
    }

    // ---- 夹具 ----------------------------------------------------------------

    private static byte[] probeClass(int memberAccess, String... methods) {
        ClassWriter writer = new ClassWriter(0);
        writer.visit(Opcodes.V21, Opcodes.ACC_PUBLIC | Opcodes.ACC_SUPER, OWNER, null, "java/lang/Object", null);
        for (String method : methods) {
            MethodVisitor visitor = writer.visitMethod(memberAccess, method, DESCRIPTOR, null, null);
            visitor.visitCode();
            visitor.visitInsn(Opcodes.RETURN);
            visitor.visitMaxs(0, 0);
            visitor.visitEnd();
        }
        writer.visitEnd();
        return writer.toByteArray();
    }

    /**
     * 一个带 {@code InnerClasses} 的合成类：{@code self} 是它自己的内部名，{@code listed} 是属性里列出的那一条
     * （{@code nestedSelf=true} 时列出自己，否则列出被嵌套的那个类）。
     */
    private static byte[] nestedClass(String self, String listed, boolean nestedSelf) {
        ClassWriter writer = new ClassWriter(0);
        writer.visit(Opcodes.V21, Opcodes.ACC_PUBLIC | Opcodes.ACC_SUPER, self, null, "java/lang/Object", null);
        String entryName = nestedSelf ? self : listed;
        String outer = entryName.equals(self) ? self.substring(0, self.lastIndexOf('$')) : self;
        String simple = entryName.substring(entryName.lastIndexOf('$') + 1);
        writer.visitInnerClass(entryName, outer, simple, Opcodes.ACC_PRIVATE | Opcodes.ACC_STATIC);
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

    /** 读某条 {@code InnerClasses} 条目的 {@code inner_class_access_flags}。 */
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

    private static Map<String, Integer> accessOf(byte[] bytes) {        Map<String, Integer> access = new TreeMap<>();
        new ClassReader(bytes).accept(new ClassVisitor(Opcodes.ASM9) {
            @Override
            public MethodVisitor visitMethod(int memberAccess, String name, String descriptor, String signature,
                    String[] exceptions) {
                access.put(name + descriptor, memberAccess);
                return null;
            }
        }, ClassReader.SKIP_CODE | ClassReader.SKIP_DEBUG | ClassReader.SKIP_FRAMES);
        return access;
    }

    /** 只给诊断用：把 jar 里某个类的成员访问位打出来（失败时读的人不必再跑一次）。 */
    static String describeMemberAccess(Path jar, String internalName) throws IOException {
        try (ZipFile zip = new ZipFile(jar.toFile())) {
            ZipEntry entry = zip.getEntry(internalName + ".class");
            if (entry == null) {
                return "missing:" + internalName + " entries=" + Collections.list(zip.entries()).size();
            }
            try (InputStream input = zip.getInputStream(entry)) {
                return describe(accessOf(input.readAllBytes()));
            }
        }
    }

    private static String describe(Map<String, Integer> access) {
        StringBuilder text = new StringBuilder();
        access.forEach((member, bits) -> text.append(member).append('=')
                .append(Integer.toHexString(bits)).append(' '));
        return text.toString().trim();
    }
}
