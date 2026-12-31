package dev.unimute.host;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

import org.junit.jupiter.api.Test;

/**
 * 「入口点执行的前提条件不满足时归加载器缺陷」这条判据的产出点。
 *
 * <p>登记了码就要有产出点，否则它与注释没有区别：这里钉住两件事——原版引导守卫必须被认出来
 * （1.20.1 的真实形态是 {@code IllegalArgumentException: Not bootstrapped (called from registry …)}，
 * 由注册表类的 {@code <clinit>} 包成 {@code ExceptionInInitializerError}；直接抛、包一层、包两层都要认），
 * 而模组自己抛的同类型异常、消息里只是提到这几个词的异常，不许被误认。
 */
class RegistryNotBootstrappedJudgementTest {

    private static final String GUARD = "Not bootstrapped";

    /** 1.20.1 实测原文：{@code Bootstrap.createBootstrapError} 从 {@code MappedRegistry} 构造器抛出。 */
    private static final String REAL_GUARD =
            "Not bootstrapped (called from registry ResourceKey[minecraft:root / minecraft:root])";

    @Test
    void recognisesTheVanillaBootstrapGuard() {
        assertTrue(EntrypointInvoker.notBootstrapped(new IllegalStateException(GUARD)));
        assertTrue(EntrypointInvoker.notBootstrapped(new IllegalArgumentException(REAL_GUARD)));
    }

    /** 与 r7 的 MOD_CLASS_INIT_FAILED 现场同形：注册表类 {@code <clinit>} 把真实守卫包成 EIIE。 */
    @Test
    void recognisesTheRealGuardWrappedInTheRegistryClassInitialiserFailure() {
        Throwable wrapped = new ExceptionInInitializerError(new IllegalArgumentException(REAL_GUARD));
        assertTrue(EntrypointInvoker.notBootstrapped(wrapped));
    }

    @Test
    void recognisesTheGuardWrappedInAClassInitialisationFailure() {
        Throwable wrapped = new ExceptionInInitializerError(new IllegalStateException(GUARD));
        assertTrue(EntrypointInvoker.notBootstrapped(wrapped));
    }

    @Test
    void recognisesTheGuardTwoLevelsDeep() {
        Throwable deep = new RuntimeException("入口点失败", new ExceptionInInitializerError(new IllegalStateException(GUARD)));
        assertTrue(EntrypointInvoker.notBootstrapped(deep));
    }

    @Test
    void doesNotClaimAModExceptionThatMerelySaysIllegalState() {
        assertFalse(EntrypointInvoker.notBootstrapped(new IllegalStateException("mod 自己的状态错误")));
    }

    @Test
    void doesNotClaimOtherExceptionsOrNothingAtAll() {
        assertFalse(EntrypointInvoker.notBootstrapped(new IllegalArgumentException("mod 自己的参数错误")));
        assertFalse(EntrypointInvoker.notBootstrapped(
                new IllegalArgumentException("mod 日志里提到 Not bootstrapped 但不是守卫")));
        assertFalse(EntrypointInvoker.notBootstrapped(new IllegalStateException("mod 说：Not bootstrapped")));
        assertFalse(EntrypointInvoker.notBootstrapped(null));
    }

    /** 码与桶都要固定：归加载器缺陷，不许落到模组缺陷。 */
    @Test
    void theCodeLivesOnTheLoaderSide() {
        assertEquals("REGISTRY_NOT_BOOTSTRAPPED", HostFailure.REGISTRY_NOT_BOOTSTRAPPED);
    }
}
