package dev.unimute.host.builtin;

import net.minecraft.class_1657;
import net.minecraft.class_3218;
import net.minecraft.class_3222;
import net.minecraftforge.event.ForgeEventFactory;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;
import org.spongepowered.asm.mixin.injection.callback.LocalCapture;

/**
 * 玩家跨维度（{@code PlayerEvent$PlayerChangedDimensionEvent}）的派发点之一：原版
 * {@code ServerPlayer#teleportTo(ServerLevel, double, double, double, float, float)}
 * （{@code class_3222#method_14251}）把玩家交给新维度、更新完玩家列表之后。
 *
 * <p><b>这个事件在上游有两个调用点，本条只接其中一个</b>，理由写在下面，另一处记在
 * {@code handoffs/h12-dispatch-candidates.md}：
 *
 * <ul>
 *   <li><b>本条</b>：{@code teleportTo} 的末尾（命令 / 插件式跨维度传送走这条）；</li>
 *   <li><b>未接</b>：{@code ServerPlayer#changeDimension(ServerLevel)}（原版 {@code method_5731}，
 *       传送门走这条）。它在原版里有<b>两条</b> {@code areturn}（偏移 94 与 511），端点锚点会把
 *       「同维度传送」那条也带上；而补丁版方法体被 Forge 重写过，偏移对不齐。要接必须先按
 *       {@code @At("FIELD")} 把落点钉到 507 的 {@code putfield} 之后，再补一条反例证明偏移 94
 *       那条不派发——本条 PR 不做。</li>
 * </ul>
 *
 * <p><b>字节级证据一：上游插在哪（{@code forge-1.20.1-47.4.28-client.jar}，{@code javap -p -c}
 * {@code net/minecraft/server/level/ServerPlayer.class}，{@code m_8999_}）</b>：
 *
 * <pre>
 *   236: aload_0
 *   237: getfield      #293   // ServerPlayer.f_8924_:LMinecraftServer;
 *   240: invokevirtual #297   // MinecraftServer.m_6846_:()LPlayerList;
 *   243: aload_0
 *   244: invokevirtual #1737  // PlayerList.m_11292_:(LServerPlayer;)V     // 锚点
 *   247: aload_0
 *   248: aload         10     // 旧维度（局部变量 slot 10）
 *   250: invokevirtual #1558  // ServerLevel.m_46472_:()LResourceKey;
 *   253: aload_1               // 新维度（形参 1）
 *   254: invokevirtual #1558  // ServerLevel.m_46472_:()LResourceKey;
 *   257: invokestatic  #1781  // ForgeEventFactory.firePlayerChangedDimensionEvent:(LPlayer;LResourceKey;LResourceKey;)V
 *   260: return
 * </pre>
 *
 * <p><b>字节级证据二：原版同一段（编译视图 {@code libs/minecraft-1.20.1-intermediary.jar}，
 * {@code javap -p -c -l net/minecraft/class_3222.class}）</b>：
 *
 * <pre>
 *   205: aload_0
 *   206: getfield      #259   // field_13995:LMinecraftServer;
 *   209: invokevirtual #263   // method_3760:()Lclass_3324;
 *   212: aload_0
 *   213: aload_1
 *   214: invokevirtual #1639  // class_3324.method_14606:(Lclass_3222;Lclass_3218;)V
 *   217: aload_0
 *   218: getfield      #259
 *   221: invokevirtual #263
 *   224: aload_0
 *   225: invokevirtual #1642  // class_3324.method_14594:(Lclass_3222;)V    // 锚点，全方法第 1 次、共 1 次
 *   228: return
 * </pre>
 *
 * <p>局部变量表在该点：{@code 42 186 10 $$6 Lclass_3218}（旧维度）、{@code 48 180 11 $$7 Lclass_5217}
 * （难度）。帧按槽位升序，所以只捕获第一格就能拿到旧维度；捕获不到由变换层带码拒绝。
 *
 * <p><b>接的是哪条缺口</b>：{@code ForgeEventFactory.firePlayerChangedDimensionEvent} 在整棵树上零调用方，
 * 订阅 {@code PlayerEvent$PlayerChangedDimensionEvent} 的模组（跨维度时重置 HUD/缓存的模组）永远收不到回调。
 */
@Mixin(targets = "net.minecraft.class_3222")
public final class PlayerChangedDimensionHook {

    /** 注入处理器由引擎实例化，因此必须是公开无参构造。 */
    public PlayerChangedDimensionHook() {}

    @Inject(
            method = "method_14251(Lnet/minecraft/class_3218;DDDFF)V",
            at = @At(
                    value = "INVOKE",
                    target = "Lnet/minecraft/class_3324;method_14594(Lnet/minecraft/class_3222;)V",
                    ordinal = 0,
                    shift = At.Shift.AFTER),
            locals = LocalCapture.CAPTURE_FAILHARD)
    public void unimutePlayerChangedDimension(
            class_3218 targetLevel,
            double x,
            double y,
            double z,
            float yaw,
            float pitch,
            CallbackInfo ci,
            class_3218 oldLevel) {
        ForgeEventFactory.firePlayerChangedDimensionEvent(
                (class_1657) (Object) this, oldLevel.method_27983(), targetLevel.method_27983());
    }
}
