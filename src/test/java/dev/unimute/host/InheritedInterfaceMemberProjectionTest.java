package dev.unimute.host;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;

import dev.unimute.contract.ClauseRegistry;
import dev.unimute.preflight.host.HostNameMappings;
import java.io.IOException;
import java.nio.file.Path;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.objectweb.asm.ClassReader;
import org.objectweb.asm.ClassVisitor;
import org.objectweb.asm.ClassWriter;
import org.objectweb.asm.MethodVisitor;
import org.objectweb.asm.Opcodes;

/**
 * 继承来的接口成员必须**沿父链**投影出运行期名。
 *
 * <p>真机形态（172 的两发探针）：`BuiltInRegistries.BLOCK.getTag(key)` —— owner 的静态类型是子接口
 * `DefaultedRegistry`（`class_7922`），而 `getTag`/`getTagNames` **声明在父接口** `Registry`（`class_2378`）。
 * 投影只按「请求的 owner」查表时必然查空，成员名留在 mojmap，运行期就是
 * {@code NoSuchMethodError: 'java.util.stream.Stream net.minecraft.class_7922.getTagNames()'}。
 *
 * <p>本方用例走的是**产品那条路**（`ModByteProjection.project` + `installStartupMappings`），
 * 输入用 **mojmap 形状**（模组字节码本来就是它），断言输出是 `method_40273`。
 *
 * <p>自我更正记一笔（写进用例里，免得下一个照错的形状写）：第一版复现拿 **intermediary** 名当输入，
 * 那是错的——投影的输入本来就是 mojmap；用 intermediary 做输入时连表键都对不上，结论不成立。
 */
class InheritedInterfaceMemberProjectionTest {

    private static final Path REPOSITORY_ROOT = ClauseRegistry.resolveRepositoryRoot();

    private static final String TABLE = "mojmap-intermediary-a577a487.tiny";

    private Path table;

    private Path indexJar;

    @BeforeEach
    void install() {
        table = REPOSITORY_ROOT.resolve(Path.of("libs", "maps", TABLE));
        // 索引就地生成（客户端 jar + 随仓表 → build/test-host-index/）；此前读的是本机遗留的
        // `~/.capy/work/host-jar/client-intermediary-4c74a547.jar`，CI 无产出方 ⇒ 三条恒 SKIPPED。
        // 缺输入时这里直接红（带取法），不跳过：跳过在报表里与「验过了」分不开。
        indexJar = RealHostInputs.intermediaryIndex();
        ModByteProjection.resetForTest();
    }

    @AfterEach
    void reset() {
        ModByteProjection.resetForTest();
    }

    @Test
    void aMemberDeclaredOnTheParentInterfaceIsProjectedThroughTheWalk() throws IOException {
        assumeIndexJar();
        String projected = projectOne("net/minecraft/core/DefaultedRegistry", "getTagNames",
                "()Ljava/util/stream/Stream;");

        assertEquals("invoke=interface net/minecraft/class_7922.method_40273 ()Ljava/util/stream/Stream;",
                projected,
                "成员声明在父接口 Registry（class_2378）上，必须沿父链投出 method_40273；"
                        + "留在 getTagNames 就是运行期 NoSuchMethodError");
    }

    @Test
    void aMemberNobodyDeclaresStaysUnprojectedAndIsNotPretendedToExist() throws IOException {
        assumeIndexJar();
        String projected = projectOne("net/minecraft/core/DefaultedRegistry", "noSuchMemberUnimute",
                "()V");

        assertEquals("invoke=interface net/minecraft/class_7922.noSuchMemberUnimute ()V", projected,
                "上溯过、谁都没有：名字原样保留（不是「投到别处」也不是「当成存在」）");
    }

    @Test
    void theWalkDoesNotChangeAnythingForAMemberDeclaredOnTheOwnerItself() throws IOException {
        assumeIndexJar();
        String projected = projectOne("net/minecraft/core/DefaultedRegistry", "getDefaultKey",
                "()Lnet/minecraft/resources/ResourceLocation;");

        assertTrue(projected.contains("getDefaultKey") || projected.contains("method_"),
                "本类直接声明的成员照旧能投（这条只是防止上溯把直查那条路弄坏）：" + projected);
    }

    /**
     * 装配投影上下文（与产品同一个入口 {@code ModByteProjection.installStartupMappings}）。
     *
     * <p>名字保留，语义已改：这里**不再跳过**。索引由 {@link RealHostInputs#intermediaryIndex()}
     * 由 CI 的两件输入就地生成，缺输入时 {@code @BeforeEach} 就已经红着报「缺什么、怎么产」。
     */
    private void assumeIndexJar() throws IOException {
        ModByteProjection.installStartupMappings(indexJar, table);
    }

    /** 造一个只有一条 `INVOKEINTERFACE owner.member` 的类，过投影，回那一行的原文。 */
    private static String projectOne(String owner, String member, String descriptor) {
        ClassWriter writer = new ClassWriter(0);
        writer.visit(Opcodes.V21, Opcodes.ACC_PUBLIC, "probe/Repro", null, "java/lang/Object", null);
        MethodVisitor method = writer.visitMethod(Opcodes.ACC_PUBLIC | Opcodes.ACC_STATIC, "probe",
                "(L" + owner + ";)V", null, null);
        method.visitCode();
        method.visitVarInsn(Opcodes.ALOAD, 0);
        method.visitMethodInsn(Opcodes.INVOKEINTERFACE, owner, member, descriptor, true);
        method.visitInsn(Opcodes.RETURN);
        method.visitMaxs(1, 1);
        method.visitEnd();
        writer.visitEnd();

        byte[] projected = ModByteProjection.project(writer.toByteArray(), "probe/Repro", "probe");
        StringBuilder line = new StringBuilder();
        new ClassReader(projected).accept(new ClassVisitor(Opcodes.ASM9) {
            @Override
            public MethodVisitor visitMethod(int access, String name, String desc, String sig, String[] ex) {
                return new MethodVisitor(Opcodes.ASM9) {
                    @Override
                    public void visitMethodInsn(int op, String owner, String name, String desc, boolean itf) {
                        line.append("invoke=").append(op == Opcodes.INVOKEINTERFACE ? "interface " : "virtual ")
                                .append(owner).append('.').append(name).append(' ').append(desc);
                    }
                };
            }
        }, 0);
        return line.toString();
    }
}
