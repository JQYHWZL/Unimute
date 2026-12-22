package dev.unimute.host;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.Test;
import org.spongepowered.asm.mixin.MixinEnvironment;

/**
 * {@code MixinEnvironment.Option} 整族（上游 0.8.5，{@code MixinEnvironment.java:202-562}）。
 *
 * <p>为什么要这一族：{@code getOption} 的入参就是 {@code Option}，而此前这两个类型在我们这里都不存在——
 * 模组连「问一句严格校验开没开」都造不出入参（链接期 {@code NoClassDefFoundError}）。
 *
 * <p><b>只走 public 面</b>：{@code toString()}（上游的实现就是「布尔开关印布尔值、字符串开关印字符串」）、
 * {@code getOptionValue}、{@code getOption}/{@code setOption}。{@code getBooleanValue}/{@code getStringValue}
 * 照上游保持包私有——放宽可见性会在垫片面差异里凭空多出 {@code EXTRA} 行，而那道闸门正是拦「我们比上游多」的。
 *
 * <p>四条判据各守一条上游语义，每条都能单独红：
 *
 * <ol>
 *   <li>常量表与属性名：30 个常量；属性名是「父前缀 + {@code .} + 自己那段」（{@code mixin.env.refMapRemappingEnv}，
 *       不是 {@code mixin.refMapRemappingEnv}）；</li>
 *   <li>{@code INHERIT} 跟随父、{@code INDEPENDENT} 不跟——写反了，模组会在该严格的地方拿到宽松值；</li>
 *   <li>{@code ALLOW_OVERRIDE} 在父开着时仍能被自己的显式 {@code false} 关掉；{@code ALWAYS_FALSE} 连属性都不看；</li>
 *   <li>字符串型取默认值、枚举型按名字忽略大小写取值——错名字回落默认值而不是抛。</li>
 * </ol>
 *
 * <p>还有一条时序：{@code setOption} 立刻改口，而改系统属性不再改口——上游在环境建立那一刻把开关读进
 * {@code boolean[] options}，之后不再现查。
 */
class ShimOptionTableTest {

    /** 属性名在这里逐条写出来（{@code Option#getProperty} 是包私有的，用例只能走 public 面）。 */
    private static final String[] TOUCHED_PROPERTIES = {
        "mixin.debug",
        "mixin.debug.export",
        "mixin.debug.verbose",
        "mixin.debug.strict",
        "mixin.debug.profiler",
        "mixin.env",
        "mixin.env.refMapRemappingEnv",
        "mixin.env.compatLevel",
        "mixin.env.shiftByViolation",
    };

    @AfterEach
    void clearOptionProperties() {
        for (String property : TOUCHED_PROPERTIES) {
            System.clearProperty(property);
        }
        MixinEnvironment environment = MixinEnvironment.getCurrentEnvironment();
        for (MixinEnvironment.Option option : MixinEnvironment.Option.values()) {
            environment.setOption(option, false);
        }
    }

    @Test
    void theConstantTableMatchesUpstreamAndPropertiesAreNamespacedUnderTheirParent() {
        assertEquals(30, MixinEnvironment.Option.values().length,
                "上游 0.8.5 是 30 个开关：少一个，模组引用它就是 NoSuchFieldError");
        assertEquals("false", MixinEnvironment.Option.DEBUG_ALL.toString(),
                "布尔开关的 toString 印布尔值（上游 toString 就是 isFlag ? 布尔 : 字符串）");

        MixinEnvironment environment = MixinEnvironment.getCurrentEnvironment();
        assertEquals("searge", environment.getOptionValue(MixinEnvironment.Option.REFMAP_REMAP_SOURCE_ENV),
                "父开关未开时取登记里的默认值");
        System.setProperty("mixin.env.refMapRemappingEnv", "mojang");
        assertEquals("mojang", environment.getOptionValue(MixinEnvironment.Option.REFMAP_REMAP_SOURCE_ENV),
                "属性名必须是「父前缀 + '.' + 自己那段」：mixin.env.refMapRemappingEnv");
    }

