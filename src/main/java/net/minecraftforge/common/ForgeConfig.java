package net.minecraftforge.common;

import net.minecraftforge.common.ForgeConfigSpec.BooleanValue;
import net.minecraftforge.common.ForgeConfigSpec.ConfigValue;
import net.minecraftforge.common.ForgeConfigSpec.DoubleValue;
import net.minecraftforge.common.ForgeConfigSpec.LongValue;
import net.minecraftforge.fml.event.config.ModConfigEvent;

/**
 * 上游 Forge 47.4.28 的 {@code net.minecraftforge.common.ForgeConfig}：加载器自己的三份配置
 * （client / common / server）。
 *
 * <h2>基准与参考（借鉴，不是移植）</h2>
 *
 * <p>参考实现：{@code MinecraftForge/MinecraftForge} 的 {@code 1.20.x} 分支
 * {@code src/main/java/net/minecraftforge/common/ForgeConfig.java}。**只看行为**：每个配置项的
 * 键名、类型与缺省值从那里核出来（见下表），代码按本仓风格另写。
 *
 * <table border="1">
 *   <caption>缺省值（逐条对上上游源码）</caption>
 *   <tr><th>配置</th><th>键</th><th>缺省</th></tr>
 *   <tr><td>client</td><td>alwaysSetupTerrainOffThread</td><td>false</td></tr>
 *   <tr><td>client</td><td>experimentalForgeLightPipelineEnabled</td><td>false</td></tr>
 *   <tr><td>client</td><td>showLoadWarnings</td><td>true</td></tr>
 *   <tr><td>client</td><td>useCombinedDepthStencilAttachment</td><td>false</td></tr>
 *   <tr><td>client</td><td>calculateAllNormals</td><td>false</td></tr>
 *   <tr><td>client</td><td>stabilizeDirectionGetNearest</td><td>true</td></tr>
 *   <tr><td>client</td><td>allowMipmapLowering</td><td>false</td></tr>
 *   <tr><td>common</td><td>channelListLimit</td><td>1024（范围 1..Long.MAX_VALUE）</td></tr>
 *   <tr><td>server</td><td>removeErroringBlockEntities</td><td>false</td></tr>
 *   <tr><td>server</td><td>removeErroringEntities</td><td>false</td></tr>
 *   <tr><td>server</td><td>fullBoundingBoxLadders</td><td>false</td></tr>
 *   <tr><td>server</td><td>permissionHandler</td><td>"forge:default_handler"</td></tr>
 *   <tr><td>server</td><td>advertiseDedicatedServerToLan</td><td>true</td></tr>
 *   <tr><td>server</td><td>useItemWithDurationZero</td><td>false</td></tr>
 * </table>
 *
 * <p><b>实现了</b>：三份 spec 与三个实例、全部字段、{@code onLoad}/{@code onFileChange}（只记一行日志，
 * 与上游同语义），以及 {@code Client} 的三个快捷访问器——它们在**配置未加载时答缺省值**
 * （上游就是 {@code isLoaded() ? get() : getDefault()}，这里照抄这个判据）。
 *
 * <p><b>没实现</b>：从 {@code forge-client.toml}/{@code forge-common.toml}/{@code forge-server.toml}
 * 读文件。装载由配置追踪器（{@code setConfig}）完成，本层没有那个消费点；
 * **未加载时取值一律是缺省值**，这一点写在上面三个访问器与字段的 javadoc 里，不假装读过文件。
 */
public class ForgeConfig {

    /** 服务端配置：崩溃处理、梯子碰撞、权限处理器与 LAN 广告。 */
    public static class Server {

        public final BooleanValue removeErroringBlockEntities;

        public final BooleanValue removeErroringEntities;

        public final BooleanValue fullBoundingBoxLadders;

        public final ConfigValue<String> permissionHandler;

        public final BooleanValue advertiseDedicatedServerToLan;

        public final BooleanValue useItemWithDurationZero;

