package dev.unimute.host.patch;

import dev.unimute.inject.patch.ClassPatchAppender;
import dev.unimute.inject.patch.ForgeVanillaPatchTable;
import java.util.LinkedHashSet;
import java.util.Set;
import org.objectweb.asm.Opcodes;
import org.objectweb.asm.Type;

/**
 * 测试专用镜像：**只把产品那条路包一层**（表行 -> ForgePatchMembers -> 程序化 donor），不另立实现。
 *
 * <p>为什么需要它：能力配方原来是独立的 ForgeCapabilityMembers，现在并进了
 * ForgeVanillaPatchTable（一张表、一处装配点）。既有用例要验的是「这三类上长出的成员对不对」，
 * 它们不该各自去拼 donor 函数——所以这里只做「按根类挑出表里那两条行、交给产品的补丁器」，
 * 常量与配方清单都**从表里读**，不抄第二份。
 */
final class CapabilityRecipes {

    static final String BLOCK_ENTITY = "net/minecraft/class_2586";
    static final String ENTITY = "net/minecraft/class_1297";
    static final String ITEM_STACK = "net/minecraft/class_1799";

    static final String CAPABILITY = "Lnet/minecraftforge/common/capabilities/Capability;";
    static final String DIRECTION = "Lnet/minecraft/class_2350;";
    static final String LAZY = "Lnet/minecraftforge/common/util/LazyOptional;";
    static final String PROVIDER = "Lnet/minecraftforge/common/capabilities/ICapabilityProvider;";

    private static final String DECLARED_BY = "net/minecraftforge/common/capabilities/ICapabilityProvider";

    private CapabilityRecipes() {}

    /** 这三类由能力成员负责：从表里读，不在这里另写一份。 */
    static Set<String> targetClasses() {
        Set<String> roots = new LinkedHashSet<>();
        for (ForgeVanillaPatchTable.Entry entry : ForgeVanillaPatchTable.entries()) {
            if (DECLARED_BY.equals(entry.declaredBy())) {
                roots.add(entry.targetClass());
            }
        }
        return roots;
    }

    /** 配方清单：(根声明类, name, descriptor) 三元，逐条来自表行。 */
    static Set<String> recipes() {
        Set<String> recipes = new LinkedHashSet<>();
        for (ForgeVanillaPatchTable.Entry entry : ForgeVanillaPatchTable.entries()) {
            if (!DECLARED_BY.equals(entry.declaredBy())) {
                continue;
            }
            for (ClassPatchAppender.Member member : entry.members()) {
                recipes.add(entry.targetClass() + "#" + member.name() + member.descriptor());
            }
        }
        return recipes;
    }

    /** 走产品那条路补一次：表行 + 程序化 donor。 */
    static byte[] patch(String internalName, byte[] original) {
        return new ForgePatchMembers(label -> ProgrammaticDonors.bytes(label).orElse(null))
                .patch(internalName, original);
    }

    /** JVMS 2.6.1：(access & ACC_STATIC) ? 0 : 1 个 this 字 + 参数按宽度累加。 */
    static int maxLocals(int access, String descriptor) {
        int locals = (access & Opcodes.ACC_STATIC) == 0 ? 1 : 0;
        for (Type argument : Type.getArgumentTypes(descriptor)) {
            locals += argument.getSize();
        }
        return locals;
    }
}
