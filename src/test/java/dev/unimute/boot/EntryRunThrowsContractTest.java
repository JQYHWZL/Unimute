package dev.unimute.boot;

import static org.junit.jupiter.api.Assertions.assertEquals;

import java.lang.reflect.Method;
import java.util.Arrays;
import org.junit.jupiter.api.Test;

/**
 * A1：{@code run} 的 {@code throws} 契约必须与真实出口一致。
 *
 * <h2>这一条复现的原错</h2>
 *
 * <p>{@code run} 声明 {@code throws IOException}，而方法体里没有一条语句能抛它：列模组目录
 * 那一档折成 {@code MODS_DIRECTORY_UNREADABLE}（拒绝 1），接缝打开库 jar 那一档折成
 * {@code LIBRARY_JAR_UNUSABLE}（拒绝 1），换皮包写不进去只喊一行（{@code UI_BRAND_PACK_UNWRITABLE}）。
 * 三条 IO 失败各有各的终态，却挂着一条谁都不走的受检异常声明——读代码的人会以为还有第四条 IO 通道，
 * 而它一旦真的存在（例如资源获取漏到 {@code main}），结局就是「加载器崩了 3」。
 *
 * <p>判据用反射读<b>声明</b>而不是「试试能不能抛」：能抛与否由方法体决定，而声明本身就是契约。
 */
class EntryRunThrowsContractTest {

    @Test
    void runDeclaresNoCheckedExceptionItCannotThrow() throws Exception {
        Method run = UnimuteEntry.class.getDeclaredMethod("run", String[].class);

        assertEquals(0, run.getExceptionTypes().length,
                "run 声明了方法体里不存在的受检异常：三条 IO 失败各有各的带码终态，"
                        + "IO 通道上的第四条路不许只体现在 throws 上。实际声明："
                        + Arrays.toString(run.getExceptionTypes()));
    }

    /**
     * 反例那一侧：兜底入口也不许再挂受检异常。
     *
     * <p>只钉 {@code run} 一条，改天有人把 {@code throws IOException} 挪到 {@code main} 上就等于没修；
     * 而 {@code main} 是进程入口，它的声明直接对 JVM 生效。
     */
    @Test
    void theProcessEntryPointAlsoDeclaresNothing() throws Exception {
        Method main = UnimuteEntry.class.getDeclaredMethod("main", String[].class);

        assertEquals(0, main.getExceptionTypes().length,
                "main 的声明就是给 JVM 的契约：这里不许挂任何受检异常，实际声明："
                        + Arrays.toString(main.getExceptionTypes()));
    }
}
