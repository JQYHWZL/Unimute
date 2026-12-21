package dev.unimute.host;

import java.util.Collections;
import java.util.LinkedHashMap;
import java.util.Map;
import java.util.Optional;

/**
 * 游戏内事件的「锚点记录表」：每一条 Forge 游戏事件**挂在哪一个原版成员上**，以及**挂不上的那批缺什么**。
 *
 * <h2>为什么要有这张表</h2>
 *
 * <p>订阅扫描器对「我们派不了的事件」只打得出一句通用理由（{@code EVENT_UNMAPPED}：「两张投递表里都没有它」）。
 * 那句话对读者没有信息量：它分不清「这个事件上游是原版某个方法里发的，我们还没接」与「这个事件根本没有原版锚点，
 * 我们现在接不了」。前一种是排期问题，后一种是能力边界——混在一句话里，两种都会被读成「加载器懒」。
 *
 * <p>所以这张表做两件事：
 *
 * <ol>
 *   <li><b>可注入的那批</b>：{@link Kind#INJECTABLE} 的行给出原版类#成员与描述符，是 hook 的判据来源；
 *       一行能不能进这张表，判据是「{@code javap -p -s} 在那个类上点得出这个成员与描述符」。</li>
 *   <li><b>挂不上的那批</b>：{@link Kind#UNANCHORABLE} 的行必须写出**缺哪个锚点**与**为什么缺**
 *       （上游把这条事件埋在条件分支里 / 要用返回值替换原版的分支 / 要读原版私有字段）。
 *       这些行由 {@link #gapReason} 交给订阅扫描器，于是缺口行从「没承载」变成「缺 X，理由是 Y」。</li>
 * </ol>
 *
 * <p><b>这张表不许当补丁用</b>：往 {@link Kind#INJECTABLE} 加行不产生任何投递——投递点在
 * {@code host/builtin} 的钩子里，由 {@link DispatchSites} 逐行钉「证据在 / 调用在 / 方法在」。
 * 表里多一行而钩子没写，{@code GameEventAnchorLedgerTest} 会红。
 *
 * <p><b>锚点证据怎么来的（可复算）</b>：对 {@code forge-1.20.1-47.4.28-client.jar} 做两跳普查——
 * 一跳找「原版类里直接 {@code new 事件}」的点，二跳找「原版类调 {@code ForgeEventFactory}/{@code ForgeHooks}、
 * 投递发生在那个方法里」的点；成员与描述符再用 {@code javap -p -s} 在那个类的 intermediary 名上复核。
 */
public final class GameEventAnchors {

    /** 一条事件在原版侧的处境。 */
    public enum Kind {
        /** 原版某个成员上有一个可用落点，钩子写出来就能接（已接的见 {@link DispatchSites}）。 */
        INJECTABLE,
        /** 只能靠 tick 轮询近似：原版的触发埋在条件分支里，HEAD/RETURN 取不到那一刻。 */
        TICK_POLL,
        /** 确实挂不上：要用返回值替换原版分支，或要读原版私有状态。 */
        UNANCHORABLE
    }

    /**
     * 一条锚点事实。
     *
     * @param event       事件类的内部名（与缺口行里印的同一个键）
     * @param kind        处境
     * @param target      原版落点（{@code 类#成员}，intermediary）；挂不上时写「哪一类锚点缺」
     * @param reason      为什么是这个处境/为什么挂不上（人读的一句话，进缺口行）
     */
    public record Anchor(String event, Kind kind, String target, String reason) {
        public Anchor {
            if (event == null || !event.startsWith("net/minecraftforge/")) {
                throw new IllegalArgumentException("锚点台账只收 Forge 自有事件：" + event
                        + "（模组自有事件由发起方 post，不由加载器挂锚点）");
            }
            if (kind == null || target == null || target.isBlank() || reason == null || reason.isBlank()) {
                throw new IllegalArgumentException("锚点台账的每一行都必须写出处境、落点与理由：" + event);
            }
        }
    }

    private static final Map<String, Anchor> ROWS = build();

    private GameEventAnchors() {
    }

    /** 这条事件在我们台账里的处境；不在表里时为空（= 还没逐条裁定，不是「能接」）。 */
    public static Optional<Anchor> of(String eventInternalName) {
        return Optional.ofNullable(ROWS.get(eventInternalName));
    }

