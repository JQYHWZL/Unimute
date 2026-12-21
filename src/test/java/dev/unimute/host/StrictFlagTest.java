package dev.unimute.host;

import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.util.List;
import org.junit.jupiter.api.Test;

/**
 * {@code --strict} 只有一处判据：拼写在 {@link StrictFlag#FLAG}，判断在 {@link StrictFlag#present}。
 *
 * <h2>此前</h2>
 *
 * <p>入口 {@code UnimuteEntry.StrictMode.of} 用 {@code arguments.contains("--strict")}，宿主
 * {@code LoaderMain} 用参数循环里的 {@code STRICT_FLAG.equals(argument)}——两处各写一份。任何一侧开始接受
 * 新写法（{@code --strict=…}、{@code -strict}），另一侧就会静默不认，而症状是「加了 strict 却没拒」。
 *
 * <p>这条用例钉两件事：三个名字指向同一个串（{@code UnimuteEntry.STRICT}、{@code LoaderMain.STRICT_FLAG}、
 * {@link StrictFlag#FLAG}），以及「只认原样」这条边界。
 */
class StrictFlagTest {

    @Test
    void everyNamePointsAtTheSameFlag() {
        assertTrue(StrictFlag.FLAG.equals(dev.unimute.boot.UnimuteEntry.STRICT),
                "入口那份别名必须与唯一处同值：" + dev.unimute.boot.UnimuteEntry.STRICT);
        assertTrue(StrictFlag.FLAG.equals(dev.unimute.host.LoaderMain.STRICT_FLAG),
                "宿主那份别名必须与唯一处同值：" + dev.unimute.host.LoaderMain.STRICT_FLAG);
    }

    @Test
    void presenceIsExactAndCaseSensitive() {
        assertTrue(StrictFlag.present(List.of("--gameDir", "run", StrictFlag.FLAG)));
        assertFalse(StrictFlag.present(List.of("--gameDir", "run")), "没给就是没给");
        assertFalse(StrictFlag.present(List.of("--strictx")), "近似串不算：宽匹配会让拼错的参数静默生效");
        assertFalse(StrictFlag.present(List.of("--STRICT")), "大小写不同不算");
        assertFalse(StrictFlag.present(null), "null 参数列表不是「开了」");
    }
}
