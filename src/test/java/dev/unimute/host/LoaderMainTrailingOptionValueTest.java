package dev.unimute.host;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.io.ByteArrayOutputStream;
import java.io.IOException;
import java.io.PrintStream;
import java.nio.charset.StandardCharsets;
import org.junit.jupiter.api.Test;

/**
 * D-28：带值开关放在**最后一个参数**时，缺值必须报参数错，且要点名那个开关。
 *
 * <h2>这一条复现的原错</h2>
 *
 * <p>{@code --injection-surface} / {@code --upstream-oracle} 的「缺值」检查写在参数循环<b>体</b>里，
 * 而且写在各自的消费块之后——于是「开关在末尾、后面没有值」这一档永远走不到（循环再没有下一轮），
 * 静默当成没给：不报 usage、继续往下跑，日志里再印一句「未提供 --injection-surface」；
 * 缺 {@code --upstream-oracle} 时还会把「模组缺陷」的判决整体降级成加载器缺陷。
 *
 * <h2>为什么断言的是「报错里点名那个开关」，而不是只看退出码</h2>
 *
 * <p>修前这一档的退出码也是 {@code 2}——但那是后面「缺少宿主 jar」给的。同一个退出码、两件不同的事，
 * 这正是「判据必须能分开两种情形」的要求：报错必须指回**真正不成立的那条参数**，
 * 否则用户会去查命令行别处。
 */
class LoaderMainTrailingOptionValueTest {

    @Test
    void aTrailingOptionWithoutItsValueIsAnArgumentError() throws IOException {
        for (String flag : new String[] {"--injection-surface", "--upstream-oracle"}) {
            ByteArrayOutputStream outBuffer = new ByteArrayOutputStream();
            ByteArrayOutputStream errBuffer = new ByteArrayOutputStream();
            PrintStream out = new PrintStream(outBuffer, true, StandardCharsets.UTF_8);
            PrintStream err = new PrintStream(errBuffer, true, StandardCharsets.UTF_8);

            int exit = LoaderMain.run(new String[] {flag}, out, err);

            String stderr = errBuffer.toString(StandardCharsets.UTF_8);
            assertEquals(2, exit, flag + " 缺值必须是参数错（2）// stderr=" + stderr);
            assertTrue(stderr.contains(flag),
                    "报错要点名 " + flag + "，不许说成「缺少宿主 jar」（那会把人引去查别处）// stderr=" + stderr);
            assertTrue(stderr.contains("缺少"),
                    "人读那一句要说明缺什么 // stderr=" + stderr);
        }
    }
}