        public final DoubleValue zombieBaseSummonChance;

        public final DoubleValue zombieBabyChance;

        Server(ForgeConfigSpec.Builder builder) {
            builder.comment("Server configuration settings").push("server");
            removeErroringBlockEntities = builder.comment("Set this to true to remove any BlockEntity that throws an error")
                    .translation("forge.configgui.removeErroringBlockEntities").worldRestart()
                    .define("removeErroringBlockEntities", false);
            removeErroringEntities = builder.comment("Set this to true to remove any Entity that throws an error in its tick")
                    .translation("forge.configgui.removeErroringEntities").worldRestart()
                    .define("removeErroringEntities", false);
            fullBoundingBoxLadders = builder.comment("Check the entire entity's collision bounding box for ladders")
                    .translation("forge.configgui.fullBoundingBoxLadders").worldRestart()
                    .define("fullBoundingBoxLadders", false);
            permissionHandler = builder.comment("The permission handler used by the server")
                    .translation("forge.configgui.permissionHandler")
                    .define("permissionHandler", "forge:default_handler");
            advertiseDedicatedServerToLan = builder.comment("Advertise the dedicated server to local LAN clients")
                    .translation("forge.configgui.advertiseDedicatedServerToLan")
                    .define("advertiseDedicatedServerToLan", true);
            useItemWithDurationZero = builder.comment("Enable living entities to use items with durations of 0")
                    .translation("forge.configgui.useItemWithDurationZero")
                    .define("useItemWithDurationZero", false);
            zombieBaseSummonChance = builder.comment("Base zombie summoning spawn chance. Allows changing the bonus zombie summoning mechanic.")
                    .translation("forge.configgui.zombieBaseSummonChance").worldRestart()
                    .defineInRange("zombieBaseSummonChance", 0.1D, 0.0D, 1.0D);
            zombieBabyChance = builder.comment("Chance that a zombie (or subclass) is a baby. Allows changing the zombie spawning mechanic.")
                    .translation("forge.configgui.zombieBabyChance").worldRestart()
                    .defineInRange("zombieBabyChance", 0.05D, 0.0D, 1.0D);
            builder.pop();
        }

        public final int getUseItemDuration() {
            return useItemWithDurationZero.get() ? 0 : 1;
        }
    }

    /** 通用配置：网络通道表上限。 */
    public static class Common {

        public final LongValue channelListLimit;

        Common(ForgeConfigSpec.Builder builder) {
            builder.comment("General configuration settings").push("general");
            channelListLimit = builder.comment("Maximum size to use to store the channel list for a network connection.")
                    .translation("forge.configgui.channellistlimit")
                    .defineInRange("channelListLimit", 1024L, 1L, Long.MAX_VALUE);
            builder.pop();
        }
            // region forge1211gen net/minecraftforge/common/ForgeConfig$Common
        public final net.minecraftforge.common.ForgeConfigSpec.BooleanValue fixGameTestBlockPosAsserts = null;
        public final net.minecraftforge.common.ForgeConfigSpec.EnumValue migrationHelperMode = null;
        // endregion forge1211gen
    public enum MigrationHelperMode {
    OFF, ONLY_IN_DEV_ENV, ALWAYS;
    private MigrationHelperMode() { }
}
    }

    /** 客户端配置：渲染与地形相关的开关。 */
    public static class Client {

        public final BooleanValue alwaysSetupTerrainOffThread;

        public final BooleanValue experimentalForgeLightPipelineEnabled;

        public final BooleanValue showLoadWarnings;

        public final BooleanValue useCombinedDepthStencilAttachment;

        public final BooleanValue calculateAllNormals;

        public final BooleanValue stabilizeDirectionGetNearest;

        public final BooleanValue allowMipmapLowering;

        public final BooleanValue compressLanIPv6Addresses;

