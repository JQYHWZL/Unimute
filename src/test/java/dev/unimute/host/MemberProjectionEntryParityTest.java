package dev.unimute.host;

import static org.junit.jupiter.api.Assertions.assertEquals;

import dev.unimute.contract.ClauseRegistry;
import dev.unimute.preflight.host.HostClassIndex;
import dev.unimute.preflight.host.HostMemberProjection;
import dev.unimute.preflight.host.HostNameMappings;
import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.Optional;
import org.junit.jupiter.api.Assumptions;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.objectweb.asm.ClassWriter;
import org.objectweb.asm.MethodVisitor;
import org.objectweb.asm.Opcodes;

/**
 * 「成员名解析」两个入口今天必须给同一个答案——`ModByteProjection.mapMethodName`（模组字节改写那条路）
 * 与 `HostMemberProjection.resolve`（宿主索引判定那条路）。
 *
 * <p><b>这条用例只证明「此刻同答案」，不证明「两处实现已合一」。</b>合一的证据是结构性的
 * （两处都调 {@code MemberLookup}），要另配一条；在那之前，两条独立实现随时可能再分叉——
 * 今天的实例就是「一条带上溯、一条不带」，症状是运行期
 * {@code NoSuchMethodError: 'java.util.stream.Stream net.minecraft.class_7922.getTagNames()'}。
 *
 * <p>输入用 **mojmap 形状**：投影的输入本来就是它（拿 intermediary 当输入是错的，见
 * {@code InheritedInterfaceMemberProjectionTest} 的 javadoc）。
 */
class MemberProjectionEntryParityTest {

    private static final Path REPOSITORY_ROOT = ClauseRegistry.resolveRepositoryRoot();

    private static final String TABLE = "mojmap-intermediary-a577a487.tiny";

    private Path table;

    private Path indexJar;

    @BeforeEach
    void locate() {
        table = REPOSITORY_ROOT.resolve(Path.of("libs", "maps", TABLE));
        indexJar = Path.of(System.getProperty("user.home"), ".capy", "work", "host-jar",
                "client-intermediary-4c74a547.jar");
        ModByteProjection.resetForTest();
    }

    @Test
    void bothEntriesAgreeOnAMemberDeclaredOnTheParentInterface() throws IOException {
        Assumptions.assumeTrue(Files.isRegularFile(indexJar),
                "本机没有宿主索引 jar（" + indexJar + "）：这一格记「未验证」，不当成通过");
        HostNameMappings naming = HostNameMappings.fromTinyV2("intermediary", table);
        ModByteProjection.resetForTest();
        ModByteProjection.installStartupMappings(indexJar, table);

        String owner = "net/minecraft/core/DefaultedRegistry";
        String name = "getTagNames";
        String descriptor = "()Ljava/util/stream/Stream;";

        String fromModPath = project(owner, name, descriptor);
        HostMemberProjection projection = HostMemberProjection.join(naming, naming);
        String fromHostPath = projection
                .resolve(HostClassIndex.ofJar(indexJar), "mojmap", "mojmap", owner, name + descriptor)
                .toString();

        boolean modTranslated = !fromModPath.equals("unchanged");
        boolean hostTranslated = !fromHostPath.contains(name);
        assertEquals(hostTranslated, modTranslated,
                "两个入口对同一条引用必须同答案——不同就意味着「又一份实现」开始分叉。"
                        + "\nmodByte=" + fromModPath + "\nhostMember=" + fromHostPath);
    }

    private static String project(String owner, String member, String descriptor) {
        ClassWriter writer = new ClassWriter(0);
        writer.visit(Opcodes.V21, Opcodes.ACC_PUBLIC, "probe/Parity", null, "java/lang/Object", null);
        MethodVisitor method = writer.visitMethod(Opcodes.ACC_PUBLIC | Opcodes.ACC_STATIC, "probe",
                "(L" + owner + ";)V", null, null);
        method.visitCode();
        method.visitVarInsn(Opcodes.ALOAD, 0);
        method.visitMethodInsn(Opcodes.INVOKEINTERFACE, owner, member, descriptor, true);
        method.visitInsn(Opcodes.RETURN);
        method.visitMaxs(1, 1);
        method.visitEnd();
        writer.visitEnd();
        byte[] projected = ModByteProjection.project(writer.toByteArray(), "probe/Parity", "probe");
        return new String(projected, java.nio.charset.StandardCharsets.ISO_8859_1).contains("method_40273")
                ? "method_40273"
                : "unchanged";
    }
}
