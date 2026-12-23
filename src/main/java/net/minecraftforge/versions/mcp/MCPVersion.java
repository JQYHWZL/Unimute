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
 *       （经 {@code dev.unimute.host.LoaderIdentity}，它的 {@code CONTRACT} 常量就是这个路径）。
 *       理由是仓库的「唯一主导原则」：版本身份只有一处来源。两处各答一次，就会出现
 *       「身份表答 {@code 47.4.28}、这里答别的」这种谁都想不到的错配——而那恰恰是
 *       {@code contracts/version-identity.json} 的 {@code note} 里点名禁止的形态。</li>
 *   <li>三个成员<b>全部委托给身份表</b>，本类不存任何版本字面量：
 *       {@link #getMCVersion()} → {@code LoaderIdentity.minecraft()}；
 *       {@link #getMCPVersion()} → {@code LoaderIdentity.versionOf("mcp")}；
 *       {@link #getMCPandMCVersion()} → 上面两个以 {@code "/"} 相连（<b>mc 也走同一个来源</b>，
 *       不硬编码 {@code 1.20.1}——版本区间求值与身份作答必须同源）。</li>
 *   <li>身份表里没有 {@code mcp} 时，{@code LoaderIdentity.versionOf} 会抛
 *       {@code IllegalStateException("VERSION_IDENTITY_ABSENT: …")}，<b>这个码原样透出</b>，
 *       本类不另造一个码——造第二个码会让报表按码聚合时把一个事实记成两处。</li>
 * </ul>
 *
 * <p><b>与模组的优先级</b>：本类属于<b>兜底实现</b>——模组若自带同名类，以模组的为准（一个名字一个定义者）；
 * 只有模组没有提供时，才落到本类。上面的实现范围描述的是<b>本类自己</b>的行为，不因这条而改变。
 */
public class MCPVersion {

    public static String getMCVersion() {
        return dev.unimute.host.LoaderIdentity.minecraft();
    }

    public static String getMCPVersion() {
        return dev.unimute.host.LoaderIdentity.versionOf("mcp");
    }

    public static String getMCPandMCVersion() {
        return dev.unimute.host.LoaderIdentity.versionOf("mcp")
                + "/"
                + dev.unimute.host.LoaderIdentity.versionOf("minecraft");
    }
}
