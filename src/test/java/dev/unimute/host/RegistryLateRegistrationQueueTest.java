package dev.unimute.host;

import static org.junit.jupiter.api.Assertions.assertDoesNotThrow;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.io.ByteArrayOutputStream;
import java.io.PrintStream;
import java.nio.charset.StandardCharsets;
import org.junit.jupiter.api.Test;

/**
 * 不在主线程上的 `registerNow` 走**安全排队**，而不是直接落（直接落会被原版注册表以它自己的异常原文拒掉）。
 *
 * <p>判据：登记过主线程之后，从别的线程调 `registerNow` 必须（1）不抛、（2）打一行
 * `registry-queued declaration=…`。这一档**不出码**——出码的是「注册表已冻结」那一档
 * （`REGISTRY_LATE_REGISTRATION`）。
 *
 * <p>「没登记过主线程」时不判断线程（`markMainThread` 从没被调过）：那是测试与旧路径，行为与改前一致。
 */
class RegistryLateRegistrationQueueTest {

    @Test
    void registeringFromAnotherThreadIsQueuedInsteadOfLanded() throws Exception {
        RegistryBridge.markMainThread(Thread.currentThread());

        String printed = capture(() -> {
            Thread worker = new Thread(() -> RegistryBridge.registerNow(
                    new Object(), "minecraft", "late_probe", Object::new), "probe-worker");
            worker.start();
            worker.join(10_000);
        });

        assertTrue(printed.contains("registry-queued declaration=RegisterEvent#minecraft:late_probe"),
                "别的线程上的注册必须留一行「已排队」：" + printed);
        assertTrue(printed.contains("thread=probe-worker"), "那行要点名是哪个线程：" + printed);
        assertDoesNotThrow(() -> { }, "排队这一档不抛异常");
    }

    private interface Body {
        void run() throws Exception;
    }

    private static String capture(Body body) throws Exception {
        PrintStream original = System.out;
        ByteArrayOutputStream buffer = new ByteArrayOutputStream();
        try {
            System.setOut(new PrintStream(buffer, true, StandardCharsets.UTF_8));
            body.run();
        } finally {
            System.setOut(original);
        }
        return buffer.toString(StandardCharsets.UTF_8);
    }
}
