package net.minecraftforge.server.command;

import com.mojang.brigadier.arguments.IntegerArgumentType;
import com.mojang.brigadier.builder.ArgumentBuilder;
import java.text.DecimalFormat;
import java.util.ArrayList;
import java.util.Collections;
import java.util.Comparator;
import java.util.List;
import java.util.function.Function;
import net.minecraft.class_1297;
import net.minecraft.class_2164;
import net.minecraft.class_2168;
import net.minecraft.class_2170;
import net.minecraft.class_2338;
import net.minecraft.class_2561;
import net.minecraft.class_2586;
import net.minecraftforge.registries.ForgeRegistries;
import net.minecraftforge.server.timings.ForgeTimings;
import net.minecraftforge.server.timings.TimeTracker;

/**
 * {@code /forge track}（对标 Forge 1.20.1 / 47.4.x 的
 * {@code net.minecraftforge.server.command.TrackCommand}）。
 *
 * <p>upstream: {@code forge-1.20.1-47.4.28-universal.jar}，
 * {@code javap -p -c -s '…TrackCommand'} 与四个嵌套类逐条对照（dump 存
 * {@code ~/.capy/work/forge-shims/track*.txt}）。
 *
 * <p><b>上游语义与实现范围</b>
 * <ul>
 *   <li>命令树照字节码：{@code track} 下挂 {@code start} / {@code reset} / {@code entity} / {@code te}。
 *       <b>{@code start} 在字节码里被挂了两遍</b>（{@code res/40} 与 {@code res/48} 都是
 *       {@code StartTrackingCommand.register()}）——这是上游的真实形态，照抄：Brigadier 的
 *       {@code then} 对同名 {@code literal} 建的是同一个子节点，所以结果不是两个 {@code start}，
 *       而是同一个节点被合并了两次子节点。改成一个不会更好，只会让树与上游的形状不同。</li>
 *   <li>{@code start te|entity <duration>}：{@code IntegerArgumentType.integer(1)}，{@code requires(hasPermission(2))}，
 *       体是「先 {@code reset()} 再 {@code enable(duration)}」，文案键 {@code commands.forge.tracking.be.enabled} /
 *       {@code …entity.enabled}，{@code sendSuccess(…, true)}。</li>
 *   <li>{@code reset te|entity}：只调 {@code reset()}，文案键 {@code …be.reset} / {@code …entity.reset}，同样 {@code true}。</li>
 *   <li>{@code entity} / {@code te}（看结果）：取 {@code getTimingData()}，按 {@link ForgeTimings#getAverageTimings()}
 *       升序再 {@link Collections#reverse(List)}（上游先升序再反过来，等于降序，照抄），过滤掉对象已被回收的条目、
 *       只取前 10 条，每条一行 {@code commands.forge.tracking.timing_entry}；一条都没有时发
 *       {@code commands.forge.tracking.no_data}。单位换算是上游的原样：
 *       大于 1000 纳秒级数值就除以 1000 报 {@code ms}，否则报 {@code μs}（{@code &#92;u03bcs}），
 *       格式化器是 {@code "#####0.00"}。</li>
 *   <li>两个计时单例 {@link TimeTracker#ENTITY_UPDATE} / {@link TimeTracker#BLOCK_ENTITY_UPDATE} 与
 *       {@link ForgeTimings} 是同包的既有实现（{@code net/minecraftforge/server/timings}）。上游 47.4.28 的
 *       {@code server/timings} 包里**只有这两个类**，没有别的类型承载统计——本类也不假设有。</li>
 * </ul>
 *
 * <p><b>与模组的优先级</b>：本类属于<b>兜底实现</b>——模组若自带同名类，以模组的为准（一个名字一个定义者）。
 */
class TrackCommand {

    private static final DecimalFormat TIME_FORMAT = new DecimalFormat("#####0.00");

    private TrackCommand() {
    }

    static ArgumentBuilder<class_2168, ?> register() {
        return class_2170.method_9247("track")
                .then(StartTrackingCommand.register())
                .then(ResetTrackingCommand.register())
                .then(TrackResultsEntity.register())
                .then(TrackResultsBlockEntity.register())
                .then(StartTrackingCommand.register());
    }

    private static class StartTrackingCommand {

        static ArgumentBuilder<class_2168, ?> register() {
            return class_2170.method_9247("start")
                    .requires(source -> source.method_9259(2))
                    .then(class_2170.method_9247("te")
                            .then(class_2170.method_9244("duration", IntegerArgumentType.integer(1))
                                    .executes(ctx -> {
                                        int duration = IntegerArgumentType.getInteger(ctx, "duration");
                                        TimeTracker.BLOCK_ENTITY_UPDATE.reset();
                                        TimeTracker.BLOCK_ENTITY_UPDATE.enable(duration);
                                        ctx.getSource().method_9226(() -> class_2561.method_43469(
                                                "commands.forge.tracking.be.enabled", duration), true);
                                        return 0;
                                    })))
                    .then(class_2170.method_9247("entity")
                            .then(class_2170.method_9244("duration", IntegerArgumentType.integer(1))
                                    .executes(ctx -> {
                                        int duration = IntegerArgumentType.getInteger(ctx, "duration");
                                        TimeTracker.ENTITY_UPDATE.reset();
                                        TimeTracker.ENTITY_UPDATE.enable(duration);
                                        ctx.getSource().method_9226(() -> class_2561.method_43469(
                                                "commands.forge.tracking.entity.enabled", duration), true);
                                        return 0;
                                    })));
        }
    }

