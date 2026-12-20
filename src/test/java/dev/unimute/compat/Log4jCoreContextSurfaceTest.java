package dev.unimute.compat;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertSame;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.util.ArrayList;
import java.util.List;
import org.apache.logging.log4j.Level;
import org.apache.logging.log4j.core.Filter;
import org.apache.logging.log4j.core.LogEvent;
import org.apache.logging.log4j.core.Logger;
import org.apache.logging.log4j.core.LoggerContext;
import org.apache.logging.log4j.core.config.Configuration;
import org.apache.logging.log4j.core.config.Configurator;
import org.apache.logging.log4j.core.config.ConfigurationSource;
import org.apache.logging.log4j.core.config.LoggerConfig;
import org.apache.logging.log4j.core.filter.AbstractFilter;
import org.apache.logging.log4j.core.impl.Log4jContextFactory;
import org.apache.logging.log4j.core.util.Cancellable;
import org.apache.logging.log4j.core.util.DefaultShutdownCallbackRegistry;
import org.junit.jupiter.api.Test;

/**
 * log4j 垫片面批次 3b：{@code spi/*} 两条 + {@code core} 的上下文/配置/关停登记处（12 类）。
 *
 * <h2>语料里被真实调用的三条</h2>
 *
 * <pre>
 * Method org/apache/logging/log4j/core/util/DefaultShutdownCallbackRegistry.stop()V
 * Method org/apache/logging/log4j/core/impl/Log4jContextFactory.getShutdownCallbackRegistry()
 *        ()Lorg/apache/logging/log4j/core/util/ShutdownCallbackRegistry;
 * Method org/apache/logging/log4j/core/filter/AbstractFilter."&lt;init&gt;"()V
 * </pre>
 *
 * <h2>两条判据</h2>
 *
 * <p>① 能实现的行为按上游实现（关停回调、logger 表同名同实例、级别开关）；
 * ② **做不到的成员抛我们自己的异常**，而不是 {@code NoSuchMethodError}——本批有两条这样的成员
 * （{@code Log4jContextFactory#getContext}、{@code Configurator#initialize}），断言异常类型与消息里的类名。
 */
class Log4jCoreContextSurfaceTest {

    @Test
    void shutdownCallbackRegistryRunsInOrderAndHonoursCancelAndStop() {
        DefaultShutdownCallbackRegistry registry = new DefaultShutdownCallbackRegistry();
        List<String> ran = new ArrayList<>();

        Cancellable first = registry.addShutdownCallback(() -> ran.add("first"));
        Cancellable second = registry.addShutdownCallback(() -> ran.add("second"));
        assertTrue(first.cancel(), "第一次撤销要答 true（上游语义：之前没撤过）");
        assertTrue(first.isCancelled(), "撤销后 isCancelled 必须为 true");

        registry.run();
        assertEquals(List.of("second"), ran, "撤销掉的那一条不许跑；其余按登记顺序跑");

        registry.stop();
        assertThrows(IllegalStateException.class, () -> registry.addShutdownCallback(() -> ran.add("third")),
                "stop() 之后拒绝再登记——上游同样不静默收下");
        registry.run();
        assertEquals(List.of("second"), ran, "stop() 之后 run() 不再执行任何回调");
    }

    @Test
    void contextFactoryHandsOutTheRealRegistryButRefusesToBuildContexts() {
        DefaultShutdownCallbackRegistry registry = new DefaultShutdownCallbackRegistry();
        Log4jContextFactory factory = new Log4jContextFactory(registry);
        assertSame(registry, factory.getShutdownCallbackRegistry(), "交出来的必须是同一个登记处，不是副本");

        UnsupportedOperationException refused = assertThrows(UnsupportedOperationException.class,
                () -> factory.getContext("fqcn", null, null, false));
        assertTrue(refused.getMessage().contains("Log4jContextFactory"),
                "异常文本要点名是哪个类做不到：" + refused.getMessage());
    }

    @Test
    void configuratorRefusesToInitialiseButSetsLevels() {
        UnsupportedOperationException refused = assertThrows(UnsupportedOperationException.class,
                () -> Configurator.initialize(null, ConfigurationSource.NULL_SOURCE));
        assertTrue(refused.getMessage().contains("Configurator"));

        Configurator.setLevel("some.logger", Level.DEBUG);
        Configurator.setRootLevel(Level.WARN);
        assertThrows(IllegalArgumentException.class, () -> Configurator.setLevel(null, Level.INFO),
                "空名字在上游等于根 logger，这里不猜，直接拒");
    }

    @Test
    void abstractFilterKeepsUpstreamDefaultsAndConstructorVisibility() throws Exception {
        AbstractFilter neutral = new AbstractFilter() {
            @Override
            public Filter.Result filter(LogEvent event) {
                return Filter.Result.NEUTRAL;
            }
        };
        assertSame(Filter.Result.NEUTRAL, neutral.getOnMatch(), "缺省 onMatch 是 NEUTRAL");
        assertSame(Filter.Result.NEUTRAL, neutral.getOnMismatch(), "缺省 onMismatch 是 NEUTRAL");

        AbstractFilter configured = new AbstractFilter(Filter.Result.ACCEPT, Filter.Result.DENY) {
            @Override
            public Filter.Result filter(LogEvent event) {
                return getOnMatch();
            }
        };
        assertSame(Filter.Result.ACCEPT, configured.getOnMatch());
        assertSame(Filter.Result.DENY, configured.getOnMismatch());

        assertTrue(java.lang.reflect.Modifier.isProtected(
                        AbstractFilter.class.getDeclaredConstructor().getModifiers()),
                "上游构造器是 protected：模组的子类要能调 super()");
    }

    @Test
    void loggerContextIsSameInstancePerNameAndRefusesConfiguration() {
        LoggerContext context = new LoggerContext("unimute");
        Logger first = context.getLogger("a.b");
        Logger again = context.getLogger("a.b");
        assertSame(first, again, "同一个名字必须拿回同一个 logger——否则模组的 == 判断失效");
        assertEquals("a.b", first.getName());
        assertEquals("", context.getRootLogger().getName(), "根 logger 名字是空串（上游）");

        assertThrows(UnsupportedOperationException.class, context::getConfiguration,
                "没有配置链就明说，返回 null 会被当成「还没加载」");
    }

    @Test
    void configTypesKeepUpstreamConstants() {
        assertEquals("", LoggerConfig.ROOT, "根配置的名字是空串");
        assertEquals("ContextProperties", Configuration.CONTEXT_PROPERTIES);
        assertNotNull(ConfigurationSource.NULL_SOURCE, "「没有配置源」也是真对象，不是 null");
        assertNull(ConfigurationSource.NULL_SOURCE.getFile(), "无文件时 getFile 返回 null（上游如此）");
        assertEquals(LoggerConfig.class, new LoggerConfig().getClass());
        assertNull(new LoggerConfig().getLevel(), "没设级别就是 null（上游对「没有自己的级别」同样用 null）");
    }
}
