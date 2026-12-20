package dev.unimute.host.builtin;

import net.minecraftforge.client.event.InputEvent;
import net.minecraftforge.eventbus.api.Event;

/**
 * {@code InputEvent.Key} 的派发：原版 {@code KeyboardHandler#keyPress} 的 HEAD。
 *
 * <h2>可取消性严格照上游</h2>
 *
 * <p>{@code InputEvent.Key} 在 Forge 47.4.28 里**没有** {@code @Cancelable}。所以本类**从不读取消状态、
 * 也不取消原版**：对这条事件调 {@code setCanceled(true)} 会由 {@link Event#setCanceled} 抛
 * {@code UnsupportedOperationException}——那是上游行为，不是缺陷。把它做成「取消即吞掉这次按键」
 * 会让模组行为与上游分叉，症状是「某个模组在别的加载器上能用、在我们这里按键失灵」。
 *
 * <h2>为什么参数是基本类型而不是 {@code Object}</h2>
 *
 * <p>这一处没有「跨加载器只传 Object」的必要：{@code keyPress} 的五个形参全是基本类型（{@code JIIII}），
 * 事件构造也只吃基本类型。写成 {@code Object} 反而要在里面再窄化一次，多一个只可能抛错的步骤。
 */
public final class InputKeyDispatch {

    private InputKeyDispatch() {
    }

    /**
     * 派发一次按键事件。
     *
     * @param window    GLFW 窗口句柄（上游 {@code keyPress} 的第一个形参，事件不带它）
     * @param key       GLFW 键码
     * @param scanCode  平台扫描码
     * @param action    {@code 0} 松开 / {@code 1} 按下 / {@code 2} 重复
     * @param modifiers 修饰键位域
     */
    public static void key(long window, int key, int scanCode, int action, int modifiers) {
        dev.unimute.host.EventDispatch.post(new InputEvent.Key(key, scanCode, action, modifiers));
    }
}
