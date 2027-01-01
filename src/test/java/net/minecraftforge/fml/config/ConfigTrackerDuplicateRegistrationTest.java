package net.minecraftforge.fml.config;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertSame;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.io.ByteArrayOutputStream;
import java.io.PrintStream;
import java.nio.charset.StandardCharsets;
import java.util.List;
import java.util.Set;
import net.minecraftforge.common.ForgeConfigSpec;
import net.minecraftforge.fml.ModContainer;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.Test;

/**
 * {@code ConfigTracker#trackConfig} 的重复登记判据：同名文件什么时候是冲突、什么时候只是幂等。
 *
 * <h2>这条用例要防的事故（r45p journeymap）</h2>
 *
 * <p>{@code journeymap-forge} 的 {@code JourneymapForge} 既是 {@code @Mod} 主类又是
 * {@code @Mod.EventBusSubscriber}。宿主把它的实例 {@code @SubscribeEvent} 方法当成订阅，派发时用无参构造
 * new 了一次声明类（登记了 {@code journeymap-server.toml}），入口点又构造一次 → 同一个模组、同一类型、同一
 * 文件名的第二份 {@code ModConfig} 撞上冲突判据：{@code CONFIG_FILE_CONFLICT file=journeymap-server.toml
 * first=journeymap second=journeymap}。
 *
 * <p>裁定分三条（都在这张表上）：同一模组 + 同一类型 + 同一文件名的重复登记按幂等收下（保留先登记的那一份）；
 * 不同模组同名、同一模组把同一文件登记成不同类型仍是真冲突，照上游打码并抛。
 */
class ConfigTrackerDuplicateRegistrationTest {

    private static final String SAME_MOD = "dupmod-same";
    private static final String SAME_FILE = SAME_MOD + "-server.toml";
    private static final String CROSS_FILE = "dupmod-cross.toml";
    private static final String TYPED_FILE = "dupmod-typed.toml";

    @AfterEach
    void clearTracker() {
        for (String file : List.of(SAME_FILE, CROSS_FILE, TYPED_FILE)) {
            ConfigTracker.INSTANCE.fileMap().remove(file);
            for (Set<ModConfig> set : ConfigTracker.INSTANCE.configSets().values()) {
                set.removeIf(config -> file.equals(config.getFileName()));
            }
        }
    }

    @Test
    void sameModSameTypeSameFileSecondObjectIsIdempotentAndKeepsTheFirst() {
        ModContainer container = container(SAME_MOD);
        ForgeConfigSpec spec = spec();
        ModConfig first = new ModConfig(ModConfig.Type.SERVER, spec, container);
        java.util.concurrent.atomic.AtomicReference<ModConfig> created = new java.util.concurrent.atomic.AtomicReference<>();
        Captured second = capture(
                () -> created.set(new ModConfig(ModConfig.Type.SERVER, spec, container)));

        assertTrue(second.out().contains("CONFIG_DUPLICATE_REGISTRATION file=" + SAME_FILE),
                "同一逻辑配置重复登记要打一行自证，读日志的人才能把「幂等收下」与「没登记」分开: " + second.out());
        assertFalse(second.out().contains("CONFIG_FILE_CONFLICT"),
                "同一模组同一类型的重复登记不是冲突，不许打冲突码: " + second.out());

        ModConfig secondConfig = java.util.Objects.requireNonNull(created.get(), "第二次构造应照常返回一份 ModConfig");
        assertSame(first, ConfigTracker.INSTANCE.fileMap().get(SAME_FILE),
                "账本保留先登记的那一份：文件→配置只有一条，后到的那份不顶替它");
        List<ModConfig> serverForFile = ConfigTracker.INSTANCE.configSets().get(ModConfig.Type.SERVER).stream()
                .filter(config -> SAME_FILE.equals(config.getFileName()))
                .toList();
        assertEquals(List.of(first), serverForFile,
                "按类型那张表里同一文件只有一条（两条会让 loadConfigs 把同一份文件读两遍）: " + serverForFile);
        assertSame(first, ConfigTracker.INSTANCE.configsByMod().get(SAME_MOD).get(ModConfig.Type.SERVER),
                "按模组那张表也指向先登记的那一份：三张表必须同一个对象");

        // 容器这一侧同样保留先登记的那一份：容器与账本引用不同对象时，事件与读盘会各说各话。
        container.addConfig(first);
        container.addConfig(secondConfig);
        assertEquals(List.of(first), container.getConfigs(),
                "容器收下第二次登记时保留已有的那一份，后到的这一份被丢弃");
    }

