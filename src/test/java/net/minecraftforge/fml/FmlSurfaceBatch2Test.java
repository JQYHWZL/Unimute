package net.minecraftforge.fml;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.util.function.Supplier;
import org.junit.jupiter.api.Test;

/**
 * FML 面第二批（{@code ModContainer} 四条 + {@code ModLoader} 五条）的判据。
 *
 * <p>分两类：**真实现**（{@code getCustomExtension}，判据落在「登记过给实例 / 没登记抛」两条分支上）
 * 与**带码拒绝**（其余，判据落在「抛的是带码的 UnsupportedOperationException，而不是返回假值」）。
 */
class FmlSurfaceBatch2Test {

    private static final class ProbeContainer extends ModContainer {

        ProbeContainer(String modId) {
            super(modId, modId);
        }

        @Override
        public boolean matches(Object mod) {
            return false;
        }

        @Override
        public Object getMod() {
            return null;
        }
    }

    @Test
    void getCustomExtensionReturnsTheRegisteredExtension() {
        ProbeContainer container = new ProbeContainer("batch2probe");
        dev.unimute.host.shims.ExtensionPoints.register("batch2probe", Supplier.class,
                () -> (Supplier<Integer>) () -> 42);

        Supplier<Integer> extension = container.getCustomExtension(Supplier.class).orElseThrow();
        assertEquals(42, extension.get(), "登记进去的那个扩展必须原样交回，不是重新造一个");
    }

    /**
     * 同一（模组, 类型）再登记一次：上游 {@code ModContainer#registerExtensionPoint} 就是
     * {@code extensionPoints.put(point, extension)}——后到的覆盖先到的、不抛。宿主此前判成「登记了两次」并抛，
     * 真机形态是同一个模组主类被两条路径各构造一次（journeymap 的 {@code JourneymapForge}）。
     */
    @Test
    void registeringTheSamePointAgainReplacesInsteadOfThrowing() {
        ProbeContainer container = new ProbeContainer("batch2probe-again");
        dev.unimute.host.shims.ExtensionPoints.register("batch2probe-again", Supplier.class,
                () -> (Supplier<Integer>) () -> 1);

        dev.unimute.host.shims.ExtensionPoints.register("batch2probe-again", Supplier.class,
                () -> (Supplier<Integer>) () -> 2);

        Supplier<Integer> extension = container.getCustomExtension(Supplier.class).orElseThrow();
        assertEquals(2, extension.get(), "重复登记按上游 put 语义：后到的覆盖先到的，不抛也不留两份");
    }

    @Test
    void getCustomExtensionRejectsAnUnregisteredPoint() {
        ProbeContainer container = new ProbeContainer("batch2probe-missing");
        IllegalArgumentException thrown = assertThrows(IllegalArgumentException.class,
                () -> container.getCustomExtension(Runnable.class));
        assertTrue(thrown.getMessage().contains("batch2probe-missing"),
                "上游把「登记前访问」当调用方错误：消息要点名模组与类型，实际: " + thrown.getMessage());
    }

    @Test
    void getCurrentStateRefusesInsteadOfFakingAStage() {
        ProbeContainer container = new ProbeContainer("batch2probe-state");
        UnsupportedOperationException thrown = assertThrows(UnsupportedOperationException.class,
                container::getCurrentState);
        assertTrue(thrown.getMessage().contains("SHIM_MEMBER_UNIMPLEMENTED"),
                "没有 per-container 阶段值时必须带码拒绝，而不是答一个假阶段: " + thrown.getMessage());
    }

    @Test
    void registerDisplayTestRefusesBecauseThereIsNoHandshake() {
        ProbeContainer container = new ProbeContainer("batch2probe-display");
        UnsupportedOperationException thrown = assertThrows(UnsupportedOperationException.class,
                () -> container.registerDisplayTest(() -> null, (a, b) -> true));
        assertTrue(thrown.getMessage().contains("SHIM_MEMBER_UNIMPLEMENTED"),
                "收下没有消费者的登记等于宣称它会生效: " + thrown.getMessage());
    }

    @Test
    void modLoaderPipelineStepsRefuseWithTheSameCode() {
        UnsupportedOperationException gather = assertThrows(UnsupportedOperationException.class,
                () -> ModLoader.gatherAndInitializeMods(null, null, () -> { }));
        UnsupportedOperationException load = assertThrows(UnsupportedOperationException.class,
                () -> ModLoader.loadMods(null, null, () -> { }));
        UnsupportedOperationException finish = assertThrows(UnsupportedOperationException.class,
                () -> ModLoader.finishMods(null, null, () -> { }));
        UnsupportedOperationException generator = assertThrows(UnsupportedOperationException.class,
                () -> ModLoader.runEventGenerator(null));
        UnsupportedOperationException wrap = assertThrows(UnsupportedOperationException.class,
                () -> ModLoader.postEventWrapContainerInModOrder(null));

        for (UnsupportedOperationException thrown : new UnsupportedOperationException[] {
                gather, load, finish, generator, wrap }) {
            assertTrue(thrown.getMessage().contains("SHIM_MEMBER_UNIMPLEMENTED"),
                    "装填期入口一律带码拒绝: " + thrown.getMessage());
        }
    }

    @Test
    void modFileInfoCarriesTheSixMembersAsDefaultMethods() throws Exception {
        Class<?> type = net.minecraftforge.forgespi.language.IModFileInfo.class;
        // 上游擦除后返回类型就是 IConfigurable（不是 Optional）：forgespi 7.0.1 的成员表原样
        // `getConfig()Lnet/minecraftforge/forgespi/language/IConfigurable;`，
        // 1.20.1-47.4.28 的 version json 也钉的就是 forgespi 7.0.1。
        assertEquals(net.minecraftforge.forgespi.language.IConfigurable.class,
                type.getMethod("getConfig").getReturnType());
        assertTrue(type.getMethod("getConfig").isDefault(), "承载不了的成员必须是 default（否则所有实现类都要改）");
        assertEquals(java.util.Map.class, type.getMethod("getFileProperties").getReturnType());
        assertEquals(String.class, type.getMethod("moduleName").getReturnType());
        assertEquals(java.util.List.class, type.getMethod("requiredLanguageLoaders").getReturnType());
        assertEquals(boolean.class, type.getMethod("showAsResourcePack").getReturnType());
        assertEquals(java.util.List.class, type.getMethod("usesServices").getReturnType());
    }
}
