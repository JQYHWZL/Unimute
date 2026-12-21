package dev.unimute.host;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNotEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;

import dev.unimute.failure.FailureKind;
import dev.unimute.failure.LoadReport;
import java.util.ArrayList;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Set;
import org.junit.jupiter.api.Test;

/**
 * 接缝算好的归属必须走到判决行上（审③ R3-2）。
 *
 * <p>缺陷原形：{@code LaunchRefused} 在抛出处就带着归属（{@code AT} 冲突记 {@code MOD_CONFLICT}、
 * 模组 id 重名记 {@code MOD_DEFECT}），但入口只拿**码串**去问 {@code BootJudgement.layerOf}，
 * 那张表只认 {@code GAME_MAIN_THREW} 与崩溃码，其余一律 {@code host-loader}——于是
 * 「两件模组撞车」在判决行上被写成「加载器坏了」，玩家也看不到是哪两件。
 *
 * <p>所以判据要钉住两头：①归属 → {@code subject=} 的表**由 {@link FailureKind} 决定**，模组侧的两档
 * 不许折回 {@code host-loader}；②归属来自抛出处（同一个码可以落不同归属），不许再按码名重算。
 */
class RefusalKindReachesTheDecisionLineTest {

    @Test
    void onlyTheLoaderOwnKindsMayBeWrittenAsHostLoader() {
        Set<String> subjects = new LinkedHashSet<>();
        for (FailureKind kind : FailureKind.values()) {
            String subject = HostLauncher.LaunchRefused.subjectOf(kind);
            assertFalse(subject.isBlank(), kind + " 的 subject 不许是空白");
            assertTrue(subjects.add(subject), kind + " 与另一档共用了同一个 subject=" + subject + "，判决行就分不出谁的事");
            if (kind != FailureKind.LOADER_DEFECT) {
                assertNotEquals("host-loader", subject,
                        kind + " 的拒绝被写成加载器侧——模组冲突/模组缺陷/安装侧都不许冒充我们的装配失败");
            }
        }
        assertEquals("host-loader", HostLauncher.LaunchRefused.subjectOf(FailureKind.LOADER_DEFECT),
                "加载器自己的那一档仍写 host-loader（这是玩家/我们要去查装配的那一条）");
    }

    @Test
    void theKindComesFromTheThrowingSiteNotFromTheCodeName() {
        HostLauncher.LaunchRefused conflict = new HostLauncher.LaunchRefused(
                "MOD_DUPLICATE_ID", "两件制品声明同一个 id：create 与 create（复制品）", null, FailureKind.MOD_CONFLICT);
        assertEquals(FailureKind.MOD_CONFLICT, conflict.kind(),
                "归属是抛出处给的证据，不许在消费者那里按码名重新算");
        assertEquals("mod-conflict", HostLauncher.LaunchRefused.subjectOf(conflict.kind()),
                "冲突那一档的 subject 必须点出「两边撞车」，不许写成 host-loader");

        HostLauncher.LaunchRefused defaulted = new HostLauncher.LaunchRefused("SOME_CODE", "证据", null);
        assertEquals(FailureKind.LOADER_DEFECT, defaulted.kind(),
                "不写归属的抛出处按「证据不足归加载器」处理（规则 3：不确定就默认拒绝）");
    }

    @Test
    void theHostSideLedgerLineCarriesTheMappedSubject() {
        List<String> ledger = new ArrayList<>();

        HostLauncher.writeReport(List.of("--username", "Player"), LoadReport.empty(), Set.of(), ledger::add);

        assertEquals(1, ledger.size(), "拿不到 gameDir 只该留一行: " + ledger);
        assertTrue(ledger.get(0).contains("subject=host-loader"),
                "那一行必须带按归属算出的 subject，否则读者还得自己按码名猜: " + ledger.get(0));
    }
}
