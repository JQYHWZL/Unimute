package dev.unimute.host;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertSame;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.io.ByteArrayOutputStream;
import java.io.PrintStream;
import java.nio.charset.StandardCharsets;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.Test;

/**
 * 判决与自证行的写出口必须**劫持不到**。
 *
 * <h2>它钉的是哪一次攻击</h2>
 *
 * <p>判决与自证行过去走 {@code System.out.println(...)}，而 {@code System.out} 是个可替换的静态字段。
 * 模组在 {@code <clinit>} 里一句 {@code System.setOut(...)}，此后我们每一条 {@code refusal}/{@code PASS}/
 * 自证行都写进模组给的那条流：检测脚本读到零个判决行（记「没跑起来」），或者模组自己打一行 {@code PASS}
 * 把整次验收骗过去。
 *
 * <p>判据：{@link HostJournal#seal} 之后，即使「模组」替换了 {@code System.out}，
 * 从 {@link HostJournal#out()} 写出去的行仍然落在**启动时那条真实流**上；而被替换的那条流里一个字都没有。
 */
class HostJournalTest {

    private final PrintStream originalOut = System.out;

    @AfterEach
    void restore() {
        System.setOut(this.originalOut);
        HostJournal.unsealForTest();
    }

    @Test
    void aHijackedSystemOutCannotDivertTheVerdict() {
        ByteArrayOutputStream real = new ByteArrayOutputStream();
        PrintStream sealed = new PrintStream(real, true, StandardCharsets.UTF_8);
        HostJournal.seal(sealed);
        assertSame(sealed, HostJournal.out(), "钉住之后写出口就是那条真实流");

        ByteArrayOutputStream hijacked = new ByteArrayOutputStream();
        System.setOut(new PrintStream(hijacked, true, StandardCharsets.UTF_8));
        System.out.println("PASS 这条是模组伪造的");

        HostJournal.out().println("REFUSED example.jar code=MOD_DEFECT");
        assertTrue(real.toString(StandardCharsets.UTF_8).contains("REFUSED example.jar"),
                "判决必须落在启动时那条流上，实际: " + real.toString(StandardCharsets.UTF_8));
        assertTrue(real.toString(StandardCharsets.UTF_8).indexOf("PASS 这条是模组伪造的") < 0,
                "模组自打的 PASS 不许出现在真实流里");
        assertEquals("PASS 这条是模组伪造的" + System.lineSeparator(),
                hijacked.toString(StandardCharsets.UTF_8),
                "被替换的流只该收到模组自己的那行");
    }

    @Test
    void theFirstSealWinsAndALaterHijackCannotReSeal() {
        ByteArrayOutputStream real = new ByteArrayOutputStream();
        PrintStream sealed = new PrintStream(real, true, StandardCharsets.UTF_8);
        HostJournal.seal(sealed);

        ByteArrayOutputStream later = new ByteArrayOutputStream();
        HostJournal.seal(new PrintStream(later, true, StandardCharsets.UTF_8));
        assertSame(sealed, HostJournal.out(), "后一次 seal 不许改写已经钉住的那条（谁后调谁生效仍是同一个洞）");
        assertEquals(0, later.size(), "后一次给的流一个字都不该收到");
    }
}
