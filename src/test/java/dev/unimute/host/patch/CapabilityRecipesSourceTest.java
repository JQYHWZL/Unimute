package dev.unimute.host.patch;

import static org.junit.jupiter.api.Assertions.assertEquals;

import dev.unimute.inject.patch.ClassPatchAppender;
import dev.unimute.inject.patch.ForgeVanillaPatchTable;
import java.util.Set;
import java.util.TreeSet;
import org.junit.jupiter.api.Test;

/**
 * 测试镜像 {@link CapabilityRecipes} 必须与产品表同源：**两边各自从 {@code ForgeVanillaPatchTable} 挑一遍，
 * 结果逐条相等**。
 *
 * <p>为什么要有这条：镜像一旦开始自己写配方（而不是从表里挑），它就会漂成第二份实现——那时用例会继续绿，
 * 但它验的不再是产品走的那条路。这正是本仓反复咬的「两个入口」形态，用一条断言把它钉死。
 */
class CapabilityRecipesSourceTest {

    private static final String DECLARED_BY = "net/minecraftforge/common/capabilities/ICapabilityProvider";

    @Test
    void theMirrorAndTheProductTablePickTheSameRows() {
        Set<String> fromTable = new TreeSet<>();
        for (ForgeVanillaPatchTable.Entry entry : ForgeVanillaPatchTable.entries()) {
            if (!DECLARED_BY.equals(entry.declaredBy())) {
                continue;
            }
            for (ClassPatchAppender.Member member : entry.members()) {
                fromTable.add(entry.targetClass() + "#" + member.name() + member.descriptor());
            }
        }

        assertEquals(fromTable, new TreeSet<>(CapabilityRecipes.recipes()),
                "镜像给出的配方必须与产品表逐条相等（漂成第二份实现时这条先红）");
        assertEquals(fromTable.size(), 6,
                "能力配方是三类 × 两条（1 参 / 2 参）：多一条就是替上游发明成员，少一条就是漏重载: " + fromTable);
    }
}
