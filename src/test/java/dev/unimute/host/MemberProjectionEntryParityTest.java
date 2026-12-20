package dev.unimute.host;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;

import dev.unimute.contract.ClauseRegistry;
import dev.unimute.preflight.host.HostClassIndex;
import dev.unimute.preflight.host.HostMemberProjection;
import dev.unimute.preflight.host.HostNameMappings;
import java.io.IOException;
import java.nio.file.Path;
import java.util.Optional;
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
        // 索引就地生成（客户端 jar + 随仓表 → build/test-host-index/）：此前这里读的是
        // `~/.capy/work/host-jar/client-intermediary-4c74a547.jar`，CI 无产出方，于是这条用例恒 SKIPPED。
        // 缺输入时这里直接红（RealHostInputs 抛，附取法），不跳过——跳过等于没验。
        indexJar = RealHostInputs.intermediaryIndex();
        ModByteProjection.resetForTest();
    }

    @Test
    void bothEntriesAgreeOnAMemberDeclaredOnTheParentInterface() throws IOException {
        ModByteProjection.resetForTest();
        ModByteProjection.installStartupMappings(indexJar, table);

        String owner = "net/minecraft/core/DefaultedRegistry";
        String name = "getTagNames";
        String descriptor = "()Ljava/util/stream/Stream;";

        String fromModPath = project(owner, name, descriptor);
        // 联结的两侧必须是**两个命名空间**：`join(同一份, 同一份)` 会抛「两侧映射的命名空间相同」。
        // 这条用例此前恒 SKIPPED，所以这个错误从上线起没人看见——「没跑」的代价就是这种腐烂。
        HostMemberProjection projection = HostMemberProjection.join(
                HostNameMappings.fromProguardText("mojmap", RealHostInputs.mojmapText()),
                HostNameMappings.fromTinyV2("intermediary", RealHostInputs.officialToIntermediaryTable()));
        String fromHostPath = projection
                .resolve(HostClassIndex.ofJar(indexJar), "mojmap", "mojmap", owner, name + descriptor)
                .toString();

        boolean modTranslated = !fromModPath.equals("unchanged");
        boolean hostTranslated = !fromHostPath.contains(name);
        assertTrue(modTranslated, "先证明这一条确实需要投影：两处都说「不用投」时，下面的等价是空话。实际 " + fromModPath);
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
