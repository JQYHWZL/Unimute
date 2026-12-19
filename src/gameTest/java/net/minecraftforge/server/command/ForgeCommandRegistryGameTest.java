package net.minecraftforge.server.command;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

import com.mojang.brigadier.CommandDispatcher;
import com.mojang.brigadier.ParseResults;
import com.mojang.brigadier.exceptions.CommandSyntaxException;
import com.mojang.brigadier.tree.CommandNode;
import java.util.ArrayList;
import java.util.List;
import java.util.Set;
import java.util.TreeSet;
import net.minecraft.class_2168;
import net.minecraftforge.server.timings.TimeTracker;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.Test;

/**
 * {@code /forge} 的**注册点**：七个子命令进同一棵注册树、派发真的走那棵树、参数形状与上游一致、重复注册显式失败。
 *
 * <p>为什么要四条而不是一条「能解析」：{@code register()} 各自的返回值看着都对，但只有当它们被**同一个入口**
 * 挂到分发器上之后，「注册表里有 ⨯ 派发路径命中 ⨯ 参数形状」才是三条互相独立的判据——
 * 少了第二条就分不清「注册了但派发不到」与「注册了也派发得通」。
 *
 * <p><b>实机未验（UNVERIFIED）</b>：本文件断言的是「分发器这一层」，不是「游戏里敲 {@code /forge} 有反应」。
 * 后者要求原版 {@code Commands} 的构造里调到 {@code ForgeEventFactory#onCommandRegister}（我们的注入接缝，
 * 属 L4/L5 的路径），本次没有起沙箱，也没有在真服务端上验过。
 */
class ForgeCommandRegistryGameTest {

    private static final Set<String> UPSTREAM_CHILDREN =
            Set.of("tps", "track", "entity", "generate", "dimensions", "mods", "tags");

    private static Set<String> childNames(CommandNode<class_2168> node) {
        Set<String> names = new TreeSet<>();
        for (CommandNode<class_2168> child : node.getChildren()) {
            names.add(child.getName());
        }
        return names;
    }

    @AfterEach
    void resetTrackers() {
        TimeTracker.BLOCK_ENTITY_UPDATE.reset();
        TimeTracker.ENTITY_UPDATE.reset();
    }

    @Test
    void installPutsEveryImplementedChildOnOneTree() {
        CommandDispatcher<class_2168> dispatcher = new CommandDispatcher<>();
        ForgeCommand.install(dispatcher);

        CommandNode<class_2168> forge = dispatcher.getRoot().getChild("forge");
        assertNotNull(forge, "安装之后根上应当有 forge 节点");
        assertEquals(UPSTREAM_CHILDREN, childNames(forge), "七个子命令一个不多一个不少，名字照上游");
        assertTrue(forge.getRequirement().test(RecordingCommandSource.withPermission(0).stack()),
                "forge 本体上游不带 requires——拦权限是各子命令自己的事");
    }

    @Test
    void dispatchReachesTheLeafThroughTheInstalledTree() throws CommandSyntaxException {
        CommandDispatcher<class_2168> dispatcher = new CommandDispatcher<>();
        ForgeCommand.install(dispatcher);

        RecordingCommandSource source = RecordingCommandSource.withPermission(2);
        assertEquals(0, dispatcher.execute("forge track te", source.stack()),
                "派发要一路走到叶子（track te 的执行体返回 0）");
        assertTrue(source.sawKey("commands.forge.tracking.no_data"),
                "叶子执行体真的跑了：它发了 no_data。实际收到：" + source.texts());
    }

    @Test
    void argumentShapeMatchesUpstream() {
        CommandDispatcher<class_2168> dispatcher = new CommandDispatcher<>();
        ForgeCommand.install(dispatcher);

        ParseResults<class_2168> track = dispatcher.parse("forge track start te 5",
                RecordingCommandSource.withPermission(2).stack());
        assertTrue(track.getExceptions().isEmpty(), "解析失败：" + track.getExceptions());
        List<String> trackPath = new ArrayList<>();
        track.getContext().getNodes().forEach(node -> trackPath.add(node.getNode().getName()));
        assertEquals(List.of("forge", "track", "start", "te", "duration"), trackPath);

        ParseResults<class_2168> tps = dispatcher.parse("forge tps dim minecraft:overworld",
                RecordingCommandSource.withPermission(0).stack());
        assertTrue(tps.getExceptions().isEmpty(), "解析失败：" + tps.getExceptions());
        List<String> tpsPath = new ArrayList<>();
        tps.getContext().getNodes().forEach(node -> tpsPath.add(node.getNode().getName()));
        assertEquals(List.of("forge", "tps", "dim"), tpsPath, "tps 的维度参数节点必须叫 dim");

        CommandNode<class_2168> mods = dispatcher.getRoot().getChild("forge").getChild("mods");
        assertNotNull(mods, "mods 子命令缺失");
        assertNull(mods.getChild("page"), "上游 mods 没有子节点；多一个就是形状不一致");
    }

    @Test
    void registeringTheSameRootTwiceFailsLoudly() {
        CommandDispatcher<class_2168> dispatcher = new CommandDispatcher<>();
        ForgeCommand.install(dispatcher);

        IllegalStateException failure = assertThrows(IllegalStateException.class,
                () -> ForgeCommand.install(dispatcher),
                "同一个分发器上重复注册 /forge 必须显式失败——静默合并就是「先到者胜」");
        assertTrue(failure.getMessage().contains(ForgeCommand.ALREADY_REGISTERED),
                "失败消息要带码：" + failure.getMessage());
    }
}
