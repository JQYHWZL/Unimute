package net.minecraftforge.versions.mcp;

/**
 * 版本号查询（对标 Forge 1.20.1 / 47.4.x 的 {@code net.minecraftforge.versions.mcp.MCPVersion}）。
 *
 * <p>upstream: {@code forge-1.20.1-47.4.28-universal.jar}，
 * {@code javap -p -c '…MCPVersion'} 逐条对照。上游的静态初始化顺序是
 * {@code JarVersionLookupHandler.getSpecificationVersion(MCPVersion.class).orElse(FMLLoader.versionInfo().mcVersion())}，
 * 拿不到就抛 {@code RuntimeException("Missing MC version, cannot continue")}；MCP 版本同样从**自己这只 jar 的
 * manifest** 读 {@code Implementation-Version}。成员面是三个静态方法与两个私有静态字段。
 *
 * <p><b>有意偏离上游：取值来源不同，成员面不变</b>
 * <ul>
 *   <li>上游<b>读自带 jar 的 manifest</b>；我们<b>读 {@code contracts/version-identity.json}</b>
 *       （经 {@code dev.unimute.host.shims.LoaderIdentity}，它的 {@code CONTRACT} 常量就是这个路径）。
 *       理由是仓库的「唯一主导原则」：版本身份只有一处来源。两处各答一次，就会出现
 *       「身份表答 {@code 47.4.28}、这里答别的」这种谁都想不到的错配——而那恰恰是
 *       {@code contracts/version-identity.json} 的 {@code note} 里点名禁止的形态。</li>
 *   <li>{@link #getMCVersion()} <b>已实现</b>：答 {@code LoaderIdentity.minecraft()}（当前 {@code 1.20.1}）。</li>
 *   <li>{@link #getMCPVersion()} 与 {@link #getMCPandMCVersion()} <b>未实现，抛
 *       {@link UnsupportedOperationException}</b>：身份表里目前只有
 *       {@code minecraft / forge / neoforge / fabricloader / fabric} 五条，<b>没有 {@code mcp} 这一条</b>。
 *       按仓库口径「没实现的成员宁可抛也不返回假值」，这里不编一个 MCP 版本号出来。</li>
 * </ul>
 *
 * <p><b>这是一条契约需求（不在本泳道路径内）</b>：在 {@code contracts/version-identity.json} 里加一条
 * {@code id="mcp"}，取值 {@code 20230612.114412}，依据写 {@code libs/mcp_config-1.20.1-20230612.114412.zip}
 * 的文件名。加完之后 {@link #getMCPVersion()} 与 {@link #getMCPandMCVersion()} 按同一来源实现，
 * 本类不需要第二处版本来源。
 */
public class MCPVersion {

    /** 身份表里缺的那一条：这两个成员要它才能作答。与拒绝码同形的常量，便于报表按码聚合。 */
    private static final String MCP_IDENTITY_ABSENT = "MCP_IDENTITY_ABSENT";

    public static String getMCVersion() {
        return dev.unimute.host.shims.LoaderIdentity.minecraft();
    }

    public static String getMCPVersion() {
        throw new UnsupportedOperationException(
                MCP_IDENTITY_ABSENT + " getMCPVersion：contracts/version-identity.json 没有 id=mcp 的身份，"
                        + "按「不返回假值」抛；补一条 mcp 身份后本方法按同一来源实现。"
                        + " upstream=net.minecraftforge.versions.mcp.MCPVersion#getMCPVersion");
    }

    public static String getMCPandMCVersion() {
        throw new UnsupportedOperationException(
                MCP_IDENTITY_ABSENT + " getMCPandMCVersion：上游是 mcpVersion + \"/\" + mcVersion，"
                        + "mcp 那一段在身份表里没有，所以整条抛；补一条 mcp 身份后按同一来源实现。"
                        + " upstream=net.minecraftforge.versions.mcp.MCPVersion#getMCPandMCVersion");
    }
}
