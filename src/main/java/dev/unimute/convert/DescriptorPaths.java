package dev.unimute.convert;

/**
 * 制品里**描述符文件的位置**：模组元数据只有这几个名字，写一次就够。
 *
 * <h2>为什么要有这一处</h2>
 *
 * <p>{@code META-INF/mods.toml} 此前在四个类里各有一个路径常量：{@code convert.InputKind.MODS_TOML}、
 * {@code convert.LoaderClaims.FORGE_DESCRIPTOR}、{@code convert.forge.ModsTomlScan.PATH}、
 * {@code depend.ForgeModsToml.PATH}。四处描述的是同一件外部事实（制品的条目名），
 * 任何一处改错（少个前缀、大小写不同）都只会让**那一条**判据恒不命中——而「查不到」与
 * 「真的没有」在报表上长得一模一样（见 AGENTS「查不到不等于不存在」）。
 *
 * <p>本类只放**条目名**，不放判据：谁在什么条件下读哪一份，仍归各自的解析器。
 */
public final class DescriptorPaths {

    /** Forge（1.20.1 及其前）的模组描述符。 */
    public static final String MODS_TOML = "META-INF/mods.toml";

    /** NeoForge 1.20.2+ 的描述符；1.20.1 上两者可能同时存在（同一件制品两份描述符是合法形态）。 */
    public static final String NEOFORGE_MODS_TOML = "META-INF/neoforge.mods.toml";

    /** Fabric 的模组描述符。 */
    public static final String FABRIC_MOD_JSON = "fabric.mod.json";

    private DescriptorPaths() {
    }
}
