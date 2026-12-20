package dev.unimute.host.builtin;

import net.minecraft.class_1282;
import net.minecraft.class_1297;
import net.minecraft.class_1927;
import net.minecraft.class_1937;
import net.minecraft.class_5362;
import net.minecraftforge.event.ForgeEventFactory;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;
import org.spongepowered.asm.mixin.injection.callback.LocalCapture;

/**
 * 爆炸开始（{@code ExplosionEvent$Start}）的派发点：原版 {@code Level#explode}
 * （{@code class_1937#method_46668}）里 {@code Explosion} 构造完成之后、真正执行爆炸之前。
 *
 * <p><b>为什么不能挂 HEAD / RETURN</b>：HEAD 时 {@code Explosion} 实例还不存在（构造在偏移 102 之后），
 * 事件没有任何可携带的东西；RETURN 时爆炸已经执行完，取消再也来不及。上游 Forge 插在两者中间，
 * 是因为「能不能炸」这个判断要在爆炸对象存在、但尚未 {@code explode()} 的那一刻问。
 *
 * <p><b>字节级证据一：锚点指令（编译视图 {@code libs/minecraft-1.20.1-intermediary.jar}，
 * {@code javap -p -c net/minecraft/class_1937.class}）</b>：
 *
 * <pre>
 *   // public class_1927 method_46668(class_1297, class_1282, class_5362, DDD, F, Z,
 *   //                                class_1937$class_7867, Z)
 *   102: new           #35   // class net/minecraft/class_1927
 *   ...
 *   122: invokespecial #839  // class_1927."&lt;init&gt;":(Lclass_1937;Lclass_1297;Lclass_1282;Lclass_5362;DDDFZLclass_1927$class_4179;)V
 *   125: astore        15   // 局部变量表 slot 15 = explosion（127..142）
 *   127: aload         15
 *   129: invokevirtual #842  // class_1927.method_8348:()V     // explode() —— 锚点，全方法第 1 次、共 1 次
 *   132: aload         15
 *   134: iload         13
 *   136: invokevirtual #846  // class_1927.method_8350:(Z)V     // finalizeExplosion
 *   139: aload         15
 *   141: areturn
 * </pre>
 *
 * <p><b>字节级证据二：上游插在哪（{@code forge-1.20.1-47.4.28-client.jar}，{@code javap -p -c}
 * {@code net/minecraft/world/level/Level.class}，同一方法的 mojmap 名 {@code m_255278_}）</b>：
 *
 * <pre>
 *   130: invokespecial #1186  // Explosion."&lt;init&gt;":(...)V
 *   133: astore        16     // 注意：补丁 jar 里是 slot 16，原版是 slot 15（见下）
 *   135: aload_0
 *   136: aload         16
 *   138: invokestatic  #1190  // ForgeEventFactory.onExplosionStart:(LLevel;LExplosion;)Z
 *   141: ifeq          147
 *   144: aload         16
 *   146: areturn                // 取消时直接返回这个 Explosion，不执行 explode()
 * </pre>
 *
 * <p>设计划时只用 {@code owner + name + descriptor + ordinal}：偏移 138 只作佐证。
 *
 * <p><b>为什么捕获局部变量、以及槽号为什么不是补丁 jar 里的 16</b>：{@code @Inject} 的形参拿到的是被注入
 * 方法的十个形参，里面<b>没有</b> Explosion 实例——它是局部变量。补丁 jar 在爆炸对象之前多留了一个
 * {@code astore 15}（BlockInteraction 的副本），所以实例落在 slot 16；<b>原版里实例在 slot 15</b>
 * （{@code LocalVariableTable}: {@code 127 15 15 $$11 Lclass_1927;}）。这也是「偏移只作佐证」的实例：
 * 照抄补丁 jar 的槽号会捕获到别的东西，而字节码完全合法。这里的落点帧是槽 14
 * （{@code class_1927$class_4179}，102..142）与槽 15（{@code class_1927}，127..142）两格。
 *
 * <p><b>取消语义照上游</b>：事件取消时返回<b>这个</b> Explosion（{@code aload 16; areturn}），不返回 null，
 * 也不执行 {@code explode()}。所以处理器要 {@code setReturnValue(explosion)} 而不仅仅是 {@code cancel()}
 * （后者会给出返回类型的默认值 null，和上游不是一回事）。
 *
 * <p><b>接的是哪条缺口</b>：{@code ForgeEventFactory.onExplosionStart} 在整棵树上零调用方，订阅
 * {@code ExplosionEvent$Start} 的模组（保护领地、禁爆区、记录爆炸的那一类）永远收不到回调。
 */
@Mixin(targets = "net.minecraft.class_1937")
public final class ExplosionStartHook {

    // 处理器由 {@code MixinMerge} 以**实例方法**形式合入目标类，跑在目标实例上（`this` 是那个
    // `class_1937`），引擎从不实例化本类——所以这里不写构造器。写上它只会多一条谁都不调的成员。

    @Inject(
            method = "method_46668(Lnet/minecraft/class_1297;Lnet/minecraft/class_1282;Lnet/minecraft/class_5362;DDDFZLnet/minecraft/class_1937$class_7867;Z)Lnet/minecraft/class_1927;",
            at = @At(
                    value = "INVOKE",
                    target = "Lnet/minecraft/class_1927;method_8348()V",
                    ordinal = 0),
            cancellable = true,
            locals = LocalCapture.CAPTURE_FAILHARD)
    public void unimuteExplosionStart(
            class_1297 entity,
            class_1282 damageSource,
            class_5362 damageCalculator,
            double x,
            double y,
            double z,
            float radius,
            boolean fire,
            class_1937.class_7867 interaction,
            boolean custom,
            CallbackInfoReturnable<class_1927> cir,
            class_1927.class_4179 blockInteraction,
            class_1927 explosion) {
        if (ForgeEventFactory.onExplosionStart((class_1937) (Object) this, explosion)) {
            cir.setReturnValue(explosion);
        }
    }
}
