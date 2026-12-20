package net.minecraftforge.logging;

/**
 * 上游 Forge 47.4.28 的 {@code net.minecraftforge.logging.CrashReportExtender}：
 * 把模组信息与 Forge 自己的段落追加进崩溃报告的扩展点。
 *
 * <h2>对齐情况（基线 MEMBER 行：{@code M <init>()}）</h2>
 *
 * <p><b>实现了</b>：公开无参构造器（上游就是这一条公开面）。
 *
 * <p><b>没实现</b>：{@code enhanceCrashReport(...)} / {@code addCrashReportHeader(...)} 一族。
 * 它们要 {@code CrashReport} 与 FML 的模组表；本宿主没有 FML 的模组表，声明一个「加过了」的空方法
 * 会让玩家以为报告里已经有模组信息。**不声明** = 调用即 {@code NoSuchMethodError}，响亮。
 *
 * <p>本类存在的唯一理由是：模组字节码的描述符里带着这个类型。它不该被当成「崩溃报告已经增强过」的证据。
 */
public class CrashReportExtender {

    public CrashReportExtender() {
    }
}
