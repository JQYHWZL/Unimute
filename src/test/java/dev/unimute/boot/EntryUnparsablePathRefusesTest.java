package dev.unimute.boot;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.io.ByteArrayOutputStream;
import java.io.PrintStream;
import java.lang.reflect.Method;
import java.nio.charset.StandardCharsets;
import java.util.Arrays;
import java.util.Locale;
import org.junit.jupiter.api.Test;

/**
 * A4（第二版，2026-12-22）：判据点的名字必须等于它做的事。
 *
 * <h2>这一条复现的原错</h2>
 *
 * <p>非法路径那一档的工厂叫 {@code refuseUnparsable}，行为却只是 {@code new GameDirectory.Unparsable(...)}
 * ——一个字节都没拒绝：没有判决行、没有退出码、没有落盘。名字骗人的代价不是难看：
 * 下一个读代码的人会以为「这里已经拒绝过」，于是把判决行搬进判据点；或者反过来，以为兜底那边还会再拒绝一次。
 *
 * <h2>为什么改成「抛」而不是「改名」</h2>
 *
 * <p>第一版只把名字去掉了，可是那条 catch 既不抛也不记拒绝记录，直接被 {@code SC002} 拦下——
 * 闸门的判据（抛 / 拒绝登记 / 结构上没有分支）与这里的事实一致：非法路径是一次<b>拒绝</b>，
 * 不是一个可以让调用方拿在手里、再自己决定怎么处理的值。所以现在判据点直接走唯一的拒绝汇
 * （{@link BootRefusal#refuse}，码 {@code USAGE}），退出码仍由 {@code refuse} 那张表给。
 *
 * <p>用例钉三件事：抛的是带码的 {@link BootRefusal}；原文在证据里；判据点自己不打印（判决行只有一个产出口）。
 */
class EntryUnparsablePathRefusesTest {

    /**
     * 跨平台都非法的路径：POSIX 只禁 NUL，Windows 禁的是 {@code < > : " | ? *} 里的字符。
     * 想同时命中两边的「非法路径字符」这一档，只有 NUL 一个选择——所以这条用例不再按平台跳过，
     * 而是先断言这个输入在当前平台真的会抛（抛不出来就是夹具坏了，硬失败，不是「这次没验」）。
     */
    private static final String ILLEGAL_PATH = "a\u0000b";

    @Test
    void anIllegalPathIsARefusalWithItsOriginalText() {
        assertThrows(java.nio.file.InvalidPathException.class, () -> java.nio.file.Path.of(ILLEGAL_PATH),
                "夹具坏了：这个输入在本平台没有触发非法路径，用例就没在验那一档");

        PrintStream original = System.out;
        ByteArrayOutputStream buffer = new ByteArrayOutputStream();
        BootRefusal refusal;
        try {
            System.setOut(new PrintStream(buffer, true, StandardCharsets.UTF_8));
            refusal = assertThrows(BootRefusal.class,
                    () -> UnimuteEntry.gameDirectoryOf(new String[] {"--gameDir", ILLEGAL_PATH}),
                    "非法路径必须是一条拒绝：既不是「没给」，也不是一个悄悄返回的值");
        } finally {
            System.setOut(original);
        }

        assertEquals(BootCode.USAGE, refusal.code(), "非法路径走参数错那一档的码");
        assertTrue(refusal.detail().contains(ILLEGAL_PATH),
                "原文要原样留着，拒绝时贴给人看：" + refusal.detail());
        assertEquals("", buffer.toString(StandardCharsets.UTF_8),
                "判据点打印了东西：判决行与退出码只有一个产出口（refuse），判据点只给码与证据。实际输出：" + buffer);
    }

    @Test
    void noJudgingPointCarriesARefusalNameWithoutRefusing() {
        boolean misleading = Arrays.stream(UnimuteEntry.class.getDeclaredMethods())
                .map(Method::getName)
                .anyMatch(name -> name.toLowerCase(Locale.ROOT).contains("refuseunparsable"));

        assertTrue(!misleading,
                "判据点又用回 refuseUnparsable 这个名字了：它要么抛、要么构造，名字必须与行为一致");
    }
}
