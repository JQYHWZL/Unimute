package net.minecraftforge.common.capabilities;

import java.lang.reflect.ParameterizedType;
import java.lang.reflect.Type;

/**
 * 对标 Forge 1.20.1 / 47.4.x 的 {@code net.minecraftforge.common.capabilities.CapabilityToken}。
 *
 * <p>模组的用法是匿名子类 {@code new CapabilityToken<IItemHandler>() {}}，类型信息就在**泛型父类的实参**里
 * ——这也是上游 {@code getType()} 的取值方式。少这个类，所有「自己注册能力」的模组在链接期就断。
 */
public abstract class CapabilityToken<T> {

    /**
     * 这个 token 声称的能力类型名（形如 {@code net.minecraftforge.items.IItemHandler}）。
     *
     * <p>取不到泛型实参时**抛**而不是返回空串：空串会让上层把「我们没读到类型」当成「这个 token 没有类型」，
     * 于是所有能力查询一起安静地失败。
     */
    protected final String getType() {
        Type superType = getClass().getGenericSuperclass();
        if (superType instanceof ParameterizedType parameterized) {
            return parameterized.getActualTypeArguments()[0].getTypeName();
        }
        throw new UnsupportedOperationException(dev.unimute.host.HostFailure.SHIM_MEMBER_UNIMPLEMENTED + " " + "能力 token 没有带泛型实参（形如 new CapabilityToken<T>() {}）："
                + getClass().getName() + " 的父类型是 " + superType);
    }

    /**
     * 上游形态：{@code "CapabilityToken[" + getType() + "]"}（{@code javap -v} 的 BootstrapMethods 原文：
     * {@code StringConcatFactory.makeConcatWithConstants} 的配方串是 {@code CapabilityToken[\u0001]}）。
     *
     * <p><b>这里不转调 {@link #getType()}</b>：那个方法在拿不到泛型实参时带码抛（{@code SHIM_MEMBER_UNIMPLEMENTED}），
     * 而 {@code toString()} 会被日志与调试器<b>隐式调用</b>——打印一行 token 就把整场加载炸掉，比少一行诊断糟得多。
     * 取不到实参时退回一段点名类与原因的定位串：它只在日志里出现，不会让模组看见"这个 token 没有类型"这类假答案
     * （那个答案只由 {@link #getType()} 的调用点给出，且是带码的异常）。
     */
    @Override
    public String toString() {
        Type superType = getClass().getGenericSuperclass();
        if (superType instanceof ParameterizedType parameterized) {
            return "CapabilityToken[" + parameterized.getActualTypeArguments()[0].getTypeName() + "]";
        }
        return "CapabilityToken[" + getClass().getName() + ": 父类型 " + superType + " 不带泛型实参]";
    }
}
