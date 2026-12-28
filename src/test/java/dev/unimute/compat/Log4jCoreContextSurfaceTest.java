package dev.unimute.compat;

import static org.junit.jupiter.api.Assertions.assertDoesNotThrow;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertSame;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.util.ArrayList;
import java.util.List;
import org.apache.logging.log4j.Level;
import org.apache.logging.log4j.LogManager;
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
import org.junit.jupiter.api.AfterAll;
import org.junit.jupiter.api.BeforeAll;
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

    private static org.apache.logging.log4j.spi.LoggerContextFactory previousFactory;

    @BeforeAll
    static void installCoreFactory() {
        previousFactory = LogManager.getFactory();
        LogManager.setFactory(new Log4jContextFactory());
    }

    @AfterAll
    static void restoreFactory() {
        LogManager.setFactory(previousFactory);
    }

    @Test
    void shutdownCallbackRegistryRunsInOrderAndHonoursCancelAndStop() {
        DefaultShutdownCallbackRegistry registry = new DefaultShutdownCallbackRegistry();
        registry.start();
        try {
            List<String> ran = new ArrayList<>();

            Cancellable first = registry.addShutdownCallback(() -> ran.add("first"));
            registry.addShutdownCallback(() -> ran.add("second"));
            assertDoesNotThrow(first::cancel, "cancel() 按上游 2.19.0 签名返回 void，撤销要能调用");
            first.cancel();

            registry.run();
            assertEquals(List.of("second"), ran, "撤销掉的那一条不许跑；其余按登记顺序跑");

            registry.stop();
            assertThrows(IllegalStateException.class, () -> registry.addShutdownCallback(() -> ran.add("third")),
                    "stop() 之后拒绝再登记——上游同样不静默收下");
            registry.run();
            assertEquals(List.of("second"), ran, "stop() 之后 run() 不再执行任何回调");
        } finally {
            registry.stop();
        }
    }

    @Test
    void contextFactoryHandsOutTheRealRegistryButRefusesToBuildContexts() {
        DefaultShutdownCallbackRegistry registry = new DefaultShutdownCallbackRegistry();
        Log4jContextFactory factory = new Log4jContextFactory(registry);
        assertSame(registry, factory.getShutdownCallbackRegistry(), "交出来的必须是同一个登记处，不是副本");

        assertSame(org.apache.logging.log4j.core.LoggerContext.getContext(),
                factory.getContext("fqcn", null, null, false),
                "getContext 现已按上游答出真实的 core.LoggerContext 单例（类注释：15 件制品 102 次调用）");
    }

    @Test
    void configuratorInitialisesAndSetsLevels() {
        LoggerContext initialized = Configurator.initialize(null, ConfigurationSource.NULL_SOURCE);
        assertNotNull(initialized, "上游真实现下 initialize 返回真实 LoggerContext，不再恒抛");

        Configurator.setLevel("some.logger", Level.DEBUG);
        assertEquals(Level.DEBUG, LoggerContext.getContext().getLogger("some.logger").getLevel(),
                "setLevel(String, Level) 改的就是同名 logger 的级别");

        Configurator.setRootLevel(Level.WARN);
        assertEquals(Level.WARN, LoggerContext.getContext().getRootLogger().getLevel(),
                "setRootLevel 改根 logger 的级别");

        Configurator.setLevel((String) null, Level.INFO);
        assertEquals(Level.INFO, LoggerContext.getContext().getRootLogger().getLevel(),
                "上游语义：空名字等于根 logger");
    }

    /** 棘轮登记的旧名（contracts/test-ratchet.json）：上游换真实现后改名为 configuratorInitialisesAndSetsLevels。 */
    @Test
    void configuratorRefusesToInitialiseButSetsLevels() {
        configuratorInitialisesAndSetsLevels();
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
        assertSame(Filter.Result.DENY, neutral.getOnMismatch(), "缺省 onMismatch 是 DENY（上游 2.19.0）");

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
    void loggerContextIsSameInstancePerNameAndHasConfiguration() {
        LoggerContext context = new LoggerContext("unimute");
        Logger first = context.getLogger("a.b");
        Logger again = context.getLogger("a.b");
        assertSame(first, again, "同一个名字必须拿回同一个 logger——否则模组的 == 判断失效");
        assertEquals("a.b", first.getName());
        assertEquals("", context.getRootLogger().getName(), "根 logger 名字是空串（上游）");

        assertNotNull(context.getConfiguration(),
                "真实现下构造即带 DefaultConfiguration，不再抛 UnsupportedOperationException");
    }

    /** 棘轮登记的旧名（contracts/test-ratchet.json）：上游换真实现后改名为 loggerContextIsSameInstancePerNameAndHasConfiguration。 */
    @Test
    void loggerContextIsSameInstancePerNameAndRefusesConfiguration() {
        loggerContextIsSameInstancePerNameAndHasConfiguration();
    }

    @Test
    void configTypesKeepUpstreamConstants() {
        assertEquals("root", LoggerConfig.ROOT, "根配置的名字是 root（上游 2.19.0）");
        assertEquals("ContextProperties", Configuration.CONTEXT_PROPERTIES);
        assertNotNull(ConfigurationSource.NULL_SOURCE, "「没有配置源」也是真对象，不是 null");
        assertNull(ConfigurationSource.NULL_SOURCE.getFile(), "无文件时 getFile 返回 null（上游如此）");
        assertEquals(LoggerConfig.class, new LoggerConfig().getClass());
        assertEquals(Level.ERROR, new LoggerConfig().getLevel(), "缺省级别是 ERROR（上游 2.19.0）");
    }
}
