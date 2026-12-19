package net.minecraftforge.server.command;

import dev.unimute.failure.Refusals;
import com.mojang.brigadier.CommandDispatcher;
import net.minecraft.class_2168;
import net.minecraft.class_2170;

/**
 * {@code /forge} 这一层（对标 Forge 1.20.1 / 47.4.x 的
 * {@code net.minecraftforge.server.command.ForgeCommand}）。
 *
 * <p>upstream: {@code forge-1.20.1-47.4.28-universal.jar}，
 * {@code javap -p -c -s '…ForgeCommand'} 逐条对照。上游的注册点**就是这个构造函数**：
 * 它在 {@code net.minecraft.commands.Commands} 的构造里被 new 一次，把 {@code /forge} 挂到原版分发器上。
 *
 * <p><b>我们这边的唯一入口</b>：{@link net.minecraftforge.event.ForgeEventFactory#onCommandRegister}——
 * 那是 Forge 自己的「命令正在注册」钩子（模组在 {@code RegisterCommandsEvent} 里注册自己的命令）。
 * 本类在那条钩子上被 new 一次，于是「模组的命令」与「我们的 /forge」走同一个入口，不新开第二条。
 *
 * <p><b>重复注册显式失败</b>：上游没有这层判断（Brigadier 对同名 {@code literal} 会静默合并子节点），
 * 而合并的后果是「先到者胜」——两个注册者各自以为自己的子命令在树上，冲突不可见。这里在挂之前先看根上
 * 有没有 {@code forge}，有就抛 {@code FORGE_COMMAND_ALREADY_REGISTERED} 并点名，绝不静默合并。
 *
 * <p><b>实现范围</b>：七个子命令全部是我们自己实现的那一份（{@code tps} / {@code track} / {@code entity} /
 * {@code generate} / {@code dimensions} / {@code mods} / {@code tags}），顺序照上游。
 *
 * <p><b>与模组的优先级</b>：本类属于<b>兜底实现</b>——模组若自带同名类，以模组的为准（一个名字一个定义者）。
 */
public class ForgeCommand {

    /** 重复注册 `/forge` 根节点时的失败码（写进异常消息，供日志与用例同时认）。 */
    public static final String ALREADY_REGISTERED = Refusals.FORGE_COMMAND_ALREADY_REGISTERED;

    public ForgeCommand(CommandDispatcher<class_2168> dispatcher) {
        install(dispatcher);
    }

    /**
     * 把 {@code /forge} 及其七个子命令挂到给定分发器上；同一个分发器上只允许挂一次。
     *
     * <p>为什么单独留一个静态入口：构造函数是上游的形态（要给模组与别处的 {@code new ForgeCommand(...)} 用），
     * 而「唯一注册入口」需要一个不依赖实例的调用点，两者是同一份实现的两个句柄，不是两份实现。
     */
    public static void install(CommandDispatcher<class_2168> dispatcher) {
        if (dispatcher.getRoot().getChild("forge") != null) {
            throw new IllegalStateException(ALREADY_REGISTERED
                    + ": 分发器的根上已经有 forge 节点——再挂一次会让先到的那个赢，两个注册者都以为自己的子命令在树上。"
                    + "同名命令不许静默合并；要么只让一方注册，要么由玩家在两个实现之间选一个");
        }
        dispatcher.register(class_2170.method_9247("forge")
                .then(TPSCommand.register())
                .then(TrackCommand.register())
                .then(EntityCommand.register())
                .then(GenerateCommand.register())
                .then(DimensionsCommand.register())
                .then(ModListCommand.register())
                .then(TagsCommand.register()));
    }
}
