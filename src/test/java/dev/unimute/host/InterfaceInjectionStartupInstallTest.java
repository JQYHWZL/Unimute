package dev.unimute.host;

import static org.junit.jupiter.api.Assertions.assertDoesNotThrow;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.io.IOException;
import java.util.Optional;
import org.junit.jupiter.api.Test;

/**
 * 接口注入表必须在**产品路径**上装：装与不装是两条完全不同的加载链。
 *
 * <h2>这条用例钉住的缺陷</h2>
 *
 * <p>{@code InterfaceInjection.loadDefault()/install(...)} 此前只在 {@code LoaderMain} 被调，
 * {@code HostLauncher.assemble} 一次都不调。后果不是「少一条日志」：产品上 {@code table} 恒为 null，
 * {@code apply} 一律早退，Forge 的 {@code IForge*} 家族一个都没补进原版类——模组在
 * {@code cast IForgeItemStack} 或调 {@code IForgeItemStack#getBurnTime} 处链接期失败，
 * 而玩家看到的日志里只有一行 {@code table=absent}。
 *
 * <p>断言的是装配点自己的行为（{@link InterfaceInjection#installForStartup}）：
 * 随加载器发布的那份表在这条 classpath 上必须装得上，装完之后「缺席」这条事实必须消失。
 * 它不验证「注入真的改对了字节」——那要真游戏启动测试，不在本用例的能力范围内。
 */
class InterfaceInjectionStartupInstallTest {

    @Test
    void defaultTableInstallsWithoutAbsence() throws IOException {
        InterfaceInjection.installForStartup(Optional.empty());
        assertTrue(
                InterfaceInjection.absenceReason().isEmpty(),
                () -> "产品路径装完表之后不许再自述缺席: " + InterfaceInjection.absenceReason().orElse(""));
        // 装了表就得有命中面：一条都没有等于「装了个寂寞」，那与缺席同样是缺陷。
        assertFalse(
                InterfaceInjection.injectedClassCount() == 0,
                "表装上了却一个宿主类都没打算改：这份表与我们的索引对不上");
        // 自证行也必须从 table=absent 翻成 table=present。
        assertTrue(
                InterfaceInjection.line("test").contains("table=present"),
                () -> "自证行还写着表不在: " + InterfaceInjection.line("test"));
    }

    @Test
    void externalTableThatDoesNotExistIsNotSilentlyIgnored() {
        // 装不上要响：给一个不存在的路径必须抛，而不是留一个空表继续跑。
        assertDoesNotThrow(() -> InterfaceInjection.installForStartup(Optional.empty()));
        IOException broken = org.junit.jupiter.api.Assertions.assertThrows(
                IOException.class,
                () -> InterfaceInjection.installForStartup(Optional.of(java.nio.file.Path.of("no-such-table.tsv"))),
                "外部表读不到必须抛，由调用方转成带码拒绝");
        assertTrue(broken.getMessage() != null && !broken.getMessage().isBlank(), "抛出来要带得上原因");
    }
}
