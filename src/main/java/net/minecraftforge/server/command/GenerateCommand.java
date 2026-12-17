package net.minecraftforge.server.command;

import com.mojang.brigadier.arguments.IntegerArgumentType;
import com.mojang.brigadier.builder.ArgumentBuilder;
import net.minecraft.class_2164;
import net.minecraft.class_2168;
import net.minecraft.class_2170;
import net.minecraft.class_2181;
import net.minecraft.class_2262;
import net.minecraft.class_2338;
import net.minecraft.class_3218;
import net.minecraftforge.common.WorldWorkerManager;

/**
 * {@code /forge generate}（对标 Forge 1.20.1 / 47.4.x 的
 * {@code net.minecraftforge.server.command.GenerateCommand}）。
 *
 * <p>upstream: {@code forge-1.20.1-47.4.28-universal.jar}，
 * {@code javap -p -c -s '…GenerateCommand'} 逐条对照（dump 存
 * {@code ~/.capy/work/forge-shims/gen.txt}）。
 *
 * <p><b>上游语义与实现范围</b>
 * <ul>
 *   <li>命令树照字节码：{@code literal("generate")} → {@code requires(hasPermission(4))}
 *       → {@code pos} → {@code count}（下限 1）→ 可选 {@code dim} → 可选 {@code interval}；
 *       三层 {@code executes} 分别对应「带 dim+interval」「带 dim（interval 取 -1）」「都不带（维度取执行者所在维度、
 *       interval 取 -1）」，{@code -1} 取自字节码的 {@code iconst_m1}。</li>
 *   <li>执行体照字节码：把起点按 {@code >> 4} 折成区块坐标（y 固定 0），建 {@link ChunkGenWorker}
 *       （区块数、所在维度、通知间隔逐个透传），先给发起人发一行 worker 自己的开工文案（{@code sendSuccess(…, true)}，
 *       字节码里 {@code iconst_1}），再挂到 {@link WorldWorkerManager}，返回 {@code 0}。</li>
 *   <li>参数异常照上游签名声明 {@link class_2164}（{@code CommandRuntimeException}，非受检）。</li>
 * </ul>
 *
 * <p><b>与模组的优先级</b>：本类属于<b>兜底实现</b>——模组若自带同名类，以模组的为准（一个名字一个定义者）；
 * 只有模组没有提供时，才落到本类。上面的实现范围描述的是<b>本类自己</b>的行为，不因这条而改变。
 */
class GenerateCommand {

    private GenerateCommand() {
    }

    static ArgumentBuilder<class_2168, ?> register() {
        return class_2170.method_9247("generate")
                .requires(source -> source.method_9259(4))
                .then(class_2170.method_9244("pos", class_2262.method_9698())
                        .then(class_2170.method_9244("count", IntegerArgumentType.integer(1))
                                .then(class_2170.method_9244("dim", class_2181.method_9288())
                                        .then(class_2170.method_9244("interval", IntegerArgumentType.integer())
                                                .executes(ctx -> execute(
                                                        ctx.getSource(),
                                                        class_2262.method_9697(ctx, "pos"),
                                                        getInt(ctx, "count"),
                                                        class_2181.method_9289(ctx, "dim"),
                                                        getInt(ctx, "interval"))))
                                        .executes(ctx -> execute(
                                                ctx.getSource(),
                                                class_2262.method_9697(ctx, "pos"),
                                                getInt(ctx, "count"),
                                                class_2181.method_9289(ctx, "dim"),
                                                -1)))
                                .executes(ctx -> execute(
                                        ctx.getSource(),
                                        class_2262.method_9697(ctx, "pos"),
                                        getInt(ctx, "count"),
                                        ctx.getSource().method_9225(),
                                        -1))));
    }

    private static int getInt(com.mojang.brigadier.context.CommandContext<class_2168> ctx, String name) {
        return IntegerArgumentType.getInteger(ctx, name);
    }

    private static int execute(class_2168 sender, class_2338 pos, int count, class_3218 dim, int interval)
            throws class_2164 {
        class_2338 chunkStart = new class_2338(pos.method_10263() >> 4, 0, pos.method_10260() >> 4);
        ChunkGenWorker worker = new ChunkGenWorker(sender, chunkStart, count, dim, interval);
        sender.method_9226(() -> worker.getStartMessage(sender), true);
        WorldWorkerManager.addWorker(worker);
        return 0;
    }
}
