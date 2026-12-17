package net.minecraftforge.server.command;

import com.mojang.brigadier.builder.ArgumentBuilder;
import java.util.Locale;
import java.util.stream.Collectors;
import net.minecraft.class_2168;
import net.minecraft.class_2170;
import net.minecraft.class_2561;
import net.minecraftforge.forgespi.language.IModInfo;
import net.minecraftforge.forgespi.locating.IModFile;

/**
 * {@code /forge mods}（对标 Forge 1.20.1 / 47.4.x 的
 * {@code net.minecraftforge.server.command.ModListCommand}）。
 *
 * <p>upstream: {@code forge-1.20.1-47.4.28-universal.jar}，
 * {@code javap -p -c -s '…ModListCommand'} 逐条对照（dump 存
 * {@code ~/.capy/work/forge-shims/modlist.txt}）。
 *
 * <p><b>上游语义与实现范围</b>
 * <ul>
 *   <li>命令树照字节码：{@code literal("mods")} → {@code requires(hasPermission(0))} → {@code executes(...)}，无子节点。</li>
 *   <li>执行体照字节码：给发起人发一行 {@code commands.forge.mods.list}（{@code sendSuccess(…, false)}，字节码 {@code iconst_0}），
 *       参数只有一个——把每个模组文件的一行描述用 {@code Collectors.joining} 连起来。</li>
 *   <li>每行的格式串照常量池原文 {@code %s %s : %s (%s) - %d}，依次是：
 *       定位器名（空格换成下划线） / 文件名 / 文件里第一个模组 id / 该模组版本 / 文件内模组数；
 *       区域固定 {@code Locale.ROOT}。</li>
 *   <li>连接符照常量池原文是 {@code "\n?"}——分隔符与前缀都是它、后缀是空串（{@code joining("\n?", "\n?", "")}）。
 *       这个 {@code ?} 是上游字节里真有的字符，不是笔误：照抄才不会让输出与上游差一个字符。</li>
 *   <li>依赖的 {@code ModList#applyForEachModFile(Function)} 在本仓 {@code net.minecraftforge.fml.ModList} 上补齐
 *       （上游同签名，实现就是 {@code modFiles.stream().map(function)}）。</li>
 * </ul>
 *
 * <p><b>与模组的优先级</b>：本类属于<b>兜底实现</b>——模组若自带同名类，以模组的为准（一个名字一个定义者）；
 * 只有模组没有提供时，才落到本类。上面的实现范围描述的是<b>本类自己</b>的行为，不因这条而改变。
 */
class ModListCommand {

    private ModListCommand() {
    }

    static ArgumentBuilder<class_2168, ?> register() {
        return class_2170.method_9247("mods")
                .requires(source -> source.method_9259(0))
                .executes(ctx -> {
                    ctx.getSource().method_9226(() -> class_2561.method_43469(
                            "commands.forge.mods.list",
                            new Object[] {net.minecraftforge.fml.ModList.get()
                                    .applyForEachModFile(ModListCommand::describeFile)
                                    .collect(Collectors.joining("\n?", "\n?", ""))}), false);
                    return 0;
                });
    }

    private static String describeFile(IModFile file) {
        IModInfo first = file.getModInfos().get(0);
        return String.format(Locale.ROOT, "%s %s : %s (%s) - %d",
                file.getProvider().name().replace(' ', '_'),
                file.getFileName(),
                first.getModId(),
                first.getVersion(),
                file.getModInfos().size());
    }
}
