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
 * <h2>前提为什么改成显式构造</h2>
 *
 * <p>这一组原来靠「测试 JVM 里跑的是 classes 目录、没有包内清单」来造出「产物没有版本」那一态。
 * 从 {@code e2029e4e6}（链 seq 407）起 {@code generateVersionStamp} 把 {@code unimute-build.properties}
 * 收进 {@code sourceSets.main.resources}，于是**测试 classpath 上永远有版本戳**，那条前提不再成立。
 * CI run {@code 50425642843}（sha {@code 13a9252d6}）的原文：
 *
 * <pre>
 * UnversionedTitleSourceTest &gt; aBuildWithoutAPackagedVersionSaysSoOnTheTitle() FAILED
 *   前提不成立：测试 JVM 里已经有包内清单了，这条用例造不出「没有版本」的情形
 *   ==&gt; expected: &lt;unknown&gt; but was: &lt;0.1.0-beta1&gt;
 * </pre>
 *
 * <p>所以那一态改由用例显式构造：标题拼法是纯函数 {@link UnimuteEntry#title}，产品走的是同一个函数
 * （{@link UnimuteEntry#versionString(String)} 只负责把四样输入取出来）。判据一条没放宽——
 * 每条用例仍旧钉住具体的串首、串尾、以及「两条串唯一的区别」。
 *
 * <h2>反例那一侧</h2>
 *
 * <p>只做正例的判据可能永远在加、从不区分：所以下面同时钉住「有真实版本时不加」「两种缺法说的是两句话」
 * （{@code absent} 与「戳从别处读到了」不是同一件事），以及戳在但读不全时只说缺版本。
 */
class UnversionedTitleSourceTest {

    /** 「产物没有版本、整份戳也没有」那一态：版本与戳两处都是 unknown。 */
    private static final String NO_STAMP_TITLE =
            UnimuteEntry.title(BuildStamp.MISSING, "1.20.1", " - " + BuildStamp.UNKNOWN, "absent");

    /** 同一态下标题尾部那一句（由产品同一个纯函数给出，不另写一份字面量）。 */
    private static final String NO_STAMP_NOTE = UnimuteEntry.versionNote(true, "absent");

    @Test
    void aBuildWithoutAPackagedVersionSaysSoOnTheTitle() {
        assertTrue(NO_STAMP_TITLE.startsWith("Unimute " + BuildStamp.MISSING + " (1.20.1)"),
                "回退值本身要留在串里（它是产物自报的那一格），实际: " + NO_STAMP_TITLE);
        assertTrue(NO_STAMP_TITLE.endsWith(" / " + NO_STAMP_NOTE),
                "标题尾部必须写出「这一格缺的是什么」，实际: " + NO_STAMP_TITLE + " / note=" + NO_STAMP_NOTE);
        assertTrue(NO_STAMP_NOTE.contains("version"),
                "来源那一句里得出现 version，否则玩家读不出是版本没打包: " + NO_STAMP_NOTE);
        // 两个 unknown 叠成「unknown (1.20.1) - unknown / …」读起来像两件缺失，而原因只有一句。
        assertEquals("Unimute unknown (1.20.1) / " + NO_STAMP_NOTE, NO_STAMP_TITLE,
                "版本与戳两处 unknown 叠着出现了，那正是这张截图里的读法: " + NO_STAMP_TITLE);
    }

    @Test
    void aPackagedVersionIsShownWithoutTheSourceNote() {
        String text = UnimuteEntry.title("0.9.9", "1.20.1", " - 55a81f89", "entry-jar");
        assertEquals("Unimute 0.9.9 (1.20.1) - 55a81f89", text,
                "真实版本必须原样在串首，构建戳照旧跟着，一个字都不许多加，实际: " + text);
        assertEquals("", UnimuteEntry.versionNote(false, "entry-jar"),
                "有真实版本时来源那一句必须是空串（标题一个字都不加）");
        assertFalse(text.contains("not packaged") || text.contains("build stamp"),
                "有真实版本时不许再挂「没有版本/没有戳」那一截，实际: " + text);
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
     * 戳在但读不全（{@code entry-jar-incomplete}：构建期写了戳、字段却缺项）时，只缺版本、不缺点戳。
     *
     * <p>这一态不是假想的：{@code generateVersionStamp} 写的戳恰好缺 {@code tree=}，
     * 于是每份构建出来的产物都落在这里（见 {@link BuildStamp#of} 的「三格缺一即整条作废」）。
     */
    @Test
    void anUnreadableStampSaysOnlyTheVersionIsMissing() {
        assertEquals("Unimute unknown (1.20.1) / version not packaged",
                UnimuteEntry.title(BuildStamp.MISSING, "1.20.1", " - " + BuildStamp.UNKNOWN, "entry-jar-incomplete"),
                "戳读了但不完整时只缺版本，标题必须这么说，且不许把两处 unknown 都摆出来");
    }

    /**
     * 差异本身可断言：两条标题唯一的区别就是版本本身、构建戳与来源那一截。
     *
     * <p>这条用例钉的是「屏幕说得出缺什么」这一点，而不是某一句文案：无清单时串尾必须是
     * ` / <versionNote(true, …)>`，有真实版本时串里连那个分隔符都不许出现（分隔符必须是 ASCII：这一串会烤进启动屏 PNG）。
     */
    @Test
    void theTitleDiffersOnlyByTheSourceNoteWhenNothingIsPackaged() {
        String versioned = UnimuteEntry.title("0.9.9", "1.20.1", " - 55a81f89", "entry-jar");
        String unversioned = NO_STAMP_TITLE;
        assertTrue(unversioned.endsWith(" / " + NO_STAMP_NOTE),
                "无清单时标题尾部必须跟着来源那一截，实际: " + unversioned);
        assertFalse(versioned.contains(" / "),
                "有真实版本时标题里不许出现来源那一截，实际: " + versioned);
        assertEquals(versioned.replace("0.9.9", BuildStamp.MISSING).replace(" - 55a81f89", "")
                        + " / " + NO_STAMP_NOTE, unversioned,
                "两条串唯一的区别只该是版本本身、构建戳与来源那一截: versioned=" + versioned
                        + " unversioned=" + unversioned);
    }
}
