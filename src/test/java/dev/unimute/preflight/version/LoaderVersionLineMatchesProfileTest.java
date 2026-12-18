package dev.unimute.preflight.version;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;

import dev.unimute.depend.LoaderVersionLine;
import dev.unimute.preflight.host.MappingProfile;
import java.util.ArrayList;
import java.util.List;
import java.util.Optional;
import org.junit.jupiter.api.Test;

/**
 * `depend/LoaderVersionLine` 与 `profiles/*.json` 的版本线**不许各持一份**。
 *
 * <p>这条用例是按**行为**比的，不是按字段比的：它只问「对这个编号，你答哪个 MC 版本」。
 * 所以 176 把静态表换成读档案之后，这条用例照样成立而且照样有意义——它比的是两个入口
 * 给出的答案，而不是它们内部长什么样。
 *
 * <p>两个方向都查，只查一个方向的判据等于没查：
 *
 * <ul>
 *   <li>档案里有的编号 → 加载器必须答出**同一个** MC 版本（差一个就是两处数据漂了）；</li>
 *   <li>档案里没有的编号 → 加载器必须答「不知道」，不许凭自己的表多认一条。</li>
 * </ul>
 */
class LoaderVersionLineMatchesProfileTest {

    private static final List<String> CODED_LOADERS = List.of("forge", "neoforge");

    @Test
    void everyProfileLineIsAnsweredTheSameByTheLoaderSide() {
        List<String> disagreements = new ArrayList<>();
        for (String loader : CODED_LOADERS) {
            for (MappingProfile.VersionLine declared : ProfileSpecs.loaderLines(loader)) {
                Optional<String> answered = LoaderVersionLine.mcVersionOf(loader, declared.line());
                if (!answered.equals(Optional.of(declared.minecraftVersion()))) {
                    disagreements.add(loader + " " + declared.line() + "：档案写 "
                            + declared.minecraftVersion() + "，加载器答 " + answered.orElse("（不知道）"));
                }
            }
        }
        assertEquals(List.of(), disagreements,
                "版本线只能有一份数据：档案里的每一行，加载器侧必须答出同一个版本");
    }

    @Test
    void theLoaderSideKnowsNoLineTheProfileDoesNot() {
        assertEquals(Optional.empty(), LoaderVersionLine.mcVersionOf("forge", "48.0"),
                "档案里没有 forge 48.0，加载器侧也不许自己多认一条");
        assertEquals(Optional.empty(), LoaderVersionLine.mcVersionOf("neoforge", "21.2"),
                "档案里没有 neoforge 21.2，加载器侧也不许自己多认一条");
    }

    @Test
    void theHumanReadableLineListComesFromTheSameTable() {
        for (String loader : CODED_LOADERS) {
            String line = LoaderVersionLine.knownLines(loader);
            List<String> listed = new ArrayList<>();
            for (String token : line.substring(loader.length()).trim().split("、")) {
                if (!token.isBlank()) {
                    listed.add(token.trim());
                }
            }
            // 「43」与「43.0」是同一条编号的两种写法：比的是编号本身，不是打印格式。
            List<String> declared = ProfileSpecs.loaderLines(loader).stream()
                    .map(declaredLine -> canonical(declaredLine.line()))
                    .toList();
            // 比集合不比次序：给人读的那一行按「最常用的一代在前」排，`loaderLines` 按编号升序排，
            // 次序是表现，集合才是数据。
            assertEquals(new java.util.TreeSet<>(declared),
                    new java.util.TreeSet<>(listed.stream()
                            .map(LoaderVersionLineMatchesProfileTest::canonical).toList()),
                    "拒绝理由里那一行「我们认得哪些编号」必须与档案同源：" + line);
        }
    }

    /**
     * 给人读的那一行**逐字钉住**：现在它印 `43`，而档案写 `43.0`。
     *
     * <p>这不是「上游的毛病」、也不是「表现细节无所谓」——**这是我们自己两处不一致**（项目规则：
     * 只有能用改我们自己的代码消除的，就必须修）。修法是把 `LoaderVersionLine#knownLines` 改成
     * 打印档案里的原样编号，让玩家看到的编号就是我们查表用的编号。
     *
     * <p>在修之前，这条断言的作用是**不许它变**：谁把格式改成第三种写法（`43.0.0`、`43`、`43.0`
     * 之外的东西），这里立刻红；修好之后这条会红一次，同时把期望值改成档案写法即可。
     */
    @Test
    void thePrintedLineIsPinnedSoItCannotDriftIntoAThirdShape() {
        assertEquals("forge 43、44、45、46、47.1", LoaderVersionLine.knownLines("forge"));
        assertEquals("neoforge 47.1、20.2、20.4、20.6、21、21.1", LoaderVersionLine.knownLines("neoforge"));
    }

    /**
     * 「43」与「43.0」是同一条编号：比**语义**时归一，比**打印**时逐字钉住（见上一条用例）。
     * 归一不是替这处不一致开脱，只是让「集合对不对」与「印得对不对」两条判据各管一件事。
     */
    private static String canonical(String line) {
        return line.contains(".") ? line : line + ".0";
    }

    @Test
    void aLoaderWithoutACodedLineListSaysSoInsteadOfInventingOne() {
        assertTrue(LoaderVersionLine.knownLines("fabric").contains("没有编号线可列"),
                "fabric 的编号不编码 MC 版本，文案必须这么答，而不是编一条");
    }
}
