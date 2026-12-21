package net.minecraftforge.server.permission;

import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

import dev.unimute.host.RegistryBridge;
import org.junit.jupiter.api.Test;

/**
 * {@code PermissionAPI} 的四个入口是**同一个事实**（本宿主没有权限处理器）的四种结局，口径必须一致。
 *
 * <h2>此前的问题</h2>
 *
 * <p>{@code getActivePermissionHandler()} 答 {@code null}、{@code getPermission} 带码抛——同一件事两处口径，
 * 而两处读起来都「合理」，于是没有人发现它们是同一件事。这一组钉三件事：两种结局各自是上游允许的表示、
 * 都从同一个判据点派生、且都要在缺口表里留一行（「没做」不能让玩家以为是「没有权限系统」）。
 */
class PermissionAPIConsistencyTest {

    @Test
    void noActiveHandlerIsUpstreamsNullNotAFakeValue() {
        assertNull(PermissionAPI.getActivePermissionHandler(),
                "上游用 null 表示「没有处理器」；返回一个假的实现 id 会让模组按不存在的处理器分支走");
    }

    @Test
    void permissionQueriesRefuseWithACode() {
        UnsupportedOperationException failure = assertThrows(UnsupportedOperationException.class,
                () -> PermissionAPI.getPermission(null, null),
                "查询权限时没有处理器可问：给默认值等于编造玩家的真实权限");
        assertTrue(failure.getMessage().contains("权限处理器"), failure.getMessage());

        assertThrows(UnsupportedOperationException.class,
                () -> PermissionAPI.getOfflinePermission(java.util.UUID.randomUUID(), null),
                "离线查询走同一条判断");
    }

    @Test
    void bothOutcomesAreRecordedAsGaps() {
        PermissionAPI.getActivePermissionHandler();
        assertThrows(UnsupportedOperationException.class, () -> PermissionAPI.getPermission(null, null));

        StringBuilder recorded = new StringBuilder();
        for (var gap : RegistryBridge.gapsForTest()) {
            recorded.append(gap).append('\n');
        }
        String text = recorded.toString();
        assertTrue(text.contains("PermissionAPI#getActivePermissionHandler"), text);
        assertTrue(text.contains("PermissionAPI#getPermission"), text);
        assertFalse(text.contains("HAS_ACTIVE_HANDLER 是常量 false"),
                "记录里不许出现内部断言消息：" + text);
    }
}
