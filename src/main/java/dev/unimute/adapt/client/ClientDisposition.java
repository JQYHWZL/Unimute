package dev.unimute.adapt.client;

/**
 * 一条{@linkplain UnmappedClientDeclaration 未映射客户端声明}的处置。
 *
 * <p>两种处置必须在数据上分得开，因为它们的账不一样：
 *
 * <ul>
 *   <li>{@link #OPEN_GAP}：认不出的声明形态。适配面不全（加载器自己的问题），折成
 *       {@code CLIENT_UNMAPPED} 缺口，默认继续加载、{@code --strict} 下才中止；</li>
 *   <li>{@link #HEADLESS_NOT_TRIGGERED}：面认得、书面依据也在——按上游语义，这一面只在客户端
 *       {@code 有}屏幕/视窗/渲染循环/客户端世界/网络连接/聊天的时候才会被调用，无头宿主里合法地
 *       不会触发（依据见 {@link ClientEventSurfaces} 的 {@code basis}）。记录仍然逐条留着（不是
 *       「没有声明」），但按书面依据核销，不计入开放缺口。</li>
 * </ul>
 */
public enum ClientDisposition {
    /** 开放缺口：计入 {@code CLIENT_UNMAPPED}。 */
    OPEN_GAP,
    /** 按上游语义无头宿主不触发：保留记录、按书面依据核销，不计入开放缺口。 */
    HEADLESS_NOT_TRIGGERED;

    /** 是否已按书面依据核销（不是开放缺口）。 */
    public boolean settled() {
        return this != OPEN_GAP;
    }
}
