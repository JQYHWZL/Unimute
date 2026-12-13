package dev.unimute.host;

import java.util.Collections;
import java.util.LinkedHashMap;
import java.util.Map;

/**
 * 「我们**真的 post 过**的 Forge 事件类型」表：扫描器判「这条订阅我们派不了」之前，先查这张表。
 *
 * <p><b>为什么需要它</b>：仓里的垫片自己就会投递一大批 Forge 事件
 * （{@code MinecraftForge.EVENT_BUS.post(new …)}，例如 {@code ForgeEventFactory} 里的 tick/render 事件、
 * {@code RegistryBridge#postCommonSetup} 反射投递的 {@code FMLCommonSetupEvent}）。
 * 而订阅扫描器此前只认六条 {@link dev.unimute.adapt.event.EventKind} 投影，
 * 于是**已经在派发的事件**也被记成 {@code EVENT_UNMAPPED} 缺口 —— 账本朝悲观方向说谎，
 * 玩家会以为这块功能没生效，而实际上收到了。
 *
 * <p><b>每一行必须带投递点</b>（{@code 文件:行}）：没有 post 点的行不许进表。
 * 这是「能指出派发路径的实现方法」这条判据在这张表上的落地形式。
 *
 * <p><b>为什么不往 {@code EventKind} 里加</b>：{@code EventKind} 是**版本无关的规范身份**，
 * 它的字段是 Fabric 常量与匿名类校验用的回调方法名；把 Forge 特有的生命周期/客户端事件塞进去是污染，
 * 不是扩展。所以这张表与 {@code EventKind} 并存：前者回答「我们派不派得了」，后者回答「它在规范面叫什么」。
 *
 * <p><b>表不许漂</b>：{@code PostedForgeEventsDriftTest} 会对着源码扫
 * {@code EVENT_BUS.post(new …)}，表与扫出来的集合必须一致——多一条、少一条都红。
 */
public final class PostedForgeEvents {

    /**
     * 事件类内部名 → 投递点（{@code 文件:行}，用于复核）。
     *
     * <p>只收「仓内真的有 post 调用」的类型；{@code FMLClientSetupEvent} 之类没有 post 点的不在这里，
     * 它们的缺口是真的（要新建投递点，那是另一支）。
     */
    private static final Map<String, String> POSTED = build();

    private PostedForgeEvents() {}

    /** 这条事件的字节码名（{@code net/minecraftforge/...}，斜杠形态）是否真的被我们投递过。 */
    public static boolean isPosted(String internalName) {
        return POSTED.containsKey(internalName);
    }

    /** 投递点（{@code 文件:行}）；没投递过返回空串。 */
    public static String siteOf(String internalName) {
        return POSTED.getOrDefault(internalName, "");
    }

    /** 整张表（不可变，按事件名排序后的插入序）。 */
    public static Map<String, String> posted() {
        return POSTED;
    }

    private static Map<String, String> build() {
        Map<String, String> table = new LinkedHashMap<>();
        // tick / render tick：客户端主循环每次 tick 由 ForgeEventFactory 投递。
        table.put("net/minecraftforge/event/TickEvent$ClientTickEvent",
                "src/main/java/net/minecraftforge/event/ForgeEventFactory.java:1009");
        // 通用初始化阶段：落地之后由 RegistryBridge 按模组各投一次（反射，所以 grep 不到 post(new …) 的形态）。
        table.put("net/minecraftforge/fml/event/lifecycle/FMLCommonSetupEvent",
                "src/main/java/dev/unimute/host/RegistryBridge.java:937");
        // 实体刻：垫片自己在活的实体 tick 里投递。
        table.put("net/minecraftforge/event/entity/living/LivingEvent$LivingTickEvent",
                "src/main/java/net/minecraftforge/common/ForgeHooks.java:220");
        // 玩家 clone / startTracking：垫片在对应的原版路径上投递。
        table.put("net/minecraftforge/event/entity/player/PlayerEvent$Clone",
                "src/main/java/net/minecraftforge/event/ForgeEventFactory.java:580");
        table.put("net/minecraftforge/event/entity/player/PlayerEvent$StartTracking",
                "src/main/java/net/minecraftforge/event/ForgeEventFactory.java:380");
        return Collections.unmodifiableMap(table);
    }
}
