package net.minecraftforge.server.command;

import com.mojang.brigadier.builder.ArgumentBuilder;
import com.mojang.brigadier.exceptions.CommandSyntaxException;
import java.lang.reflect.InvocationTargetException;
import java.lang.reflect.Method;
import java.text.DecimalFormat;
import net.minecraft.class_2168;
import net.minecraft.class_2170;
import net.minecraft.class_2181;
import net.minecraft.class_2378;
import net.minecraft.class_2561;
import net.minecraft.class_2874;
import net.minecraft.class_3218;
import net.minecraft.class_5321;
import net.minecraft.class_7924;
import net.minecraft.server.MinecraftServer;

/**
 * {@code /forge tps}（对标 Forge 1.20.1 / 47.4.x 的
 * {@code net.minecraftforge.server.command.TPSCommand}）。
 *
 * upstream: {@code forge-1.20.1-47.4.28-universal.jar}，{@code javap -p -c -s '…TPSCommand'} 逐条对照。
 *
 * <p><b>上游语义与实现范围</b>
 * <ul>
 *   <li>命令树照字节码：{@code tps} → {@code requires(hasPermission(0))} →
 *       {@code [dim]}（{@code DimensionArgument.dimension()}）与无参两支；无参那支先逐维度发一行，
 *       再发一行 {@code commands.forge.tps.summary.all}。</li>
 *   <li>数值照字节码：每维度取 {@code getTickTime(dimension())} 求平均再 {@code * 1.0E-6}（纳秒 → 毫秒），
 *       {@code Math.min(1000.0 / meanTickTime, 20)}；格式化器 {@code "########0.000"}。
 *       {@code getTickTime} 返回 {@code null} 时按上游用 {@code {0}} 顶上——上游的注释写着
 *       「null 表示世界没加载，不是非法」，{@code DimensionArgument} 已经挡掉了非法维度。</li>
 *   <li>汇总那一行读的是 {@code MinecraftServer#tickTimes}（原版字段，索引 jar 里是
 *       {@code public final long[] field_4573}，所以直接读字段与上游一致）。</li>
 * </ul>
 *
 * <p><b>{@code getTickTime} 为什么是反射调</b>：上游直接调
 * {@code MinecraftServer#getTickTime(Lnet/minecraft/class_5321;)[J}，而这个成员**不是原版成员**——
 * 它是 Forge 补丁面加的，本仓由 {@code dev/unimute/host/patch/ProgrammaticDonors} 在**运行期**补上
 * （{@code ForgeVanillaPatchTable} 里那条 {@code PATCHED_MEMBER}），编译视图里没有它，
 * 所以这里按名反射调用。**缺了要响**：查不到或调用失败一律抛，绝不在「没有计时」时编一份数出来——
 * 那会让玩家与模组作者都以为这是 TPS 的真实读数。
 *
 * <p>语义差（这条由补丁自己宣告，不在本类重复）：那条 donor 的实现是 {@code return this.field_4573}，
 * 也就是**所有维度拿到同一份数组**——原版只有一个 {@code long[]}，Forge 也只是把它按维度返回。
 * 所以逐维度的行在 1.20.1 上读数相同，这是上游形态，不是本类的近似。
 *
 * <p><b>与模组的优先级</b>：本类属于<b>兜底实现</b>——模组若自带同名类，以模组的为准（一个名字一个定义者）。
 */
class TPSCommand {

    private static final DecimalFormat TIME_FORMATTER = new DecimalFormat("########0.000");

    private static final long[] UNLOADED = new long[] {0};

    private static final String GET_TICK_TIME = "getTickTime";

    /** 运行期才存在的成员：解析一次就够，解析不到时下面的异常会把理由写全。 */
    private static Method getTickTime;

    private TPSCommand() {
    }

    static ArgumentBuilder<class_2168, ?> register() {
        return class_2170.method_9247("tps")
                .requires(source -> source.method_9259(0))
                .then(class_2170.method_9244("dim", class_2181.method_9288())
                        .executes(ctx -> sendTime(ctx.getSource(), class_2181.method_9289(ctx, "dim"))))
                .executes(ctx -> {
                    for (class_3218 dim : ctx.getSource().method_9211().method_3738()) {
                        sendTime(ctx.getSource(), dim);
                    }
                    if (Boolean.TRUE) {
                        throw new UnsupportedOperationException(dev.unimute.host.HostFailure.SHIM_MEMBER_UNIMPLEMENTED + " 1.21.1 的 MinecraftServer 已无 field_4573（tickTimes），TPS 未实现");
                    }
                    double meanTickTime = 0.0D;
                    double meanTPS = Math.min(1000.0D / meanTickTime, 20);
                    ctx.getSource().method_9226(() -> class_2561.method_43469("commands.forge.tps.summary.all",
                            TIME_FORMATTER.format(meanTickTime), TIME_FORMATTER.format(meanTPS)), false);
                    return 0;
                });
    }

    private static int sendTime(class_2168 cs, class_3218 dim) throws CommandSyntaxException {
        long[] times = tickTimes(cs.method_9211(), dim.method_27983());
        if (times == null) {
            times = UNLOADED;
        }
        class_2378<class_2874> reg = cs.method_30497().method_30530(class_7924.field_41241);
        double worldTickTime = mean(times) * 1.0E-6D;
        double worldTPS = Math.min(1000.0D / worldTickTime, 20);
        cs.method_9226(() -> class_2561.method_43469("commands.forge.tps.summary.named",
                dim.method_27983().method_29177().toString(),
                reg.method_10221(dim.method_8597()),
                TIME_FORMATTER.format(worldTickTime), TIME_FORMATTER.format(worldTPS)), false);
        return 1;
    }

    /** 调运行期补出来的 {@code MinecraftServer#getTickTime(ResourceKey)[J}。缺了就抛，不返回编出来的数。 */
    private static long[] tickTimes(MinecraftServer server, class_5321<?> dimension) {
        Method method = tickTimeGetter();
        try {
            return (long[]) method.invoke(server, dimension);
        } catch (IllegalAccessException | InvocationTargetException e) {
            throw new IllegalStateException("TPSCommand: MinecraftServer#getTickTime 调不通——它是运行期补的成员，"
                    + "调不通说明这条补丁不在，不是「这个维度没有计时」；此时报 TPS 只能是编的", e);
        }
    }

    private static Method tickTimeGetter() {
        if (getTickTime == null) {
            try {
                getTickTime = MinecraftServer.class.getMethod(GET_TICK_TIME, class_5321.class);
            } catch (NoSuchMethodException e) {
                throw new IllegalStateException("TPSCommand: MinecraftServer 上没有 getTickTime(ResourceKey)[J——"
                        + "它不是原版成员，由 host/patch/ProgrammaticDonors 在运行期补；查不到就是补丁没装，"
                        + "这时报出来的 TPS 只能是编的", e);
            }
        }
        return getTickTime;
    }

    private static long mean(long[] values) {
        long sum = 0L;
        for (long value : values) {
            sum += value;
        }
        return sum / values.length;
    }
}
