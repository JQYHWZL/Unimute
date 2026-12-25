package net.minecraftforge.registries;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

import net.minecraft.class_2960;
import net.minecraft.class_5321;
import org.junit.jupiter.api.Test;

/**
 * {@code StandaloneForgeRegistry#getHolder} 的<b>两种事实</b>：键不在＝空（上游同一答案）、
 * 键在＝带码拒绝（我们造不出同一身份的 Holder）。
 *
 * <h2>为什么这条用例存在</h2>
 *
 * <p>此前三个 {@code getHolder} 重载一律 {@code Optional.empty()}。那不是一个「安全的空」：
 * 模组问「我登记的这一项有没有 Holder」时得到「没有」，于是按缺席分支走（跳过 Holder 语义的贴图/标签绑定）。
 * 事实是「有这一项，我们没有它的 Holder 身份」——**假答案比缺口贵**，因为缺口至少能记账。
 *
 * <p>为什么在 {@code src/gameTest}：{@code StandaloneForgeRegistry} 一被链接，常量池就要
 * {@code net/minecraft/class_5321} 等真类，而 {@code src/test} 的原版类型只有几个手写桩。
 *
 * <p>两向断言：只钉「键在会抛」会让「键不在也抛」活下来；只钉「键不在答空」会让「键在也答空」活下来。
 */
class StandaloneForgeRegistryHolderTest {

    private static StandaloneForgeRegistry<String> registry() {
        // 上游这七张表按名字唯一；这里用一个只属于本用例的名字，避免与真实表互相看见。
        return StandaloneForgeRegistry.of("forge:holder-test-registry");
    }

    /**
     * 上游 {@code ResourceKey.create(registryKey, location)}：登记项的 key 必须挂在注册表 key 下。
     *
     * <p>{@code class_5321.method_29180(location)} 造的是<b>注册表自身的 key</b>（{@code ResourceKey<Registry<T>>}），
     * 不是表里某一项的 key，喂给 {@code getHolder(ResourceKey<T>)} 类型上就不是同一件东西。
     */
    @SuppressWarnings({"unchecked", "rawtypes"})
    private static class_5321<String> entryKey(StandaloneForgeRegistry<String> registry, String id) {
        return class_5321.method_29179((class_5321) registry.getRegistryKey(), new class_2960(id));
    }

    @Test
    void absentKeyAnswersEmptyBecauseTheKeyReallyIsAbsent() {
        StandaloneForgeRegistry<String> registry = registry();

        assertEquals(java.util.Optional.empty(), registry.getHolder(new class_2960("holder_test:absent")),
                "键真的不在表里时，空就是上游的答案");
        assertEquals(java.util.Optional.empty(),
                registry.getHolder(entryKey(registry, "holder_test:absent")),
                "ResourceKey 重载与 ResourceLocation 重载必须同一答案");
        assertEquals(java.util.Optional.empty(), registry.getHolder("not-registered"),
                "按值问也一样：没登记过就是没有");
    }

    @Test
    void presentKeyRefusesInsteadOfPretendingTheKeyIsAbsent() {
        StandaloneForgeRegistry<String> registry = registry();
        class_2960 key = new class_2960("holder_test:present");
        registry.register(key, "value");

        UnsupportedOperationException byLocation = assertThrows(UnsupportedOperationException.class,
                () -> registry.getHolder(key),
                "键在表里时不许答空：那会把「有这一项」说成「没有这一项」");
        assertTrue(byLocation.getMessage().contains("SHIM_MEMBER_UNIMPLEMENTED"), byLocation.getMessage());

        assertThrows(UnsupportedOperationException.class,
                () -> registry.getHolder(entryKey(registry, "holder_test:present")),
                "ResourceKey 重载必须同样拒绝");
        assertThrows(UnsupportedOperationException.class,
                () -> registry.getHolder("value"),
                "按值问也必须同样拒绝");
    }

    @Test
    void delegateInheritsTheSameTwoFacts() {
        StandaloneForgeRegistry<String> registry = registry();
        class_2960 key = new class_2960("holder_test:delegate");
        registry.register(key, "delegate-value");

        assertEquals(java.util.Optional.empty(), registry.getDelegate(new class_2960("holder_test:another")),
                "键不在时 getDelegate 也是空");
        assertThrows(UnsupportedOperationException.class, () -> registry.getDelegate(key),
                "getDelegate 不能把「造不出 Holder」折成空——它就是 getHolder 的另一张皮");
    }
}
