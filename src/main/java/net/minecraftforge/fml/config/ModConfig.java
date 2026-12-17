package net.minecraftforge.fml.config;

import com.electronwill.nightconfig.core.CommentedConfig;
import com.electronwill.nightconfig.core.file.CommentedFileConfig;
import com.electronwill.nightconfig.toml.TomlFormat;

import net.minecraftforge.fml.ModContainer;

import java.io.ByteArrayInputStream;
import java.nio.file.Path;

/**
 * 上游 fmlcore 1.20.1-47.4.28 的 {@code ModConfig}（{@code javap -p -c} 原文逐条对齐）：两个构造器
 * {@code (Type, IConfigSpec<?>, ModContainer)}、{@code (Type, IConfigSpec<?>, ModContainer, String)}，
 * 访问器 {@code getType/getFileName/getSpec/getModId/getConfigData/save/getFullPath/acceptSyncedConfig/getHandler}。
 *
 * <p><b>全部实现</b>：
 * <ul>
 *   <li>{@link #getConfigData()} 答盘上读进来的那份 {@code CommentedConfig}（还没加载时为 {@code null}，
 *       与上游同一形态——上游此字段初值就是 {@code null}）；</li>
 *   <li>{@link #setConfigData(CommentedConfig)} 把值挂到 spec 上（{@code spec.acceptConfig(data)}），
 *       这一步就是 {@code ForgeConfigSpec#isLoaded()} 变真的地方；传 {@code null} 表示卸载；</li>
 *   <li>{@link #getFullPath()} 答文件在盘上的位置（上游：把已加载的文件配置转成 NIO 路径）；</li>
 *   <li>{@link #save()} 把当前这份配置写回盘（上游：{@code ((CommentedFileConfig) configData).save()}）；</li>
 *   <li>{@link #acceptSyncedConfig(byte[])} 把服务端同步过来的 TOML 字节解析成配置本体并派发
 *       {@code Reloading} 事件（上游字节码就是 {@code TomlFormat.instance().createParser().parse(bytes)}
 *       → {@code setConfigData} → {@code fireEvent(reloading)}）；</li>
 *   <li>{@link #fireEvent(IConfigEvent)} 把事件交给容器派发（{@code ModContainer#dispatchConfigEvent}）。</li>
 * </ul>
 *
 * <p><b>没加载时的 {@code save()}/{@code getFullPath()} 不返回假值</b>：上游在这里会因为
 * {@code configData == null} 抛 {@code NullPointerException}（强制转换 null 后调接口），
 * 我们抛 {@link IllegalStateException} 并点名文件——同样是「没做成」，但读日志的人知道是哪一份配置、
 * 该先让它加载。
 *
 * <p><b>与模组的优先级</b>：本类属于<b>兜底实现</b>——模组若自带同名类，以模组的为准（一个名字一个定义者）；
 * 只有模组没有提供时，才落到本类。上面的实现范围描述的是<b>本类自己</b>的行为，不因这条而改变。
 */
public class ModConfig {

    /** 上游 {@code ModConfig$Type}：常量顺序 {@code COMMON, CLIENT, SERVER}，{@code extension()} 给文件后缀。 */
    public enum Type {
        COMMON("common"),
        CLIENT("client"),
        SERVER("server");

        private final String extension;

        Type(String extension) {
            this.extension = extension;
        }

        public String extension() {
            return extension;
        }
    }

    private final Type type;
    private final IConfigSpec<?> spec;
    private final String fileName;
    private final ModContainer container;

    private final ConfigFileTypeHandler configHandler;

    /** 盘上读进来的那份配置（上游同名字段 {@code private CommentedConfig configData}）。 */
    private CommentedConfig configData;

    public ModConfig(Type type, IConfigSpec<?> spec, ModContainer container) {
        this(type, spec, container, defaultConfigName(type, container.getModId()));
    }

    public ModConfig(Type type, IConfigSpec<?> spec, ModContainer container, String fileName) {
        this.type = type;
        this.spec = spec;
        this.container = container;
        this.fileName = fileName;
        this.configHandler = ConfigFileTypeHandler.TOML;
        ConfigTracker.INSTANCE.trackConfig(this);
    }

    /** 上游 {@code defaultConfigName} 的规则：{@code <modId>-<type 后缀>.toml}。 */
    private static String defaultConfigName(Type type, String modId) {
        return modId + "-" + type.extension() + ".toml";
    }

    public Type getType() {
        return type;
    }

    public String getFileName() {
        return fileName;
    }

    @SuppressWarnings("unchecked")
    public <T extends IConfigSpec<T>> IConfigSpec<T> getSpec() {
        return (IConfigSpec<T>) spec;
    }

    public String getModId() {
        return container.getModId();
    }

    /** 上游 {@code getConfigData()}：盘上读进来的那份配置；还没加载时为 {@code null}。 */
    public CommentedConfig getConfigData() {
        return configData;
    }

    /** 上游 {@code getHandler()}：这份配置用的文件处理器（TOML）。 */
    public ConfigFileTypeHandler getHandler() {
        return configHandler;
    }

    /**
     * 上游包内可见的 {@code setConfigData(CommentedConfig)}：由读取器在加载完成后回填。
     *
     * <p>挂上即生效：{@code spec.acceptConfig(data)} 一调，spec 的 {@code isLoaded()} 就从这一刻开始为真，
     * 模组下一次 {@code ConfigValue#get()} 读到的就是文件里的值。传 {@code null} 表示卸载。
     */
    void setConfigData(CommentedConfig configData) {
        this.configData = configData;
        this.spec.acceptConfig(configData);
    }

    /** 上游包内可见的 {@code fireEvent(IConfigEvent)}：把配置生命周期事件交给订阅者。 */
    void fireEvent(IConfigEvent event) {
        container.dispatchConfigEvent(event);
    }

    /** 上游 {@code getFullPath()}：配置文件在盘上的完整路径。 */
    public Path getFullPath() {
        if (!(configData instanceof CommentedFileConfig file)) {
            throw new IllegalStateException("ModConfig.getFullPath 需要已经加载的文件配置，现在没有（" + fileName
                    + "）：先让配置加载起来，才能说出它在盘上的位置");
        }
        return file.getNioPath();
    }

    /** 上游 {@code acceptSyncedConfig(byte[])}：服务端同步过来的配置字节 → 配置本体 → {@code Reloading} 事件。 */
    public void acceptSyncedConfig(byte[] contents) {
        CommentedConfig synced = (CommentedConfig) TomlFormat.instance().createParser()
                .parse(new ByteArrayInputStream(contents));
        setConfigData(synced);
        fireEvent(IConfigEvent.reloading(this));
    }

    /** 上游 {@code save()}：把当前这份配置写回盘。 */
    public void save() {
        if (!(configData instanceof CommentedFileConfig file)) {
            throw new IllegalStateException("ModConfig.save 需要已经加载的文件配置，现在没有（" + fileName
                    + "）：没有文件可写，不能假装写成功——那会让模组以为玩家的改动已落盘");
        }
        file.save();
    }
}
