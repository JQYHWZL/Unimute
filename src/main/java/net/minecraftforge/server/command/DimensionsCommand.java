package net.minecraftforge.server.command;

import com.mojang.brigadier.builder.ArgumentBuilder;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.stream.Collectors;
import net.minecraft.class_2168;
import net.minecraft.class_2170;
import net.minecraft.class_2378;
import net.minecraft.class_2561;
import net.minecraft.class_2874;
import net.minecraft.class_2960;
import net.minecraft.class_3218;
import net.minecraft.class_7924;

/**
 * {@code /forge dimensions}（对标 Forge 1.20.1 / 47.4.x 的
 * {@code net.minecraftforge.server.command.DimensionsCommand}）。
 *
 * <p>upstream: {@code forge-1.20.1-47.4.28-universal.jar}，
 * {@code javap -p -c -s '…DimensionsCommand'} 逐条对照（dump 存
 * {@code ~/.capy/work/forge-shims/dims.txt}）。
 *
 * <p><b>上游语义与实现范围</b>
 * <ul>
 *   <li>{@link #register()} 的命令树照字节码：{@code literal("dimensions")}
 *       → {@code requires(source -> source.hasPermission(0))} → {@code executes(...)}，无子节点。</li>
 *   <li>执行体照字节码的<b>顺序</b>：先给发起人发一行 {@code commands.forge.dimensions.list}（{@code sendSuccess(…, true)}，
 *       广播），再从 {@code registryAccess().registryOrThrow(Registries.DIMENSION_TYPE)} 取维度类型注册表，
 *       然后把 {@code server.getAllLevels()} 按「维度类型 id → 该类型下的维度 id 列表」聚合，
 *       最后按 key 排序逐个发一行（{@code sendSuccess(…, false)}，不广播）。</li>
 *   <li>每行的文本照字节码里的拼接常量：{@code <维度类型 id>: <维度 id 以 ", " 连接>}，
 *       维度 id 先 {@code ResourceLocation::toString} 再 {@code sorted()}——字节码里那次 {@code map} 是多余的
 *       （{@code joining} 本来就会调 {@code toString}），但照抄不改，免得输出顺序与上游不同。</li>
 *   <li>权限等级 {@code 0}、返回值 {@code 0} 均取自字节码的 {@code iconst_0}。</li>
 * </ul>
 *
 * <p><b>与模组的优先级</b>：本类属于<b>兜底实现</b>——模组若自带同名类，以模组的为准（一个名字一个定义者）；
 * 只有模组没有提供时，才落到本类。上面的实现范围描述的是<b>本类自己</b>的行为，不因这条而改变。
 */
class DimensionsCommand {

    static ArgumentBuilder<class_2168, ?> register() {
        return class_2170.method_9247("dimensions")
                .requires(source -> source.method_9259(0))
                .executes(ctx -> {
                    ctx.getSource().method_9226(
                            () -> class_2561.method_43471("commands.forge.dimensions.list"), true);
                    class_2378<class_2874> registry =
                            ctx.getSource().method_30497().method_30530(class_7924.field_41241);
                    Map<class_2960, List<class_2960>> dims = new HashMap<>();
                    for (class_3218 level : ctx.getSource().method_9211().method_3738()) {
                        dims.computeIfAbsent(registry.method_10221(level.method_8597()), key -> new ArrayList<>())
                                .add(level.method_27983().method_29177());
                    }
                    dims.keySet().stream().sorted().forEach(key -> ctx.getSource().method_9226(
                            () -> class_2561.method_43470(String.valueOf(key) + ": " + dims.get(key).stream()
                                    .map(class_2960::toString)
                                    .sorted()
                                    .collect(Collectors.joining(", "))), false));
                    return 0;
                });
    }
}
