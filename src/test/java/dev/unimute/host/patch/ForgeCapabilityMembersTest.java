package dev.unimute.host.patch;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

import dev.unimute.host.StaticMemberPatch;
import java.util.ArrayList;
import java.util.List;
import java.util.Set;
import java.util.TreeSet;
import org.junit.jupiter.api.Test;
import org.objectweb.asm.ClassReader;
import org.objectweb.asm.ClassVisitor;
import org.objectweb.asm.ClassWriter;
import org.objectweb.asm.MethodVisitor;
import org.objectweb.asm.Opcodes;

/**
 * 能力补丁：四条配方（`BlockEntity`/`Entity` 各 1 参 + 2 参）真的长在类上，且**只有这四条**。
 *
 * <p>判据落在 `(根声明类, name, descriptor)` 三元上——按方法名或按调用点 owner 建表都会漏重载或补到子类上。
 * 另一条用例专抓「两份补丁互相覆盖」：`StaticMemberPatch.install` 是整体替换，分两次装会静默丢掉前一份。
 */
class ForgeCapabilityMembersTest {

    @Test
    void theFourRecipesLandOnTheTwoRootClassesAndNothingElse() {
        ForgeCapabilityMembers patch = new ForgeCapabilityMembers();

        Set<String> added = new TreeSet<>();
        for (String root : patch.targetClasses()) {
            Set<String> before = members(synthesise(root));
            Set<String> after = members(patch.patch(root, synthesise(root)));
            Set<String> grown = new TreeSet<>(after);
            grown.removeAll(before);
            for (String member : grown) {
                added.add(root + "#" + member);
            }
        }

        assertEquals(new TreeSet<>(ForgeCapabilityMembers.recipes()), added,
                "补出来的成员必须与四条配方逐条相等（多出来的要能解释，少的会在运行期 NoSuchMethodError）");
    }

    @Test
    void aSecondPatchOnAnAlreadyPatchedClassIsRefused() {
        ForgeCapabilityMembers patch = new ForgeCapabilityMembers();
        byte[] patched = patch.patch(ForgeCapabilityMembers.BLOCK_ENTITY, synthesise(ForgeCapabilityMembers.BLOCK_ENTITY));

        assertThrows(IllegalStateException.class,
                () -> patch.patch(ForgeCapabilityMembers.BLOCK_ENTITY, patched),
                "同一份字节补两次会把成员写两遍（JVM 判 ClassFormatError）：必须拒绝，不许静默再补");
    }

    /**
     * 两份补丁同时装：donor 那份与能力那份**都在**；再单独装能力那份，它也还在。
     *
     * <p>这条正是「分两次 install 会覆盖」的证伪——`install` 是 `Map.copyOf` 整体替换表。
     */
    @Test
    void bothPatchesSurviveOneInstallAndTheCapabilityOneSurvivesAlone() {
        StaticMemberPatch donor = fixedTarget("net/minecraft/class_1000");

        StaticMemberPatch.install(List.of(new ForgeCapabilityMembers(), donor));
        Set<String> both = new TreeSet<>(StaticMemberPatch.targets());
        assertTrue(both.contains(ForgeCapabilityMembers.BLOCK_ENTITY), "两份同装时能力成员必须在: " + both);
        assertTrue(both.contains("net/minecraft/class_1000"), "两份同装时 donor 的类必须在: " + both);

        StaticMemberPatch.install(List.of(new ForgeCapabilityMembers()));
        Set<String> alone = new TreeSet<>(StaticMemberPatch.targets());
        assertTrue(alone.contains(ForgeCapabilityMembers.BLOCK_ENTITY) && alone.contains(ForgeCapabilityMembers.ENTITY),
                "单独装能力那份时四条仍在: " + alone);
        assertTrue(!alone.contains("net/minecraft/class_1000"), "夹具前提：单独装时 donor 那份不在（这正是覆盖的证据形态）");
    }

    /**
     * 零模组 / 无 donor 的那条分支：`patches` 为空 ⇒ 一份补丁都不装 ⇒ 原版类字节一字不改（§3.2）。
     *
     * <p>**这条只是形态级的**：装配点 `HostPatches.install()` 在无 donor 时**直接 return、根本不调 install**，
     * 所以「`patches` 为空」是结构保证（能力补丁在 donor 分支里），用例验的是「空列表装进去 = 零目标」这半段。
     * 真正的零模组字节哈希要真跑一发才拿得到，本线程取不了，不冒充。
     */
    @Test
    void anEmptyPatchListInstallsNothingSoVanillaBytesStayUntouched() {
        StaticMemberPatch.install(List.of());
        assertEquals(0, StaticMemberPatch.targetCount(),
                "空补丁列表必须装出零目标：这时没有任何原版类会被改字节（零模组对照的前提）");
    }

    private static StaticMemberPatch fixedTarget(String internal) {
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

    /** 合成一个只带类头的假原版类：补丁只加方法，不需要真字节。 */
    private static byte[] synthesise(String internal) {
        ClassWriter writer = new ClassWriter(0);
        writer.visit(Opcodes.V21, Opcodes.ACC_PUBLIC | Opcodes.ACC_SUPER, internal, null, "java/lang/Object", null);
        writer.visitEnd();
        return writer.toByteArray();
    }

    private static Set<String> members(byte[] bytes) {
        Set<String> found = new TreeSet<>();
        new ClassReader(bytes).accept(new ClassVisitor(Opcodes.ASM9) {
            @Override
            public MethodVisitor visitMethod(
                    int access, String name, String descriptor, String signature, String[] exceptions) {
                found.add(name + descriptor);
                return null;
            }
        }, ClassReader.SKIP_CODE);
        return found;
    }

    @SuppressWarnings("unused")
    private static List<String> recipeList() {
        return new ArrayList<>(ForgeCapabilityMembers.recipes());
    }
}