    /** 整张表（不可变，按事件名排序）。 */
    public static Map<String, Anchor> rows() {
        return ROWS;
    }

    /**
     * 挂不上/只能轮询的事件给一句「缺什么」，进 {@code EVENT_UNMAPPED} 的 detail。
     *
     * <p>可注入的事件**不走这里**：它们的订阅者会因为 {@link DispatchSites} 命中而根本不进缺口。
     * 若某个可注入事件仍然出现在缺口行里，说明钩子没装上——那种情况保持通用理由，别用这张表把它盖住。
     */
    public static Optional<String> gapReason(String eventInternalName) {
        return of(eventInternalName)
                .filter(anchor -> anchor.kind() != Kind.INJECTABLE)
                .map(anchor -> "锚点台账：" + anchor.kind() + " target=" + anchor.target()
                        + " —— " + anchor.reason());
    }

    private static Map<String, Anchor> build() {
        Map<String, Anchor> table = new LinkedHashMap<>();

        // ---------------------------------------------------------------- 可注入（已接，投递点见 DispatchSites）
        injectable(table, "net/minecraftforge/client/event/InputEvent$Key",
                "net/minecraft/class_309#method_1466(JIIII)V", "KeyboardHandler#keyPress 的 HEAD，每次按键都会经过");
        injectable(table, "net/minecraftforge/event/entity/EntityJoinLevelEvent",
                "net/minecraft/class_5579#method_31820(Lnet/minecraft/class_5568;Z)Z",
                "客户端与服务端的实体入世界都落在这个方法上");
        injectable(table, "net/minecraftforge/event/entity/player/ItemTooltipEvent",
                "net/minecraft/class_1799#method_7950(Lnet/minecraft/class_1657;Lnet/minecraft/class_1836;)Ljava/util/List;",
                "提示行在 RETURN 处可取到原版那张可变表");
        injectable(table, "net/minecraftforge/event/entity/living/LivingAttackEvent",
                "net/minecraft/class_1309#method_5643(Lnet/minecraft/class_1282;F)Z",
                "LivingEntity#hurt 的 HEAD，取消即这次攻击不结算");
        // 关卡卸载：Minecraft#setLevel 一进来就为旧关卡发 Unload（上游 47.4.28 同一位置）。
        // 配对的 LevelEvent$Load 落点在 ClientLevel 构造器 RETURN——构造器不是「成员方法」，
        // 本台账的可执行判据（getDeclaredMethod）点不到它，因此只在 DispatchSites 与 hook javadoc 里取证。
        injectable(table, "net/minecraftforge/event/level/LevelEvent$Unload",
                "net/minecraft/class_310#method_1481(Lnet/minecraft/class_638;)V",
                "Minecraft#setLevel 的 HEAD，此时 field_1687 仍是即将被替换的旧关卡"
                        + "；同族的 Minecraft#clearLevel(Screen)（method_18096）HEAD 也为旧关卡发一次——"
                        + "两处由 LevelUnloadHook 各注入一次，只接一处则「退出世界回标题」收不到 Unload");

        // ---------------------------------------------------------------- 只能 tick 轮询 / 挂不上
        // 这一档的行全部由锚点普查的读数生成（`docs/anchors/game-event-anchors.md` 有逐条出处），
        // 判据是「原版侧点得出/点不出那个成员」。**不许凭印象写**：两条凭印象写的行
        // （`PlayerEvent$HarvestCheck` 的 `class_1657#method_7258`、`LevelEvent$Unload` 的
        // `class_310#method_18031`）在 `javap` 上都是空的，已按「查不到 ≠ 不存在，但也不能当依据」删掉重来。
        return Collections.unmodifiableMap(table);
    }

    private static void injectable(Map<String, Anchor> table, String event, String target, String reason) {
        table.put(event, new Anchor(event, Kind.INJECTABLE, target, reason));
    }

    private static void tickPoll(Map<String, Anchor> table, String event, String target, String reason) {
        table.put(event, new Anchor(event, Kind.TICK_POLL, target, reason));
    }

    private static void unanchorable(Map<String, Anchor> table, String event, String target, String reason) {
        table.put(event, new Anchor(event, Kind.UNANCHORABLE, target, reason));
    }
}
