package dev.unimute.host;

import static org.junit.jupiter.api.Assertions.assertDoesNotThrow;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

import dev.unimute.host.WrittenBytecodeVerification.WrittenBytecodeInvalid;
import dev.unimute.preflight.host.HostNameMappings;
import java.nio.charset.StandardCharsets;
import java.util.List;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.objectweb.asm.ClassWriter;
import org.objectweb.asm.Opcodes;

/**
 * 映射表里登记为**同名**（identity）的类不是「未投影残留」。
 *
 * <p>真机形态（run45-r8）：{@code net/minecraft/server/MinecraftServer} 在投影表里三列同名，
 * 投影器对它本来就原样返回；而判据用 {@code covers}（只回答「表里有没有这一行」）会把它算成
 * 「表里有行却没换掉」，于是 {@code create}、{@code patchouli}、{@code fabric-*} 每一件引用了
 * {@code MinecraftServer} 的模组都被记一条 {@code MOD_CLASS_NOT_PROJECTED}——把投影完成的形态
 * 算成我们的债。这条钉住「恒等不算残留」；反向那条钉住「真映射仍然算源名」，防止把判据放宽成恒假。
 */
class ModByteProjectionIdentityResidueTest {

    private static final String IDENTITY_SERVER = "net/minecraft/server/MinecraftServer";

    private static final String MOJMAP_KEY = "net/minecraft/resources/ResourceKey";

    private static final String INTERMEDIARY_KEY = "net/minecraft/class_5321";

    /** 链式第二跳的目标：只在这一条用例里存在，用来让「表里给了不同目标名」真的构成源名残留。 */
    private static final String INTERMEDIARY_SECOND_HOP = "net/minecraft/class_9999";

    private static final String MOD_ID = "probe";

    @BeforeEach
    @AfterEach
    void reset() {
        ModByteProjection.resetForTest();
        ModByteProjection.resetGaps();
        ModByteProjection.drainHostGaps();
    }

    @Test
    void anIdentityClassIsNotReportedAsUnprojectedResidue() {
        ModByteProjection.installTableForTest(table(
                "c\tabc\t" + IDENTITY_SERVER + "\t" + IDENTITY_SERVER,
                "c\tacp\t" + MOJMAP_KEY + "\t" + INTERMEDIARY_KEY));

        byte[] projected = assertDoesNotThrow(
                () -> ModByteProjection.project(classReferencing(IDENTITY_SERVER), "com.example.Identity", MOD_ID),
                "恒等类是投影完成的形态，不该拒也不该记缺口");

        assertTrue(new String(projected, StandardCharsets.ISO_8859_1).contains("L" + IDENTITY_SERVER + ";"),
                "恒等类保留原名就是正确结果（表里两侧同名）");
        assertEquals(List.of(), ModByteProjection.takeGaps(), "表里登记为同名的类不算未投影残留");
        assertEquals(List.of(), ModByteProjection.drainHostGaps(), "恒等类不该记任何宿主缺口");
    }

    @Test
    void aClassWithADifferentTargetNameStillCountsAsSourceName() {
        // 反向：表里给出了不同的目标名（ResourceKey → class_5321，且 class_5321 还有下一跳），
        // 投影后留下 class_5321 必须仍被认成源名残留并拒——判据没被放宽成恒假。
        ModByteProjection.installTableForTest(table(
                "c\tacp\t" + MOJMAP_KEY + "\t" + INTERMEDIARY_KEY,
                "c\tbdq\t" + INTERMEDIARY_KEY + "\t" + INTERMEDIARY_SECOND_HOP));

        assertThrows(
                WrittenBytecodeInvalid.class,
                () -> ModByteProjection.project(classReferencing(MOJMAP_KEY), "com.example.Mapped", MOD_ID),
                "表里给出不同目标名的类仍然算源侧名字，留下它必须拒");
    }

    private static HostNameMappings table(String... classRows) {
        StringBuilder tiny = new StringBuilder("tiny\t2\t0\tofficial\tmojmap\tintermediary\n");
        for (String row : classRows) {
            tiny.append(row).append('\n');
        }
        return HostNameMappings.fromTinyV2AllPairs(tiny.toString(), "identity-residue-test")
                .pair("mojmap", "intermediary")
                .orElseThrow(() -> new IllegalStateException("夹具表里没有 mojmap → intermediary 这一对"));
    }

    /** 一个最小的类：只有一个字段，描述符里引用给定的类名。 */
    private static byte[] classReferencing(String referencedInternalName) {
        ClassWriter writer = new ClassWriter(0);
        writer.visit(Opcodes.V17, Opcodes.ACC_PUBLIC, "com/example/Probe", null, "java/lang/Object", null);
        writer.visitField(Opcodes.ACC_PUBLIC, "field", "L" + referencedInternalName + ";", null, null)
                .visitEnd();
        writer.visitEnd();
        return writer.toByteArray();
    }
}
