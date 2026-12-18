package dev.unimute.host.patch;

import static org.junit.jupiter.api.Assertions.assertArrayEquals;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNotEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;

import dev.unimute.host.StaticMemberPatch;
import java.io.ByteArrayOutputStream;
import java.io.PrintStream;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.List;
import java.util.Set;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;
import org.objectweb.asm.ClassWriter;
import org.objectweb.asm.Opcodes;

/**
 * 宿主补丁的取证开关：`-Dunimute.dumpHostPatches=<目录>`。
 *
 * <p>为什么要有这条：没有 before/after，「零模组时原版类字节与原字节逐字节相同」就只是一句断言，
 * 不是一次量过的事实。四种形态各钉一条——
 * <ul>
 *   <li>开关关着：一行都不打（不许因为加了取证就在每一发里刷日志）；</li>
 *   <li>补丁把内容重写成一样：必须打得出 `changed=false`（判据是**内容比较**，不是引用比较）；</li>
 *   <li>补丁真的改了字节：`changed=true`，两侧都落盘，before 与输入逐字节相同；</li>
 *   <li>一个类都没补（零模组）：打 `host-patch none`，而不是留一片空白让人以为是「没开开关」。</li>
 * </ul>
 */
class HostPatchDumpTest {

    private static final String ENTITY = "net/minecraft/class_1297";

    @AfterEach
    void clearSwitchAndTable() {
        System.clearProperty(HostPatchDump.PROPERTY);
        StaticMemberPatch.install(List.of());
    }

    @Test
    void switchOffPrintsNothingAtAll() {
        StaticMemberPatch.install(List.of(contentEqualPatch(ENTITY)));

        String printed = captureOut(() -> StaticMemberPatch.apply(ENTITY, emptyClass(ENTITY)));

        assertEquals("", printed.trim(), "开关关着时一行都不许打：取证不许在每一发里刷日志");
    }

    @Test
    void aRewriteThatKeepsTheContentPrintsChangedFalseAndDumpsBothSides(@TempDir Path directory)
            throws Exception {
        System.setProperty(HostPatchDump.PROPERTY, directory.toString());
        StaticMemberPatch.install(List.of(contentEqualPatch(ENTITY)));
        byte[] input = emptyClass(ENTITY);

        String printed = captureOut(() -> StaticMemberPatch.apply(ENTITY, input));

        assertTrue(printed.contains("changed=false"),
                "内容没变的补丁必须打得出 changed=false（这条判据证明「装进去的补丁对原字节无改动」是可能的）: "
                        + printed);
        assertTrue(printed.contains("class=" + ENTITY), "行里必须点名是哪个类: " + printed);
        assertArrayEquals(input, Files.readAllBytes(dump(directory, "before")),
                "before 必须就是定义前那一份");
        assertArrayEquals(input, Files.readAllBytes(dump(directory, "after")),
                "after 也必须与输入相同——changed=false 的 cmp 可验");
    }

    @Test
    void aRealRewritePrintsChangedTrueWithTwoDifferentFingerprints(@TempDir Path directory)
            throws Exception {
        System.setProperty(HostPatchDump.PROPERTY, directory.toString());
        StaticMemberPatch.install(List.of(
                new ForgePatchMembers(label -> ProgrammaticDonors.bytes(label).orElse(null))));
        byte[] input = emptyClass(ENTITY);

        String printed = captureOut(() -> StaticMemberPatch.apply(ENTITY, input));

        assertTrue(printed.contains("changed=true"), "真的补了两个 getCapability，必须是 changed=true: " + printed);
        assertArrayEquals(input, Files.readAllBytes(dump(directory, "before")),
                "before 落的是原版那一份（这一对文件正是「改了哪些字节」的现场）");
        byte[] after = Files.readAllBytes(dump(directory, "after"));
        assertNotEquals(input.length, after.length, "补了两个方法，after 一定比 before 长");
    }

    @Test
    void nothingPatchedSaysNoneInsteadOfStayingSilent(@TempDir Path directory) {
        System.setProperty(HostPatchDump.PROPERTY, directory.toString());

        String printed = captureOut(() -> HostPatches.install(0));

        assertTrue(printed.contains("host-patch none"),
                "开关开着、零模组：必须有一行点名「没有补丁」，否则「没有行」与「没开开关」分不开: " + printed);
    }

    @Test
    void theNoneLineAlsoDisappearsWhenTheSwitchIsOff() {
        String printed = captureOut(() -> HostPatches.install(0));

        assertFalse(printed.contains("host-patch"),
                "开关关着时连 none 那一行都不许出现: " + printed);
    }

    // ---------------------------------------------------------------- 夹具

    private static Path dump(Path directory, String side) {
        return directory.resolve(ENTITY.replace('/', '.') + "-" + side + ".class");
    }

    /** 目标类一个、补丁把内容原样克隆一份：引用不同、内容相同 —— `changed=false` 的证伪形态。 */
    private static StaticMemberPatch contentEqualPatch(String internal) {
        return new StaticMemberPatch() {
            @Override
            public Set<String> targetClasses() {
                return Set.of(internal);
            }

            @Override
            public byte[] patch(String internalName, byte[] original) {
                return original.clone();
            }
        };
    }

    private static byte[] emptyClass(String internalName) {
        ClassWriter writer = new ClassWriter(0);
        writer.visit(Opcodes.V21, Opcodes.ACC_PUBLIC | Opcodes.ACC_SUPER, internalName, null, "java/lang/Object", null);
        writer.visitEnd();
        return writer.toByteArray();
    }

    private static String captureOut(Runnable action) {
        PrintStream original = System.out;
        ByteArrayOutputStream buffer = new ByteArrayOutputStream();
        try (PrintStream captured = new PrintStream(buffer, true, StandardCharsets.UTF_8)) {
            System.setOut(captured);
            action.run();
        } finally {
            System.setOut(original);
        }
        return buffer.toString(StandardCharsets.UTF_8);
    }
}
