package dev.unimute.host;

import static org.junit.jupiter.api.Assertions.assertTrue;
import static org.junit.jupiter.api.Assertions.fail;

import org.junit.jupiter.api.Test;

/**
 * 编译视图装静态成员补丁时，只有两种合法结局：装上（{@code targets>0}）或带码拒。
 * 「静默装了 0 个目标」不合法——那正是这条修复要消灭的形态。
 *
 * <p>为什么要一条用例盯这个：补丁成员是「模组与我们的垫片直接调原版类上的成员」那条路。编译视图不装它，
 * 垫片里就写不出 {@code ItemStack#getCapability} 这类真实现，只能在编译期假装没有——而运行期是有的。
 *
 * <p>测试进程的 classpath 上没有 {@code libs/patch-donors}（那只 jar 只挂在 {@code widenCompileView} 上），
 * 所以这里通常走「带码拒」那一支；真有 donor 时走另一支。两支都不允许「什么都没装也不说」。
 * 编译视图真装上了几个目标，以生成日志里的 {@code compile-view static-member-patch targets=…} 为准。
 */
class CompileViewStaticMemberPatchTest {

    @Test
    void installingPatchMembersNeverEndsInASilentZero() {
        try {
            CompileView.installStaticMemberPatches();
        } catch (IllegalStateException refused) {
            assertTrue(refused.getMessage() != null
                            && refused.getMessage().startsWith("COMPILE_VIEW_PATCH_DONORS_ABSENT"),
                    "donor 不在时必须带码拒（说明缺哪件产物、怎么挂上），不许换一种说法: " + refused.getMessage());

            return;
        }
        int targets = StaticMemberPatch.targetCount();
        assertTrue(targets > 0,
                "装了却一个目标类都没有：成员一个也不会长出来，而日志里看不出区别");
    }
}
