package dev.unimute.boot;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertInstanceOf;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.io.ByteArrayOutputStream;
import java.io.PrintStream;
import java.lang.reflect.Method;
import java.nio.charset.StandardCharsets;
import java.util.Arrays;
import java.util.Locale;
import org.junit.jupiter.api.Assumptions;
import org.junit.jupiter.api.Test;

/**
 * A4：判据点的名字必须等于它做的事。
 *
 * <h2>这一条复现的原错</h2>
 *
 * <p>非法路径那一档的工厂叫 {@code refuseUnparsable}，行为却只是 {@code new GameDirectory.Unparsable(...)}
 * ——一个字节都没拒绝：没有判决行、没有退出码、没有落盘。名字骗人的代价不是难看：
 * 下一个读代码的人会以为「这里已经拒绝过」，于是把判决行/退出码搬进判据点，一次参数错就被打上两种剧情；
 * 或者反过来，以为兜底那边还会再拒绝一次，结果两头都没有。
 *
 * <p>现在判据点直接构造，捕获块里写着「这里只构造证据，不定码」。用例钉两件事：
 * 判据点<b>不打印</b>；那个名字不许回来。把缺陷形态（判据点顺手打印一行）放回去，第一条立刻红。
 */
class EntryUnparsableIsAConstructorTest {

    private static final boolean WINDOWS =
            System.getProperty("os.name", "").toLowerCase(Locale.ROOT).contains("win");

    @Test
    void theUnparsableJudgingPointOnlyConstructsEvidence() {
        Assumptions.assumeTrue(WINDOWS, "只有 Windows 有「非法路径字符」这一档");

        PrintStream original = System.out;
        ByteArrayOutputStream buffer = new ByteArrayOutputStream();
        UnimuteEntry.GameDirectory resolved;
        try {
            System.setOut(new PrintStream(buffer, true, StandardCharsets.UTF_8));
            resolved = UnimuteEntry.gameDirectoryOf(new String[] {"--gameDir", "a<b"});
        } finally {
            System.setOut(original);
        }

        UnimuteEntry.GameDirectory.Unparsable unparsable = assertInstanceOf(
                UnimuteEntry.GameDirectory.Unparsable.class, resolved, "非法路径必须是单独一档证据");
        assertEquals("a<b", unparsable.value(), "原文要原样留着，拒绝时贴给人看");
        assertEquals("", buffer.toString(StandardCharsets.UTF_8),
                "判据点打印了东西：定码、判决行与退出码只有一个地方产出（refuse），"
                        + "判据点只构造证据。实际输出：" + buffer);
    }

    @Test
    void noJudgingPointCarriesARefusalName() {
        boolean misleading = Arrays.stream(UnimuteEntry.class.getDeclaredMethods())
                .map(Method::getName)
                .anyMatch(name -> name.toLowerCase(Locale.ROOT).contains("refuseunparsable"));

        assertTrue(!misleading,
                "判据点又用回 refuse* 这个名字了：它只构造 GameDirectory.Unparsable，不拒绝任何东西。"
                        + "要么改回名字，要么把行为改成真的拒绝——两者必须一致");
    }
}
