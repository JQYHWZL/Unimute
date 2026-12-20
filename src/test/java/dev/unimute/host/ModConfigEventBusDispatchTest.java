package dev.unimute.host;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.util.ArrayList;
import java.util.List;
import net.minecraftforge.common.ForgeConfigSpec;
import net.minecraftforge.eventbus.api.SubscribeEvent;
import net.minecraftforge.fml.ModContainer;
import net.minecraftforge.fml.config.ConfigTracker;
import net.minecraftforge.fml.config.ModConfig;
import net.minecraftforge.fml.event.config.ModConfigEvent;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;

/**
 * 配置生命周期事件走**模组生命周期总线**：这是上游语义，也是我们曾经写反的那一条。
 *
 * <h2>写反的样子</h2>
 *
 * <p>{@code ModContainer#dispatchConfigEvent} 早先一律调 {@code ForgeEventBus.INSTANCE.post(...)}，
 * 而 {@code post} 按 {@code modBus()} 过滤——正好把 {@code @Mod.EventBusSubscriber(bus = Bus.MOD)} 写法的
 * 订阅者排除在外。于是「模组读了配置、却拿不到值」，而日志里每一行都自洽（事件确实 post 过）。
 *
 * <h2>三条判据</h2>
 *
 * <ol>
 *   <li><b>正例</b>：模组总线上的订阅者、归属就是这份配置的模组 → **收到** {@code Loading}，
 *       且事件里带的配置就是它自己那一份；</li>
 *   <li><b>反例（归属）</b>：归属是**别的**模组 → 一次都收不到（否则等于把别人的配置递给了它）；</li>
 *   <li><b>反例（归属为空）</b>：没有模组上下文的登记项收不到按模组投递的事件——单总线靠 owner 过滤，
 *       归不到任何模组的监听器不该收到别人的配置事件。</li>
 * </ol>
 */
class ModConfigEventBusDispatchTest {

    private static final String MOD_ID = "cfgmod-eventbus-test";

    /** 模组总线上的订阅者（{@code @Mod.EventBusSubscriber(bus = Bus.MOD)} 的等价形态：只收 static 方法）。 */
    static final class ModBusListener {

        static final List<String> SEEN = new ArrayList<>();

        @SubscribeEvent
        public static void onLoading(ModConfigEvent.Loading event) {
            SEEN.add("loading:" + event.getConfig().getModId() + ":" + event.getConfig().getFileName());
        }

        @SubscribeEvent
        public static void onReloading(ModConfigEvent.Reloading event) {
            SEEN.add("reloading:" + event.getConfig().getModId() + ":" + event.getConfig().getFileName());
        }
    }

    /** 没有模组归属的订阅者（宿主/集成自己登记）：不应看到按模组投递的事件。 */
    static final class OwnerlessListener {

        static final List<String> SEEN = new ArrayList<>();

        @SubscribeEvent
        public void onLoading(ModConfigEvent.Loading event) {
            SEEN.add("ownerless:saw:" + event.getConfig().getFileName());
        }
    }

    @BeforeEach
    @AfterEach
    void clearBusAndTracker() {
        EventDispatch.reset();
        ModBusListener.SEEN.clear();
        OwnerlessListener.SEEN.clear();
        String fileName = MOD_ID + "-common.toml";
        ConfigTracker.INSTANCE.fileMap().remove(fileName);
        ConfigTracker.INSTANCE.configSets().values().forEach(set -> set.removeIf(
                config -> fileName.equals(config.getFileName())));
    }

    @Test
    void aModBusSubscriberOfTheOwningModReceivesTheConfigEvent() {
        ModContainer container = container(MOD_ID);
        ModConfig config = new ModConfig(ModConfig.Type.COMMON, spec(), container);
        EventDispatch.registerStatic(ModBusListener.class, MOD_ID, "MOD");

        container.dispatchConfigEvent(new ModConfigEvent.Loading(config));

        assertEquals(List.of("loading:" + MOD_ID + ":" + config.getFileName()), ModBusListener.SEEN,
                "配置事件必须真的落到订阅者手里（这条以前写反在总线选择上，MOD 总线的订阅者一条都收不到）");
    }

    @Test
    void aModBusSubscriberOfAnotherModNeverSeesIt() {
        ModContainer container = container(MOD_ID);
        ModConfig config = new ModConfig(ModConfig.Type.COMMON, spec(), container);
        EventDispatch.registerStatic(ModBusListener.class, "some-other-mod", "MOD");

        container.dispatchConfigEvent(new ModConfigEvent.Loading(config));

        assertEquals(List.of(), ModBusListener.SEEN,
                "按模组投递必须按归属过滤：别的模组的监听器收到它，等于把这份配置递给了不相干的模组");
    }

    @Test
    void anOwnerlessRegistrationDoesNotSeeAModBusEvent() {
        ModContainer container = container(MOD_ID);
        ModConfig config = new ModConfig(ModConfig.Type.COMMON, spec(), container);
        // 没有模组上下文时登记的监听器（宿主/集成自己登记的）：归不到任何模组的 mod bus。
        EventDispatch.register(new OwnerlessListener());

        container.dispatchConfigEvent(new ModConfigEvent.Loading(config));

        assertTrue(OwnerlessListener.SEEN.isEmpty(),
                "没有模组归属的登记项收不到按模组投递的事件（`ownerless=` 那一栏报的就是这类）："
                        + OwnerlessListener.SEEN);
    }

    /** 抽象容器（上游只有 {@code protected ModContainer(String,String)}）：夹具要一个能承载配置的真实例。 */
    private static ModContainer container(String modId) {
        return new ModContainer(modId, modId) {
            @Override
            public boolean matches(Object mod) {
                return mod == this;
            }

            @Override
            public Object getMod() {
                return this;
            }
        };
    }

    private static ForgeConfigSpec spec() {
        ForgeConfigSpec.Builder builder = new ForgeConfigSpec.Builder();
        builder.define("probe", "UNIMUTE-CONFIG-EVENT-DEFAULT");
        return builder.build();
    }
}