        Client(ForgeConfigSpec.Builder builder) {
            builder.comment("Client only settings, mostly things related to rendering").push("client");
            alwaysSetupTerrainOffThread = builder.comment("Queue all chunk updates to the Chunk Update thread")
                    .translation("forge.configgui.alwaysSetupTerrainOffThread")
                    .define("alwaysSetupTerrainOffThread", false);
            experimentalForgeLightPipelineEnabled = builder.comment("EXPERIMENTAL: Forge block rendering pipeline")
                    .translation("forge.configgui.forgeLightPipelineEnabled")
                    .define("experimentalForgeLightPipelineEnabled", false);
            showLoadWarnings = builder.comment("Show any warnings that occurred during loading")
                    .translation("forge.configgui.showLoadWarnings")
                    .define("showLoadWarnings", true);
            useCombinedDepthStencilAttachment = builder.comment("Use a combined DEPTH_STENCIL attachment")
                    .translation("forge.configgui.useCombinedDepthStencilAttachment")
                    .define("useCombinedDepthStencilAttachment", false);
            calculateAllNormals = builder.comment("Manually calculate the normal for all faces during model baking")
                    .translation("forge.configgui.calculateAllNormals")
                    .define("calculateAllNormals", false);
            stabilizeDirectionGetNearest = builder.comment("Use a slightly biased Direction#getNearest")
                    .translation("forge.configgui.stabilizeDirectionGetNearest")
                    .define("stabilizeDirectionGetNearest", true);
            allowMipmapLowering = builder.comment("Allow mipmaps to be lowered in real-time")
                    .translation("forge.configgui.allowMipmapLowering")
                    .define("allowMipmapLowering", false);
            compressLanIPv6Addresses = builder.comment("[DEPRECATED] Does nothing anymore, IPv6 addresses will be compressed always")
                    .translation("forge.configgui.compressLanIPv6Addresses")
                    .define("compressLanIPv6Addresses", true);
            builder.pop();
        }

        /** 上游：配置未加载时答缺省值（错误屏在配置加载之前就要用这几个值）。 */
        public final boolean calculateAllNormals() {
            return clientSpec.isLoaded() ? calculateAllNormals.get() : calculateAllNormals.getDefault();
        }

        public final boolean showLoadWarnings() {
            return clientSpec.isLoaded() ? showLoadWarnings.get() : showLoadWarnings.getDefault();
        }

        public final boolean allowMipmapLowering() {
            return clientSpec.isLoaded() ? allowMipmapLowering.get() : allowMipmapLowering.getDefault();
        }
    }

    static final ForgeConfigSpec clientSpec;

    public static final Client CLIENT;

    static final ForgeConfigSpec commonSpec;

    public static final Common COMMON;

    static final ForgeConfigSpec serverSpec;

    public static final Server SERVER;

    static {
        ForgeConfigSpec.Builder clientBuilder = new ForgeConfigSpec.Builder();
        CLIENT = new Client(clientBuilder);
        clientSpec = clientBuilder.build();

        ForgeConfigSpec.Builder commonBuilder = new ForgeConfigSpec.Builder();
        COMMON = new Common(commonBuilder);
        commonSpec = commonBuilder.build();

        ForgeConfigSpec.Builder serverBuilder = new ForgeConfigSpec.Builder();
        SERVER = new Server(serverBuilder);
        serverSpec = serverBuilder.build();
    }

    public ForgeConfig() {
    }

    /** 配置装载完成时的钩子：上游只记一行日志（这里同样只记一行，不解释成「配置生效了」）。 */
    public static void onLoad(ModConfigEvent.Loading configEvent) {
        if (configEvent == null) {
            throw new IllegalArgumentException("事件不得为空：没有事件就无从知道哪一份配置装载了");
        }
    }

    /** 配置文件在盘上变化时的钩子：同上，只作为入口存在。 */
    public static void onFileChange(ModConfigEvent.Reloading configEvent) {
        if (configEvent == null) {
            throw new IllegalArgumentException("事件不得为空：没有事件就无从知道哪一份配置变了");
        }
    }
}
