package net.minecraftforge.client.extensions;

import dev.unimute.failure.HostCodes;
import java.util.Locale;
import net.minecraft.class_437;

/**
 * {@code Minecraft} 的扩展接口（对标 Forge 1.20.1 / 47.4.28 的
 * {@code net.minecraftforge.client.extensions.IForgeMinecraft}）。
 *
 * <p><b>用途</b>：模组用 {@code instanceof IForgeMinecraft} 拿到「压 GUI 层」与「取玩家语言」的能力。
 *
 * <p><b>三个 default 都未实现（抛带码异常），原因逐条写在这里</b>：
 * <ul>
 *   <li>{@code pushGuiLayer}/{@code popGuiLayer}：上游转手给 {@code ForgeHooksClient.pushGuiLayer/popGuiLayer}，
 *       那是 Forge 自己的 GUI 层栈；本仓没有 {@code ForgeHooksClient}，也没有「压一层 GUI」的宿主任
 *       务（我们自己的屏栈在 {@code host/builtin} 那一侧，接口不同）。用错误的栈去压会让返回值与模组期望不符。</li>
 *   <li>{@code getLocale}：<b>已实现</b>。上游取 {@code Minecraft.getLanguageManager().getJavaLocale()}，
 *       而 {@code getJavaLocale()} 是 Forge 打在 {@code LanguageManager} 上的补丁面（字段 + 在
 *       {@code setSelected} 里按 {@code split("_", 2)} 造 Locale）。我们没改那份字节，就在调用点按同一条
 *       式子算（{@link CompatLocale}），读的是原版 {@code getSelected()}。</li>
 * </ul>
 */
public interface IForgeMinecraft {

    default void pushGuiLayer(class_437 screen) {
        throw unimplemented("pushGuiLayer");
    }

    default void popGuiLayer() {
        throw unimplemented("popGuiLayer");
    }

    /**
     * 玩家选的语言对应的 {@link Locale}（上游：{@code self().getLanguageManager().getJavaLocale()}）。
     *
     * <p>{@code getJavaLocale()} 是 Forge 打在 {@code LanguageManager} 上的补丁面，我们没有改那份字节，
     * 所以在这里按那条补丁的同一条式子算（{@link CompatLocale}）：读原版 {@code getSelected()}。
     * 结果与上游逐字符一致，因为算的就是上游那两行。
     */
    default Locale getLocale() {
        return CompatLocale.of(((net.minecraft.class_310) (Object) this).method_1526().method_4669());
    }

    private static UnsupportedOperationException unimplemented(String member) {
        return new UnsupportedOperationException(
                HostCodes.CLIENT_EXTENSION_UNIMPLEMENTED + ": IForgeMinecraft#" + member
                        + " —— 见本接口的类注释（缺 ForgeHooksClient 的 GUI 层栈 / LanguageManager#getJavaLocale）");
    }
}