    private static class ResetTrackingCommand {

        static ArgumentBuilder<class_2168, ?> register() {
            return class_2170.method_9247("reset")
                    .requires(source -> source.method_9259(2))
                    .then(class_2170.method_9247("te")
                            .executes(ctx -> {
                                TimeTracker.BLOCK_ENTITY_UPDATE.reset();
                                ctx.getSource().method_9226(() -> class_2561.method_43469(
                                        "commands.forge.tracking.be.reset"), true);
                                return 0;
                            }))
                    .then(class_2170.method_9247("entity")
                            .executes(ctx -> {
                                TimeTracker.ENTITY_UPDATE.reset();
                                ctx.getSource().method_9226(() -> class_2561.method_43469(
                                        "commands.forge.tracking.entity.reset"), true);
                                return 0;
                            }));
        }
    }

    private static class TrackResults {

        /**
         * 上游：取统计、按平均值升序排、再整体反过来（等价于降序），返回值直接进 {@code limit(10)}。
         */
        private static <T> List<ForgeTimings<T>> getSortedTimings(TimeTracker<T> tracker) {
            ArrayList<ForgeTimings<T>> list = new ArrayList<>();
            list.addAll(tracker.getTimingData());
            list.sort(Comparator.comparingDouble(ForgeTimings::getAverageTimings));
            Collections.reverse(list);
            return list;
        }

        private static <T> int execute(class_2168 source, TimeTracker<T> tracker,
                Function<ForgeTimings<T>, class_2561> toString) throws class_2164 {
            List<ForgeTimings<T>> timingsList = getSortedTimings(tracker);
            if (timingsList.isEmpty()) {
                source.method_9226(() -> class_2561.method_43469("commands.forge.tracking.no_data"), true);
            } else {
                timingsList.stream()
                        .filter(timings -> timings.getObject().get() != null)
                        .limit(10)
                        .forEach(timings -> source.method_9226(() -> toString.apply(timings), true));
            }
            return 0;
        }
    }

    private static class TrackResultsEntity {

        static ArgumentBuilder<class_2168, ?> register() {
            return class_2170.method_9247("entity")
                    .executes(ctx -> TrackResults.execute(ctx.getSource(), TimeTracker.ENTITY_UPDATE, data -> {
                        class_1297 entity = data.getObject().get();
                        if (entity == null) {
                            return class_2561.method_43469("commands.forge.tracking.invalid");
                        }
                        class_2338 pos = entity.method_23312();
                        double averageTimings = data.getAverageTimings();
                        String tickTime = (averageTimings > 1000
                                ? TIME_FORMAT.format(averageTimings / 1000)
                                : TIME_FORMAT.format(averageTimings)) + (averageTimings < 1000 ? "\u03bcs" : "ms");
                        return class_2561.method_43469("commands.forge.tracking.timing_entry",
                                ForgeRegistries.ENTITY_TYPES.getKey(entity.method_5864()),
                                entity.method_37908().method_27983().method_29177().toString(),
                                pos.method_10263(), pos.method_10264(), pos.method_10260(), tickTime);
                    }));
        }
    }

    private static class TrackResultsBlockEntity {

        static ArgumentBuilder<class_2168, ?> register() {
            return class_2170.method_9247("te")
                    .executes(ctx -> TrackResults.execute(ctx.getSource(), TimeTracker.BLOCK_ENTITY_UPDATE, data -> {
                        class_2586 blockEntity = data.getObject().get();
                        if (blockEntity == null) {
                            return class_2561.method_43469("commands.forge.tracking.invalid");
                        }
                        class_2338 pos = blockEntity.method_11016();
                        double averageTimings = data.getAverageTimings();
                        String tickTime = (averageTimings > 1000
                                ? TIME_FORMAT.format(averageTimings / 1000)
                                : TIME_FORMAT.format(averageTimings)) + (averageTimings < 1000 ? "\u03bcs" : "ms");
                        return class_2561.method_43469("commands.forge.tracking.timing_entry",
                                ForgeRegistries.BLOCK_ENTITY_TYPES.getKey(blockEntity.method_11017()),
                                blockEntity.method_10997().method_27983().method_29177().toString(),
                                pos.method_10263(), pos.method_10264(), pos.method_10260(), tickTime);
                    }));
        }
    }
}