    @Test
    void inheritFollowsTheParentWhileIndependentDoesNot() {
        System.setProperty("mixin.debug", "true");

        assertEquals("true", MixinEnvironment.Option.DEBUG_ALL.toString(), "根开关读自己的属性");
        assertEquals("true", MixinEnvironment.Option.DEBUG_VERBOSE.toString(),
                "INHERIT：父开则子开（写反了，模组在该看到调试信息时看不到）");
        assertEquals("false", MixinEnvironment.Option.DEBUG_STRICT.toString(),
                "INDEPENDENT：父开也不跟随（写反了，模组会被强制进严格校验）");
    }

    @Test
    void allowOverrideCanBeSwitchedOffExplicitlyAndAlwaysFalseIgnoresItsProperty() {
        System.setProperty("mixin.debug", "true");
        assertEquals("true", MixinEnvironment.Option.DEBUG_PROFILER.toString(),
                "ALLOW_OVERRIDE：父开、自己没写 = 跟随父");

        System.setProperty("mixin.debug.profiler", "false");
        assertEquals("false", MixinEnvironment.Option.DEBUG_PROFILER.toString(),
                "ALLOW_OVERRIDE：显式 false 能把自己关掉");

        System.setProperty("mixin.env", "true");
        assertEquals("false", MixinEnvironment.Option.ENVIRONMENT.toString(),
                "ALWAYS_FALSE 恒假：属性写了 true 也不改口");
        assertEquals("false", MixinEnvironment.Option.OBFUSCATION_TYPE.toString());
    }

    @Test
    void stringAndEnumOptionsFallBackToTheirDefaultWhenTheValueIsNotUsable() {
        MixinEnvironment environment = MixinEnvironment.getCurrentEnvironment();
        assertEquals("warn",
                environment.getOptionValue(MixinEnvironment.Option.SHIFT_BY_VIOLATION_BEHAVIOUR),
                "字符串开关的默认值取自登记");

        System.setProperty("mixin.env.compatLevel", "java_17");
        assertEquals(MixinEnvironment.CompatibilityLevel.JAVA_17,
                environment.getOption(MixinEnvironment.Option.DEFAULT_COMPATIBILITY_LEVEL,
                        MixinEnvironment.CompatibilityLevel.JAVA_6),
                "枚举型开关按名字取值，忽略大小写");

        System.setProperty("mixin.env.compatLevel", "not-a-level");
        assertEquals(MixinEnvironment.CompatibilityLevel.JAVA_6,
                environment.getOption(MixinEnvironment.Option.DEFAULT_COMPATIBILITY_LEVEL,
                        MixinEnvironment.CompatibilityLevel.JAVA_6),
                "认不出的名字回落默认值，不抛");
    }

    /**
     * 缓存时序：{@code setOption} 立刻改口，而改系统属性不再改口。
     *
     * <p>第二条是重点——上游在环境建立那一刻就把开关读进 {@code boolean[] options}；现查属性会得到与上游
     * 不同的答案，而那个差别只在真实启动里暴露。
     */
    @Test
    void theSwitchIsCachedAtStartupSoLaterPropertyChangesDoNotMoveIt() {
        MixinEnvironment environment = MixinEnvironment.getCurrentEnvironment();
        assertFalse(environment.getOption(MixinEnvironment.Option.DEBUG_ALL), "起手是关的");

        environment.setOption(MixinEnvironment.Option.DEBUG_ALL, true);
        assertTrue(environment.getOption(MixinEnvironment.Option.DEBUG_ALL), "写进缓存就立刻改口");

        environment.setOption(MixinEnvironment.Option.DEBUG_ALL, false);
        System.setProperty("mixin.debug", "true");
        assertFalse(environment.getOption(MixinEnvironment.Option.DEBUG_ALL),
                "getOption 读的是缓存，不现查属性");
        assertEquals("true", MixinEnvironment.Option.DEBUG_ALL.toString(),
                "属性本身仍然可读（toString 现查），两者不是同一个判据");
    }
}
