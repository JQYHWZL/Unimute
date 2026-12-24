package dev.unimute.host.builtin;

import dev.unimute.host.HostJournal;
import java.util.Set;
import java.util.concurrent.ConcurrentHashMap;
import java.util.concurrent.atomic.AtomicInteger;
import net.minecraft.class_1799;
import net.minecraft.class_4587;
import net.minecraft.class_4597;
import net.minecraft.class_756;
import net.minecraft.class_811;
import net.minecraftforge.client.extensions.common.IClientItemExtensions;

/**
 * {@code IClientItemExtensions} 在**原版物品渲染路径**上的消费点：
 * {@link ClientItemExtensionHook} 每次被原版 {@code ItemRenderer#render} 调到，就由这里取扩展、
 * 记一笔、必要时把渲染交给模组的 {@code getCustomRenderer()}。
 *
 * <h2>为什么必须有这一个类</h2>
 *
 * <p>垫片已经按上游语义写好了（{@code IClientItemExtensions#of(...)} 走模组的
 * {@code initializeClient(Consumer)} 取实例），但在此之前 {@code dev/unimute/**} 里
 * <b>零消费点</b>：模组注册的自定义物品渲染器永远不会被问，玩家看到的是原版模型，
 * 日志里一行都没有。这是「注册成功、永远不会被调用」的同一个形状——只是发生在客户端渲染这一面。
 *
 * <h2>上游语义</h2>
 *
 * <p>上游 Forge 1.20.1 在 {@code ItemRenderer#render} 里问
 * {@code IClientItemExtensions.of(stack).getCustomRenderer()}：拿到的不是原版那个
 * {@code BlockEntityWithoutLevelRenderer}（{@code class_756}）时，交给它
 * {@code renderByItem}（{@code method_3166}）并**不再走原版那一套**。这里逐字照做：
 * 返回 {@code true} 时处理器取消原版方法。
 *
 * <h2>默认实例不接管</h2>
 *
 * <p>{@code of(...)} 在没有扩展时给 {@code DEFAULT}，而 {@code DEFAULT.getCustomRenderer()} 仍然
 * 返回原版那个渲染器（非 null）。所以判据是「**与默认那个不是同一个实例**」，不是「非 null」——
 * 只判非 null 会把每一件原版物品都截走，玩家看到的是空手。
 *
 * <h2>自证行</h2>
 *
 * <p>同一个（物品, 有没有扩展, 渲染器类）只打一行 {@code client-item-extensions-hook invoked
 * item=… extension=present|absent customRenderer=…}（首次必打，之后由 {@link #recordInvocation} 的集合去重）：
 * 这一行在日志里出现，才算「接口注入面被真的调用过」；只打一次是因为物品渲染每帧好几次，
 * 每帧一行会把报告冲垮，而「有没有被问到」一件就够证明。
 */
public final class ClientItemExtensionDispatch {

    /** 自证行前缀（验收按这一整行数，别改措辞）。 */
    static final String LEDGER = "client-item-extensions-hook invoked";

    private static final String PRESENT = "present";
    private static final String ABSENT = "absent";
    private static final String DEFAULT_RENDERER = "default";

    private static final AtomicInteger INVOCATIONS = new AtomicInteger();

    /** 已经打过自证行的（物品, 扩展有无, 渲染器类）三元组：同一形态只打一行。 */
    private static final Set<String> REPORTED = ConcurrentHashMap.newKeySet();

    private ClientItemExtensionDispatch() {}

    /**
     * 原版 {@code ItemRenderer#render}（{@code class_918#method_23179}）的 HEAD 调一次。
     *
     * <p>参数写成 {@code Object}（与 {@link HudDispatch#render} 同一条理由）：{@code InjectionWiring}
     * 的 {@code HANDLER_CALLS} 在注入之前按 public 解析这条成员，而那个类看不到 {@code net.minecraft}。
     * 收窄失败立刻抛——那说明注入点与处理器签名对不上，而「对不上」在渲染线程上必须响亮。
     *
     * @return {@code true} 表示模组接管了这次渲染，处理器据此取消原版方法
     */
    public static boolean render(Object stackObject, Object displayContextObject, Object poseObject,
            Object bufferObject, int light, int overlay) {
        class_1799 stack = narrow(stackObject, class_1799.class, "itemStack");
        class_811 displayContext = narrow(displayContextObject, class_811.class, "displayContext");
        class_4587 poseStack = narrow(poseObject, class_4587.class, "poseStack");
        class_4597 buffer = narrow(bufferObject, class_4597.class, "buffer");

        IClientItemExtensions extension = IClientItemExtensions.of(stack);
        boolean present = extension != null && extension != IClientItemExtensions.DEFAULT;
        class_756 renderer = present ? extension.getCustomRenderer() : null;
        boolean custom = renderer != null && renderer != IClientItemExtensions.DEFAULT.getCustomRenderer();
        recordInvocation(stack.method_7909().toString(), present,
                custom ? renderer.getClass().getName() : null);
        if (!custom) {
            return false;
        }
        renderer.method_3166(stack, displayContext, poseStack, buffer, light, overlay);
        return true;
    }

    /**
     * 记一次调用（自证行的唯一出口，也是用例直接验的那一格）。
     *
     * @param item            物品描述（{@code item.toString()}，例如 {@code minecraft:stone}）
     * @param extensionPresent 这一件有没有模组扩展（{@code of(...) != DEFAULT}）
     * @param customRenderer  模组自定义渲染器的类名；没有自定义渲染器时为 {@code null}
     */
    static void recordInvocation(String item, boolean extensionPresent, String customRenderer) {
        int number = INVOCATIONS.incrementAndGet();
        String key = item + "|" + extensionPresent + "|" + customRenderer;
        if (REPORTED.add(key)) {
            HostJournal.out().println(LEDGER + " item=" + item
                    + " extension=" + (extensionPresent ? PRESENT : ABSENT)
                    + " customRenderer=" + (customRenderer == null ? DEFAULT_RENDERER : customRenderer)
                    + " n=" + number);
        }
    }

    /** 这个进程里被原版渲染路径问过几次（用例与自证读同一份数）。 */
    public static int invocations() {
        return INVOCATIONS.get();
    }

    /** 清掉自证状态：同一进程第二次启动的日志要重新打那一行（与 {@code ClientTickDispatch#resetEvidence} 同形）。 */
    public static void resetEvidence() {
        INVOCATIONS.set(0);
        REPORTED.clear();
    }

    private static <T> T narrow(Object value, Class<T> type, String what) {
        if (!type.isInstance(value)) {
            throw new IllegalStateException("CLIENT_ITEM_EXTENSION_TYPE: ClientItemExtensionDispatch#render 的 "
                    + what + " 是 " + (value == null ? "null" : value.getClass().getName())
                    + "，注入点约定的是 " + type.getName() + "——注入签名与原版方法对不上");
        }
        return type.cast(value);
    }
}
