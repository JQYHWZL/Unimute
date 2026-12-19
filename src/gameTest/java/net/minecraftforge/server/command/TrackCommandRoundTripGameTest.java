package net.minecraftforge.server.command;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertSame;
import static org.junit.jupiter.api.Assertions.assertTrue;

import com.mojang.brigadier.CommandDispatcher;
import com.mojang.brigadier.exceptions.CommandSyntaxException;
import java.lang.reflect.Field;
import java.util.List;
import net.minecraft.class_2168;
import net.minecraft.class_2170;
import net.minecraftforge.server.timings.ForgeTimings;
import net.minecraftforge.server.timings.TimeTracker;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.Test;

/**
 * 判据 2：{@code track start} 这一侧真的能把一个计时器打开，并且「打开了就产出记录」。
 *
 * <p><b>为什么不需要 tick 循环</b>：上游把「什么时候开始/结束计时」交给调用方（Forge 在方块实体与实体的 tick
 * 钩子里调 {@code trackStart}/{@code trackEnd}），{@code /forge track} 只负责开关与看结果。所以这条往返用
 * {@link TimeTracker} 自己的两个入口当夹具就能走完：打开 → 记一笔 → 读回来，tick 循环不参与判断。
 *
 * <p><b>为什么读 {@code enabled} 那个私有字段</b>：上游这个类**没有 getter**，而「命令把开关拨开了」是判据本身。
 * 读不到就抛（不是跳过）：字段名一旦变了，这条用例要红，而不是安静地什么都不验。
 */
class TrackCommandRoundTripGameTest {

    private static CommandDispatcher<class_2168> dispatcher() {
        CommandDispatcher<class_2168> dispatcher = new CommandDispatcher<>();
        dispatcher.register(class_2170.method_9247("forge").then(TrackCommand.register()));
        return dispatcher;
    }

    private static Object privateField(Object owner, String name) {
        try {
            Field field = owner.getClass().getDeclaredField(name);
            field.setAccessible(true);
            return field.get(owner);
        } catch (ReflectiveOperationException e) {
            throw new AssertionError("TimeTracker 的 " + name + " 读不到：上游没有 getter，本用例读的就是命令动的那个开关", e);
        }
    }

    private static boolean isEnabled(TimeTracker<?> tracker) {
        return (Boolean) privateField(tracker, "enabled");
    }

    private static int trackingDuration(TimeTracker<?> tracker) {
        return (Integer) privateField(tracker, "trackingDuration");
    }

    @AfterEach
    void resetTrackers() {
        TimeTracker.BLOCK_ENTITY_UPDATE.reset();
        TimeTracker.ENTITY_UPDATE.reset();
    }

    @Test
    void startFromCommandTurnsOnTheBlockEntityTrackerAndSaysSo() throws CommandSyntaxException {
        RecordingCommandSource source = RecordingCommandSource.withPermission(2);
        assertEquals(0, dispatcher().execute("forge track start te 5", source.stack()));
        assertTrue(source.sawKey("commands.forge.tracking.be.enabled"),
                "启动成功后要发那一行，实际收到：" + source.texts());
        assertTrue(isEnabled(TimeTracker.BLOCK_ENTITY_UPDATE), "track start te 之后方块实体计时器没开");
        assertEquals(5, trackingDuration(TimeTracker.BLOCK_ENTITY_UPDATE));
        assertFalse(isEnabled(TimeTracker.ENTITY_UPDATE), "te 那一支不该顺手把 entity 的开关也打开");
    }

    @Test
    void resetFromCommandTurnsItOffAndSaysSo() throws CommandSyntaxException {
        RecordingCommandSource source = RecordingCommandSource.withPermission(2);
        dispatcher().execute("forge track start entity 7", source.stack());
        assertTrue(isEnabled(TimeTracker.ENTITY_UPDATE), "前一步没打开，后一步的断言就没有意义");

        RecordingCommandSource afterReset = RecordingCommandSource.withPermission(2);
        dispatcher().execute("forge track reset entity", afterReset.stack());
        assertTrue(afterReset.sawKey("commands.forge.tracking.entity.reset"),
                "reset 之后要发那一行，实际收到：" + afterReset.texts());
        assertFalse(isEnabled(TimeTracker.ENTITY_UPDATE), "reset 之后计时器还开着");
    }

