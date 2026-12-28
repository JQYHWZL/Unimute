package dev.unimute.compat;

import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertSame;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.lang.reflect.Method;
import java.lang.reflect.Modifier;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import org.apache.logging.log4j.core.LoggerContext;
import org.junit.jupiter.api.AfterAll;
import org.junit.jupiter.api.BeforeAll;
import org.apache.logging.log4j.core.config.ConfigurationFactory;
import org.apache.logging.log4j.core.config.ConfigurationSource;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;

/**
 * `log4j-core` 待偿登记里**已实现**的那三条：它们必须真的能用，不是「声明了但空转」。
 *
 * <p>为什么单独钉三条：`docs/log4j-shim-surface.md` §5 把 11 条被语料引用的成员分成「已实现 3 条」
 * 与「待偿 8 条」。已实现的那三条如果退化成空实现，文档就变成谎话；待偿那 8 条如果被谁补成假实现，
 * 文档同样会失真。这条用例只管前一半：`LoggerContext#getContext()` 交回的上下文真能用、
 * `ConfigurationSource#fromUri` 真的读到了那个 URI、`ConfigurationFactory#getConfiguration` 是**抽象**的
 * （没有默认实现，所以没有人能拿到一个「看起来成功」的假配置）。
 */
class Log4jCoreDebtRegisterTest {

    private static org.apache.logging.log4j.spi.LoggerContextFactory previousFactory;

    @BeforeAll
    static void installCoreFactory() {
        previousFactory = org.apache.logging.log4j.LogManager.getFactory();
        org.apache.logging.log4j.LogManager.setFactory(
                new org.apache.logging.log4j.core.impl.Log4jContextFactory());
    }

    @AfterAll
    static void restoreFactory() {
        org.apache.logging.log4j.LogManager.setFactory(previousFactory);
    }

    @Test
    void getContextAnswersOneUsableContext() {
        LoggerContext first = LoggerContext.getContext();
        LoggerContext second = LoggerContext.getContext();

        assertSame(first, second, "「当前上下文」必须同一次问出同一个对象：上游语义是查，不是新建");
        assertSame(first.getLogger("same.name"), first.getLogger("same.name"),
                "上下文里的同名日志器也必须同实例（模组的 logger == otherLogger 判断依赖它）");
        assertNotNull(first.getRootLogger(), "根日志器必须答得出来");
        assertTrue(first.getName() != null && !first.getName().isEmpty(), "上下文要有名字：实际=" + first.getName());
    }

    @Test
    void fromUriOpensTheUriItWasGiven(@TempDir Path directory) throws Exception {
        Path file = directory.resolve("log4j2.xml");
        Files.writeString(file, "<Configuration/>", StandardCharsets.UTF_8);

        ConfigurationSource source = ConfigurationSource.fromUri(file.toUri());

        assertNotNull(source.getInputStream(), "配置源必须带着真流，不许是 NULL_SOURCE");
        assertTrue(source.getFile() != null && source.getFile().getName().equals("log4j2.xml"),
                "file: URI 要顺带记住文件，getFile() 才答得出来：实际=" + source.getFile());
        String text;
        try (var stream = source.getInputStream()) {
            // Windows 上不关流会让 @TempDir 的清理失败（文件被占），所以这里显式关掉。
            text = new String(stream.readAllBytes(), StandardCharsets.UTF_8);
        }
        assertTrue(text.contains("Configuration"), "读到的是那个 URI 的内容：实际=" + text);
    }

    @Test
    void configurationFactoryKeepsTheAbstractSignatureInsteadOfAFakeNull() throws Exception {
        Method method = ConfigurationFactory.class.getMethod("getConfiguration", LoggerContext.class,
                ConfigurationSource.class);

        assertTrue(Modifier.isAbstract(method.getModifiers()),
                "上游这条是 abstract，我们也必须是 abstract：有默认实现就意味着有人能拿到返回 null 的假配置");
        assertSame(org.apache.logging.log4j.core.config.Configuration.class, method.getReturnType(),
                "返回类型必须是 Configuration，与上游逐字一致");
    }
}
