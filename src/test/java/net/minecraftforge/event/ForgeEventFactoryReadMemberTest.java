package net.minecraftforge.event;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertSame;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

import org.junit.jupiter.api.Test;

/**
 * {@link ForgeEventFactory#readMember} 必须分清三种结局：成员不存在 / 成员调用了但抛 / 没有访问权限。
 *
 * <p>此前三种都返回 {@code null}，于是上游「直接调用同一个成员、异常原样冒出去」的语义被改写成
 * 「这条补丁不存在」：调用方 {@code playerDataFolder} 拿到 {@code null} 就退回原版字段，再取不到就
 * 带 {@code PATCH_SURFACE_ABSENT} 抛——**真正的原因（游戏自己的 getter 抛了）在日志里一个字都没有**。
 * 那不是「解释得不够清楚」，是归因错到了另一件事上。
 */
class ForgeEventFactoryReadMemberTest {

    /** 只有这个 getter，而且它抛。 */
    static final class ThrowingMember {
        public String getPlayerDataFolder() {
            throw new IllegalStateException("存档目录算不出来（用例构造）");
        }
    }

    /** 只有私有字段，没有 getter：走上游那条「退回字段」的路。 */
    static final class FieldOnly {
        private final String value = "存档目录";

        @SuppressWarnings("unused")
        private String getPlayerDataFolder() {
            return value;
        }
    }

    /** 什么都没有：这是「补丁没生效」的合法形态。 */
    static final class NothingHere {
    }

    /** 修前红的这一条：成员抛了，我们却答 null。 */
    @Test
    void throwingMemberIsNotReportedAsAbsent() {
        IllegalStateException failure = assertThrows(IllegalStateException.class,
                () -> ForgeEventFactory.readMember(new ThrowingMember(), "getPlayerDataFolder"),
                "成员存在且抛了，不许答 null——那会被调用方读成「补丁成员不存在」");

        assertTrue(failure.getMessage().contains(dev.unimute.failure.HostCodes.SHIM_PATCH_MEMBER_INVOKE),
                "必须带码： " + failure.getMessage());
        assertTrue(failure.getMessage().contains("getPlayerDataFolder"),
                "必须点名成员： " + failure.getMessage());
        assertTrue(failure.getMessage().contains("存档目录算不出来（用例构造）"),
                "必须带远端首帧（原因原文），否则读日志的人仍不知道是谁抛的： " + failure.getMessage());
    }

    /** 远端异常作为 cause 保留：调用方按 cause 还能分辨这是游戏自己抛的。 */
    @Test
    void remoteCauseIsPreserved() {
        IllegalStateException failure = assertThrows(IllegalStateException.class,
                () -> ForgeEventFactory.readMember(new ThrowingMember(), "getPlayerDataFolder"));

        assertSame(IllegalStateException.class, failure.getCause().getClass(), "cause 就是远端那个异常");
    }

    /** 成员确实不存在：答 null（合法语义，调用方退回另一条路）。 */
    @Test
    void absentMemberStillAnswersNull() {
        assertNull(ForgeEventFactory.readMember(new NothingHere(), "getPlayerDataFolder"),
                "名字不在类上 = 补丁没生效，这条是合法形态");
    }

    /** 只有私有 getter/字段时照旧取得到：可见性不是「不存在」。 */
    @Test
    void privateFieldIsReadable() {
        assertEquals("存档目录", ForgeEventFactory.readMember(new FieldOnly(), "value"));
    }
}
