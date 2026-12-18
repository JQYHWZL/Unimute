package net.minecraftforge.server.command;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

import com.mojang.brigadier.CommandDispatcher;
import com.mojang.brigadier.ParseResults;
import com.mojang.brigadier.exceptions.CommandSyntaxException;
import com.mojang.brigadier.tree.CommandNode;
import dev.unimute.gametest.BootstrappedGameTest;
import java.util.ArrayList;
import java.util.List;
import java.util.Set;
import java.util.TreeSet;
import net.minecraft.class_2168;
import net.minecraft.class_2170;
import net.minecraftforge.server.timings.TimeTracker;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.Test;

/**
 * 判据 1：{@code TrackCommand} 能被命令分发器按名字找到，且权限要求与上游一致。
 *
 * <p>为什么要一个真 {@link CommandDispatcher}：本类的形状是「{@code track} 下挂四个子命令、每个子命令各有自己的
 * {@code requires}」，而「树建对了没有」只有把 {@code register()} 的结果真的交给 Brigadier、再按名字走一遍才知道。
 * 直接看 {@code register()} 的返回值不对等于读源码——Brigadier 会把同名 {@code literal} 合成同一个节点
 * （上游 {@code start} 被挂了两遍就是靠这条才没有长出两个 {@code start}），这个合并只有真解析器才做。
 *
 * <p>为什么在 {@code src/gameTest}：{@link CommandDispatcher} 的参数型是 {@code class_2168}（原版类型），
 * {@code src/test} 的 classpath 按约定不带游戏 jar，那里连编译都过不去。
 *
 * <p>为什么要 bootstrap：{@code tps} 的 {@code dim} 参数是 {@code DimensionArgument}，它的
 * {@code <clinit>} 会牵到 {@code class_1937}（Level）与 {@code class_7924}（Registries）——没 bootstrap 时
 * 原版自己抛 {@code IllegalArgumentException: Not bootstrapped}，症状会指向本用例而不是环境。
 *
 * <p>权限这一栏照上游 47.4.28：{@code track} 本体**不带** {@code requires}（谁都能敲，具体子命令再卡），
 * {@code start} / {@code reset} 是 {@code hasPermission(2)}，{@code tps} 是 {@code hasPermission(0)}。
 * 1.20.1 用的是 Brigadier 的 {@code requires} 谓词——没有 1.12 时代的
 * {@code ICommand#getRequiredPermissionLevel()}，那个数值就是这里的谓词参数。
 */
class TrackCommandTreeGameTest extends BootstrappedGameTest {

    private static CommandDispatcher<class_2168> dispatcher() {
        CommandDispatcher<class_2168> dispatcher = new CommandDispatcher<>();
        // 上游这一层的父节点是 ForgeCommand 的 literal("forge")；本批只有 track/tps 两个子命令，
        // 所以在这里按同一形状挂上，等 TagsCommand 落地后由 ForgeCommand 承担这一层。
        dispatcher.register(class_2170.method_9247("forge")
                .then(TrackCommand.register())
                .then(TPSCommand.register()));
        return dispatcher;
    }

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
    void trackIsResolvableByNameUnderForge() {
        CommandNode<class_2168> forge = dispatcher().getRoot().getChild("forge");
        assertNotNull(forge, "forge 这一层没挂上，后面的解析都无从谈起");
        CommandNode<class_2168> track = forge.getChild("track");
        assertNotNull(track, "按名字 getChild(\"track\") 找不到——命令树里没有这个节点");
        assertEquals("track", track.getName());
        assertEquals(Set.of("start", "reset", "entity", "te"), childNames(track));
    }

    @Test
    void upstreamRegistersStartTwiceAndBrigadierMergesItIntoOneNode() {
        CommandNode<class_2168> track = dispatcher().getRoot().getChild("forge").getChild("track");
        long startNodes = track.getChildren().stream().filter(child -> "start".equals(child.getName())).count();
        assertEquals(1, startNodes, "上游把 StartTrackingCommand 挂了两次，Brigadier 应当合成一个 start 节点");
        assertEquals(Set.of("te", "entity"), childNames(track.getChild("start")));
        assertEquals(Set.of("te", "entity"), childNames(track.getChild("reset")));
    }

    @Test
    void resolveForgeTrackStartTeByParsing() {
        ParseResults<class_2168> parsed = dispatcher().parse("forge track start te 5",
                RecordingCommandSource.withPermission(2).stack());
        assertTrue(parsed.getExceptions().isEmpty(), "解析失败：" + parsed.getExceptions());
        List<String> path = new ArrayList<>();
        parsed.getContext().getNodes().forEach(node -> path.add(node.getNode().getName()));
        assertEquals(List.of("forge", "track", "start", "te", "duration"), path);
    }

    @Test
    void startAndResetRequirePermissionLevelTwo() {
        CommandNode<class_2168> track = dispatcher().getRoot().getChild("forge").getChild("track");
        assertTrue(track.getRequirement().test(RecordingCommandSource.withPermission(0).stack()),
                "track 本体上游不带 requires，任何权限都该进得来");
        assertFalse(track.getChild("start").getRequirement().test(RecordingCommandSource.withPermission(1).stack()));
        assertTrue(track.getChild("start").getRequirement().test(RecordingCommandSource.withPermission(2).stack()));
        assertFalse(track.getChild("reset").getRequirement().test(RecordingCommandSource.withPermission(1).stack()));
        assertTrue(track.getChild("reset").getRequirement().test(RecordingCommandSource.withPermission(2).stack()));
    }

    @Test
    void tpsIsResolvableAndRequiresNoPermission() {
        CommandNode<class_2168> tps = dispatcher().getRoot().getChild("forge").getChild("tps");
        assertNotNull(tps, "tps 节点没挂上");
        assertTrue(tps.getRequirement().test(RecordingCommandSource.withPermission(0).stack()),
                "上游 tps 是 hasPermission(0)，无权限也该进得来");
        assertNotNull(tps.getChild("dim"), "上游 tps 带一个 dim 参数节点");
    }

    @Test
    void executorRejectsSourceBelowPermissionLevel() {
        CommandDispatcher<class_2168> dispatcher = dispatcher();
        assertThrows(CommandSyntaxException.class,
                () -> dispatcher.execute("forge track start te 5",
                        RecordingCommandSource.withPermission(1).stack()),
                "权限只有 1 时不该能启动计时");
    }
}