    @Test
    void resultsCommandSaysNoDataWhenNothingWasTracked() throws CommandSyntaxException {
        RecordingCommandSource source = RecordingCommandSource.withPermission(2);
        dispatcher().execute("forge track te", source.stack());
        assertTrue(source.sawKey("commands.forge.tracking.no_data"),
                "一条记录都没有时上游发 no_data，实际收到：" + source.texts());
    }

    @Test
    void enabledTrackerProducesOneRecordPerTrackedObject() {
        TimeTracker<Object> tracker = new TimeTracker<>();
        Object tracked = new Object();
        tracker.enable(60);
        tracker.trackStart(tracked);
        tracker.trackEnd(tracked);

        List<ForgeTimings<Object>> data = tracker.getTimingData();
        assertEquals(1, data.size(), "一次 start/end 往返应当产出恰好一条统计");
        assertSame(tracked, data.get(0).getObject().get());
        assertTrue(data.get(0).getAverageTimings() >= 0.0D);
    }

    @Test
    void nothingIsRecordedBeforeEnable() {
        TimeTracker<Object> tracker = new TimeTracker<>();
        Object tracked = new Object();
        tracker.trackStart(tracked);
        tracker.trackEnd(tracked);
        assertEquals(0, tracker.getTimingData().size(), "没 enable 的计时器不该记任何东西");
    }

    @Test
    void durationWindowExpiryStopsRecording() {
        TimeTracker<Object> tracker = new TimeTracker<>();
        Object tracked = new Object();
        tracker.enable(0);
        tracker.trackStart(tracked);
        tracker.trackStart(tracked);
        tracker.trackEnd(tracked);
        assertFalse(isEnabled(tracker), "窗口 0 秒在第二次 trackStart 时就已经过去，上游这时把 enabled 关掉");
        assertEquals(0, tracker.getTimingData().size(), "关掉之后的 trackEnd 不该再记一笔");
    }

    @Test
    void resetClearsRecordsAndTurnsOff() {
        TimeTracker<Object> tracker = new TimeTracker<>();
        Object tracked = new Object();
        tracker.enable(60);
        tracker.trackStart(tracked);
        tracker.trackEnd(tracked);
        assertEquals(1, tracker.getTimingData().size());

        tracker.reset();
        assertEquals(0, tracker.getTimingData().size(), "reset 要清掉已有的统计");
        assertFalse(isEnabled(tracker), "reset 之后上游不再接受计时");

        tracker.trackStart(tracked);
        tracker.trackEnd(tracked);
        assertEquals(0, tracker.getTimingData().size(), "reset 之后没有 enable 就 trackStart/trackEnd，不该记任何东西");
    }

    @Test
    void repeatedStartRecordsOnceInsteadOfTwice() throws InterruptedException {
        TimeTracker<Object> oneRecord = new TimeTracker<>();
        Object first = new Object();
        oneRecord.enable(60);
        oneRecord.trackStart(first);
        Thread.sleep(25L);
        oneRecord.trackEnd(first);

        TimeTracker<Object> twoRecords = new TimeTracker<>();
        Object second = new Object();
        twoRecords.enable(60);
        twoRecords.trackStart(second);
        Thread.sleep(25L);
        twoRecords.trackEnd(second);
        twoRecords.trackStart(second);
        Thread.sleep(25L);
        twoRecords.trackEnd(second);

        TimeTracker<Object> restartedWhileRunning = new TimeTracker<>();
        Object third = new Object();
        restartedWhileRunning.enable(60);
        restartedWhileRunning.trackStart(third);
        Thread.sleep(25L);
        restartedWhileRunning.trackStart(third);
        Thread.sleep(25L);
        restartedWhileRunning.trackEnd(third);

        double single = oneRecord.getTimingData().get(0).getAverageTimings();
        double doubled = twoRecords.getTimingData().get(0).getAverageTimings();
        double restarted = restartedWhileRunning.getTimingData().get(0).getAverageTimings();

        assertEquals(1, restartedWhileRunning.getTimingData().size(), "同一个对象始终只有一个统计条目");
        assertTrue(single > 0.0D, "睡过 25 毫秒还量出 0，计时入口根本没在计时（实测 " + single + "）");
        assertTrue(doubled > single, "两次 start/end 应当记两笔，实测单笔 " + single + " / 两笔 " + doubled);
        assertTrue(restarted < doubled,
                "已在跑时再 trackStart 只重新计时、不额外记一笔（上游 trackStart 直接覆写 currentlyTracking 与 timing）；"
                        + "实测重复启动 " + restarted + " / 两笔 " + doubled);
    }
}
