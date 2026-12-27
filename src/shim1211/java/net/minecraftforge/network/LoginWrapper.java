package net.minecraftforge.network;

import net.minecraft.class_2960;

/**
 * FML 登录包装通道（对标 {@code net.minecraftforge:forge:1.20.1-47.4.28} 里同名类）。
 * 本宿主不走 FML 的登录包装协议，这里只给上游那个公开常量 {@link #WRAPPER}。
 */
public class LoginWrapper {

    /** 上游 {@code WRAPPER}：{@code fml:loginwrapper}。 */
    public static final class_2960 WRAPPER = class_2960.method_60655("fml", "loginwrapper");

    LoginWrapper() {
    }
}