    @Test
    void sameModDifferentTypeWithTheSameFileNameIsStillARefusedConflict() {
        ModContainer container = container("dupmod-typed");
        ForgeConfigSpec spec = spec();
        new ModConfig(ModConfig.Type.SERVER, spec, container, TYPED_FILE);

        Captured refused = capture(() -> new ModConfig(ModConfig.Type.COMMON, spec, container, TYPED_FILE));

        RuntimeException thrown = refused.thrown();
        assertTrue(thrown != null && thrown.getMessage().contains("Config conflict detected"),
                "同一模组把同一文件登记成两种类型是真冲突，照上游抛: " + thrown);
        assertTrue(thrown.getMessage().contains(TYPED_FILE), "消息要点名被抢的文件: " + thrown.getMessage());
        assertTrue(refused.out().contains("CONFIG_FILE_CONFLICT file=" + TYPED_FILE),
                "冲突码要照打（这是拒绝行的唯一来源）: " + refused.out());
        assertSame(ModConfig.Type.SERVER, ConfigTracker.INSTANCE.fileMap().get(TYPED_FILE).getType(),
                "冲突被拒绝后先登记的那一份（SERVER）仍在账本里，不被后到的 COMMON 顶掉");
    }

    @Test
    void differentModsWithTheSameFileNameIsStillARefusedConflict() {
        ForgeConfigSpec spec = spec();
        new ModConfig(ModConfig.Type.COMMON, spec, container("dupmod-owner-a"), CROSS_FILE);

        Captured refused = capture(
                () -> new ModConfig(ModConfig.Type.COMMON, spec, container("dupmod-owner-b"), CROSS_FILE));

        RuntimeException thrown = refused.thrown();
        assertTrue(thrown != null && thrown.getMessage().contains("Config conflict detected"),
                "两个模组抢同一个配置文件，照上游拒绝: " + thrown);
        assertTrue(thrown.getMessage().contains("dupmod-owner-a") && thrown.getMessage().contains("dupmod-owner-b"),
                "消息要点名先登记与后到的两个模组: " + thrown.getMessage());
        assertTrue(refused.out().contains("CONFIG_FILE_CONFLICT file=" + CROSS_FILE),
                "冲突码要照打: " + refused.out());
        assertEquals("dupmod-owner-a", ConfigTracker.INSTANCE.fileMap().get(CROSS_FILE).getModId(),
                "冲突被拒绝后先登记的那一份不受影响");
    }

    /** {@code ModContainer} 是抽象类：用匿名子类拿到一个带真 modId 的实例（与既有配置测试同形）。 */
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
        builder.define("probe", "UNIMUTE-TOML-DEFAULT");
        return builder.build();
    }

    /** 捕获一次构造的 System.out 与被抛出的运行时异常：冲突路径既打码又抛，两头都要看。 */
    private static Captured capture(Runnable action) {
        ByteArrayOutputStream bytes = new ByteArrayOutputStream();
        PrintStream original = System.out;
        try {
            System.setOut(new PrintStream(bytes, true, StandardCharsets.UTF_8));
            try {
                action.run();
                return new Captured(new String(bytes.toByteArray(), StandardCharsets.UTF_8), null);
            } catch (RuntimeException thrown) {
                return new Captured(new String(bytes.toByteArray(), StandardCharsets.UTF_8), thrown);
            }
        } finally {
            System.setOut(original);
        }
    }

    private record Captured(String out, RuntimeException thrown) {
    }
}
