package dev.unimute.boot;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNotEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;

import org.junit.jupiter.api.Test;

/**
 * 标题上的版本串：**没有包内清单时，来源要看得出**。
 *
 * <h2>修的是什么</h2>
 *
 * <p>用户截图里窗口标题是 {@code Unimute 0.0.0-unversioned (1.20.1) - unknown}：两个 unknown（版本回退值、
 * 构建戳）谁也没说自己是什么，玩家会把 {@code 0.0.0-unversioned} 读成一个正常版本号。现在落到回退值时
 * 标题尾部写出这一格缺的是什么（{@link UnimuteEntry#versionNote}），有真实版本时一个字都不加。
 *
 * <h2>前提与它的证伪</h2>
 *
 * <p>「写出处」那一支只有在 {@code BuildStamp.version()} 拿到回退值时才能造出来，而测试 JVM 里跑的是
 * classes 目录（没有 manifest）——这正是冻结用例 {@code PlayerVisibleVersionTest} 已经在用的同一条前提。
 * 第一条用例先断言这条前提成立：前提一变就红在那句上，而不是红在「标题少了一截」上。
 *
 * <h2>反例那一侧</h2>
 *
 * <p>只做正例的判据可能永远在加、从不区分：所以第二条用例同时钉住「有真实版本时不加」与
 * 「两种缺法说的是两句话」（{@code absent} 与「戳从别处读到了」不是同一件事）。
 */
class UnversionedTitleSourceTest {

    @Test
    void aBuildWithoutAPackagedVersionSaysSoOnTheTitle() {
        assertEquals(BuildStamp.UNVERSIONED, BuildStamp.version(),
                "前提不成立：测试 JVM 里已经有包内清单了，这条用例造不出「没有版本」的情形");
        String previous = System.getProperty("minecraft.launcher.version");
        try {
            System.clearProperty("minecraft.launcher.version");
            String text = UnimuteEntry.versionString("1.20.1");
            String note = UnimuteEntry.versionNote(true, BuildStamp.current().source());
            assertTrue(text.startsWith("Unimute " + BuildStamp.UNVERSIONED + " (1.20.1)"),
                    "回退值本身要留在串里（它是产物自报的那一格），实际: " + text);
            assertTrue(text.endsWith(" / " + note),
                    "标题尾部必须写出「这一格缺的是什么」，实际: " + text + " / note=" + note);
            assertTrue(note.contains("version"),
                    "来源那一句里得出现 version，否则玩家读不出是版本没打包: " + note);
        } finally {
            restore(previous);
        }
    }

    @Test
    void aPackagedVersionIsShownWithoutTheSourceNote() {
        String previous = System.getProperty("minecraft.launcher.version");
        try {
            System.setProperty("minecraft.launcher.version", "0.9.9");
            String text = UnimuteEntry.versionString("1.20.1");
            assertTrue(text.startsWith("Unimute 0.9.9 (1.20.1)"),
                    "真实版本必须原样在串首，实际: " + text);
            assertEquals("", UnimuteEntry.versionNote(false, BuildStamp.current().source()),
                    "有真实版本时来源那一句必须是空串（标题一个字都不加）");
            assertFalse(text.contains("not packaged") || text.contains("build stamp"),
                    "有真实版本时不许再挂「没有版本/没有戳」那一截，实际: " + text);
        } finally {
            restore(previous);
        }
    }

    @Test
    void theNoteSeparatesTheTwoWaysOfHavingNoVersion() {
        String fromNothing = UnimuteEntry.versionNote(true, "absent");
        String fromStampOnly = UnimuteEntry.versionNote(true, "property");
        assertTrue(fromNothing.contains("build stamp"),
                "整份清单都没有时，戳也没有——那句必须点名 build stamp: " + fromNothing);
        assertTrue(fromStampOnly.contains("version") && !fromStampOnly.contains("build stamp"),
                "戳从别处读到了就只缺版本，不该把 build stamp 一起算进缺失: " + fromStampOnly);
        assertNotEquals(fromNothing, fromStampOnly, "两种缺法不许说成同一句");
    }

    /**
     * 差异本身可断言：两条 `versionString` 唯一的区别就是来源那一截。
     *
     * <p>这条用例钉的是「屏幕说得出缺什么」这一点，而不是某一句文案：无清单时串尾必须是
     * ` / <versionNote(true, …)>`，有真实版本时串里连那个分隔符都不许出现（分隔符必须是 ASCII：这一串会烤进启动屏 PNG）。
     */
    @Test
    void theTitleDiffersOnlyByTheSourceNoteWhenNothingIsPackaged() {
        assertEquals(BuildStamp.UNVERSIONED, BuildStamp.version(),
                "前提不成立：测试 JVM 里已经有包内清单了，这条用例造不出「无清单」那一态");
        String previous = System.getProperty("minecraft.launcher.version");
        try {
            System.clearProperty("minecraft.launcher.version");
            String unversioned = UnimuteEntry.versionString("1.20.1");
            System.setProperty("minecraft.launcher.version", "0.9.9");
            String versioned = UnimuteEntry.versionString("1.20.1");
            String note = UnimuteEntry.versionNote(true, BuildStamp.current().source());
            assertTrue(unversioned.endsWith(" / " + note),
                    "无清单时标题尾部必须跟着来源那一截，实际: " + unversioned);
            assertFalse(versioned.contains(" / "),
                    "有真实版本时标题里不许出现来源那一截，实际: " + versioned);
            assertEquals(versioned.replace("0.9.9", BuildStamp.UNVERSIONED) + " / " + note, unversioned,
                    "两条串唯一的区别只该是版本本身与来源那一截: versioned=" + versioned
                            + " unversioned=" + unversioned);
        } finally {
            restore(previous);
        }
    }

    /** 还原系统属性：`@BeforeEach` 之外的状态一律在这里收拾，别让下一条用例继承。 */
    private static void restore(String previous) {
        if (previous == null) {
            System.clearProperty("minecraft.launcher.version");
        } else {
            System.setProperty("minecraft.launcher.version", previous);
        }
    }
}
