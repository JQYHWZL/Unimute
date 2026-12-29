/**
 * upstream: net.minecraftforge:forge:1.20.1-47.4.28 / 1.21.1-52.1.20（见 tools/shim-surface/upstream-src.manifest）
 */
package net.minecraftforge.common;

import net.minecraft.class_1268;
import net.minecraft.class_1269;
import net.minecraft.class_1282;
import net.minecraft.class_1297;
import net.minecraft.class_1309;
import net.minecraft.class_1657;
import net.minecraft.class_1799;
import net.minecraft.class_1890;
import net.minecraft.class_1937;
import net.minecraft.class_2338;
import net.minecraft.class_2350;
import net.minecraft.class_2680;
import net.minecraft.class_2846;
import net.minecraft.class_2960;
import net.minecraft.class_3965;
import net.minecraft.class_124;
import net.minecraft.class_1299;
import net.minecraft.class_1761;
import net.minecraft.class_1792;
import net.minecraft.class_1842;
import net.minecraft.class_2499;
import net.minecraft.class_2558;
import net.minecraft.class_2561;
import net.minecraft.class_5132;
import net.minecraft.class_5250;
import net.minecraft.class_5251;
import net.minecraft.class_5321;
import net.minecraftforge.event.entity.living.LivingChangeTargetEvent;
import net.minecraftforge.event.entity.living.LivingAttackEvent;
import net.minecraftforge.event.entity.living.LivingDamageEvent;
import net.minecraftforge.event.entity.living.LivingDeathEvent;
import net.minecraftforge.event.entity.living.LivingEvent;
import net.minecraftforge.event.entity.living.LivingFallEvent;
import net.minecraftforge.event.entity.living.LivingHurtEvent;
import net.minecraftforge.event.entity.living.LivingKnockBackEvent;
import net.minecraftforge.event.entity.living.LivingUseTotemEvent;
import net.minecraftforge.event.entity.living.LootingLevelEvent;
import net.minecraftforge.event.entity.player.CriticalHitEvent;
import net.minecraftforge.event.ForgeEventFactory;
import net.minecraftforge.event.entity.player.PlayerInteractEvent;
import net.minecraftforge.event.level.BlockEvent;
import net.minecraftforge.eventbus.api.Event;

/**
 * Forge 给原版各处留的钩子入口（对标 {@code net.minecraftforge:forge:1.20.1-47.4.28} 里同名类）。
 *
 * <p><b>这一版声明了接得上的成员</b>（合成/抢夺/命名空间三个 + 战斗族十条 + 交互与作物族六条），其余**故意不声明**——理由写在下面那张接缝表里。原则仍是那条：
 * 缺一个方法会在模组链接期**响亮**失败；写一个假实现是**静默**错（燃烧时间全变 0、骨粉判定全放行），后者贵得多。
 *
 * <p><b>已实现</b>：
 * <ul>
 *   <li>{@link #setCraftingPlayer(class_1657)}：上游就是一个静态字段的写入，用于在工作台合成时把
 *       「谁在合成」传给配方判定（{@code CraftingHelper} 那一侧读它）。字段不跨线程共享的话语义会变，
 *       所以这里与上游一样用普通静态字段。</li>
 *   <li>{@link #getLootingLevel(class_1297, class_1297, class_1282)}：上游语义 = 「先取击杀者的抢夺附魔等级，
 *       再让 {@code LootingLevelEvent} 覆盖它，最后返回事件里的值」。三句都照抄；
 *       击杀者不是生物时不取附魔（{@code looting} 保持 0），目标不是生物时不发事件。</li>
 *   <li>{@link #prefixNamespace(class_2960)}：上游两分支照抄——命名空间等于 {@code forge} 时只给路径，
 *       否则 {@code 命名空间:路径}。由补丁面搬到原版类上的 {@code TagsProvider} 六参构造器体消费。</li>
 *   <li><b>战斗族十条</b>（{@code onLivingAttack}、{@code onPlayerAttack}、{@code onLivingHurt}、
 *       {@code onLivingDamage}、{@code onLivingDeath}、{@code onLivingFall}、{@code onLivingKnockBack}、
 *       {@code onLivingUseTotem}、{@code onLivingTick}、{@code getCriticalHit}）：逐条按
 *       {@code javap -p -c} 的 47.4.28 字节码移植，语义见各自 javadoc。它们**只负责发事件与把结果折回调用方**；
 *       vanilla 调用点（谁在什么时候调它）属于补丁面，不在这里。</li>
 *   <li>{@link #isCorrectToolForDrops(class_2680, class_1657)}：上游 47.4.28 字节码只有两分支——
 *       不需要正确工具时问 {@code ForgeEventFactory.doPlayerHarvestCheck(player, state, true)}（{@code HarvestCheck} 事件由此派发），
 *       需要时直接返回 {@code player.hasCorrectToolForDrops(state)}，<b>不发事件</b>。这条判据只此一份：
 *       {@code IForgeBlock#canHarvestBlock}（模组可达的那条）与 {@code BlockEvent.BreakEvent} 的经验值计算都转调这里。</li>
 *   <li><b>交互与作物族六条</b>（{@code onRightClickBlock}、{@code onLeftClickBlock} 两个重载、{@code onInteractEntity}、
 *       {@code onCropsGrowPre}、{@code onCropsGrowPost}）：同上按字节码移植；左键三参重载固定传
 *       {@code ServerboundPlayerActionPacket.Action.START_DESTROY_BLOCK}，与上游一致。</li>
 * </ul>
 *
 * <p><b>未声明（等接缝）</b>，括号是语料引用类数：
 * <table border="1">
 *   <caption>ForgeHooks 的接缝依赖</caption>
 *   <tr><th>成员</th><th>缺什么</th><th>归谁</th></tr>
 *   <tr><td>{@code getBurnTime}(7)</td><td>{@code ItemStack#getBurnTime} 是 Forge 给原版加的方法，
 *       我们的编译/运行视图里没有（{@code class_1799} 无 burn 相关成员）</td><td>投影债，L3/L5 协商</td></tr>
 *   <tr><td>{@code canContinueUsing}(1)</td><td>体只有一句 {@code item.canContinueUsing(a, b)}，
 *       而这个方法挂在 {@code IForgeItem} 上、要求原版 {@code class_1792} 实现该接口；接口归 UNIM-118，
 *       原版类那侧要补丁面（把 {@code Item implements IForgeItem} 落到 {@code class_1792}）</td>
 *       <td>补丁面 / UNIM-118</td></tr>
 *   <tr><td>{@code onBlockBreakEvent}(1)</td><td>体里串了 {@code Item#canAttackBlock}、
 *       {@code ItemStack#canDestroySpecial}、{@code GameType} 三档与 {@code BreakEvent} 短路，
 *       全都要原版类的 Forge 补丁成员</td><td>补丁面 / L5</td></tr>
 *   <tr><td>{@code isLivingOnLadder}(1)</td><td>体读 {@code BlockState} 的 Forge 补丁成员与
 *       {@code LivingEntity} 的姿态判定，两者都要补丁视图</td><td>投影债</td></tr>
 *   <tr><td>{@code loadLootTable}(1)</td><td>要数据包战利品表反序列化链（{@code LootTable} 的
 *       Forge 补丁构造与 {@code LootTableContext} 栈）</td><td>L5 数据链</td></tr>
 * </table>
 *
 * <p>这些成员一旦接缝到位就补上，补的时候语义仍以 `javap -p -c` 为准，不按印象。
 *
 * <p><b>与模组的优先级</b>：本类属于<b>兜底实现</b>——模组若自带同名类，以模组的为准（一个名字一个定义者）；
 * 只有模组没有提供时，才落到本类。上面的实现范围描述的是<b>本类自己</b>的行为，不因这条而改变。
 */
public class ForgeHooks {

    /** 正在合成的玩家（{@code CraftingHelper} 一侧读它；上游是普通静态字段）。 */
    private static class_1657 craftingPlayer;

    /** 设置「正在合成的人」。上游同形，无返回值。 */
    public static void setCraftingPlayer(class_1657 player) {
        craftingPlayer = player;
    }

    /** 正在合成的玩家；没设过给 {@code null}。 */
    public static class_1657 getCraftingPlayer() {
        return craftingPlayer;
    }

    /**
     * 抢夺等级：击杀者的附魔等级，允许 {@link LootingLevelEvent} 覆盖。
     *
     * @param target 被打死的实体（不是生物时不发事件）
     * @param killer 击杀者（不是生物时按 0 计）
     * @param cause  伤害来源（事件里原样带出去）
     */
    public static int getLootingLevel(class_1297 target, class_1297 killer, class_1282 cause) {
        int looting = 0;
        if (killer instanceof class_1309 livingKiller) {
            looting = class_1890.method_8226(livingKiller);
        }
        if (target instanceof class_1309 livingTarget) {
            LootingLevelEvent event = new LootingLevelEvent(livingTarget, cause, looting);
            MinecraftForge.EVENT_BUS.post(event);
            looting = event.getLootingLevel();
        }
        return looting;
    }

    /**
     * 把资源位置写成「带命名空间的路径串」：命名空间是 {@code forge} 时只给路径，否则给 {@code 命名空间:路径}。
     *
     * <p>上游语义（47.4.28 universal jar 反汇编，`ForgeHooks.class#prefixNamespace`）：
     * {@code if (location.getNamespace().equals("forge")) return location.getPath(); else return location.getNamespace() + ":" + location.getPath();}
     * ——比较写的是常量的 {@code equals}，两个分支取的是同一个对象的两种串，没有别的分支。
     *
     * <p>命名空间与路径从 {@code toString()} 里拆，不调 {@code getNamespace()}/{@code getPath()} 被映射后的名字——
     * {@code toString()} 不依赖被映射的访问器名，在 official / intermediary / yarn 三种视图下都成立。
     * {@code toString()} 对 {@code minecraft} 省略前缀，所以缺省分支补回 {@code minecraft:}，与原判据逐字等价。
     *
     * <p><b>谁消费它</b>：补丁面把 Forge 的 {@code TagsProvider} 六参构造器搬到原版类上，那条体在尾部用它
     * 拼 {@code existingFileHelper} 的元素资源前缀。仓内暂无人直接调——
     * 它和本类其它成员一样，由模组字节码与补丁体消费，不是「定义了没人看」。
     */
    public static String prefixNamespace(class_2960 location) {
        String text = location.toString();
        int colon = text.indexOf(':');
        if (colon < 0) {
            return "minecraft:" + text;
        }
        String namespace = text.substring(0, colon);
        if (namespace.equals("forge")) {
            return text.substring(colon + 1);
        }
        return text;
    }

    /**
     * 生物受伤前的攻击钩子：非玩家生物会发 {@link LivingAttackEvent}。
     *
     * <p>上游语义：玩家走 {@link #onPlayerAttack} 那条（多一条「玩家攻击」的入口），所以这里是
     * {@code if (entity instanceof Player) return true;}，其余情况取「事件没被取消」。
     */
    public static boolean onLivingAttack(class_1309 entity, class_1282 source, float amount) {
        if (entity instanceof class_1657) {
            return true;
        }
        return !MinecraftForge.EVENT_BUS.post(new LivingAttackEvent(entity, source, amount));
    }

    /**
     * 玩家攻击钩子：无条件发 {@link LivingAttackEvent}，返回「事件没被取消」。
     */
    public static boolean onPlayerAttack(class_1309 entity, class_1282 source, float amount) {
        return !MinecraftForge.EVENT_BUS.post(new LivingAttackEvent(entity, source, amount));
    }

    /**
     * 伤害结算钩子：事件取消时返回 {@code 0}（这次伤害归零），否则返回事件里的量。
     */
    public static float onLivingHurt(class_1309 entity, class_1282 source, float amount) {
        LivingHurtEvent event = new LivingHurtEvent(entity, source, amount);
        return MinecraftForge.EVENT_BUS.post(event) ? 0.0F : event.getAmount();
    }

    /**
     * 伤害落地后的钩子：语义与 {@link #onLivingHurt} 同形，事件类型是 {@link LivingDamageEvent}。
     */
    public static float onLivingDamage(class_1309 entity, class_1282 source, float amount) {
        LivingDamageEvent event = new LivingDamageEvent(entity, source, amount);
        return MinecraftForge.EVENT_BUS.post(event) ? 0.0F : event.getAmount();
    }

    /**
     * 死亡钩子：返回「事件被取消」，取消即拦下这次死亡。
     */
    public static boolean onLivingDeath(class_1309 entity, class_1282 source) {
        return MinecraftForge.EVENT_BUS.post(new LivingDeathEvent(entity, source));
    }

    /**
     * 摔落钩子：返回 {@code {距离, 伤害倍率}}；事件被取消时返回 {@code null}（上游就是这么表达「不要摔落伤害了」，
     * 调用方按 null 判短路）。这个 {@code null} 不是静默降级，是上游与补丁体之间的约定值。
     */
    public static float[] onLivingFall(class_1309 entity, float distance, float damageMultiplier) {
        LivingFallEvent event = new LivingFallEvent(entity, distance, damageMultiplier);
        if (MinecraftForge.EVENT_BUS.post(event)) {
            return null;
        }
        return new float[] {event.getDistance(), event.getDamageMultiplier()};
    }

    /**
     * 击退钩子：发事件并**始终返回事件对象**——击退不取消，只允许改强度与方向。
     */
    public static LivingKnockBackEvent onLivingKnockBack(class_1309 entity, float strength, double ratioX, double ratioZ) {
        LivingKnockBackEvent event = new LivingKnockBackEvent(entity, strength, ratioX, ratioZ);
        MinecraftForge.EVENT_BUS.post(event);
        return event;
    }

    /**
     * 不死图腾钩子：返回「事件没被取消」，取消即不消耗图腾。
     */
    public static boolean onLivingUseTotem(class_1309 entity, class_1282 source, class_1799 totem, class_1268 hand) {
        return !MinecraftForge.EVENT_BUS.post(new LivingUseTotemEvent(entity, source, totem, hand));
    }

    /**
     * 生物每 tick 钩子：返回「事件被取消」，取消即这次 tick 内容跳过。
     */
    public static boolean onLivingTick(class_1309 entity) {
        return MinecraftForge.EVENT_BUS.post(new LivingEvent.LivingTickEvent(entity));
    }

    /**
     * 暴击钩子：上游判据是
     * {@code result == ALLOW || (vanillaCritical && result == DEFAULT)} 才返回事件对象，否则 {@code null}
     * ——也就是「显式允许时给事件」「原版本来就暴击、实体也没否决时给事件」，其余（含 {@code DENY}）返回 {@code null}
     * 让调用方按「不是暴击」走。返回 {@code null} 是这条判据的三个结局之一，不是缺省值。
     */
    public static CriticalHitEvent getCriticalHit(class_1657 player, class_1297 target, boolean vanillaCritical, float damageModifier) {
        CriticalHitEvent event = new CriticalHitEvent(player, target, damageModifier, vanillaCritical);
        MinecraftForge.EVENT_BUS.post(event);
        if (event.getResult() == Event.Result.ALLOW
                || (vanillaCritical && event.getResult() == Event.Result.DEFAULT)) {
            return event;
        }
        return null;
    }

    /**
     * 右键方块钩子：发 {@link PlayerInteractEvent.RightClickBlock} 并**始终返回事件对象**——调用方按
     * {@code getUseBlock()}/{@code getUseItem()} 三态各自决定怎么继续，所以这里不折成布尔。
     */
    public static PlayerInteractEvent.RightClickBlock onRightClickBlock(class_1657 player, class_1268 hand,
            class_2338 pos, class_3965 hitVec) {
        PlayerInteractEvent.RightClickBlock event = new PlayerInteractEvent.RightClickBlock(player, hand, pos, hitVec);
        MinecraftForge.EVENT_BUS.post(event);
        return event;
    }

    /**
     * 左键方块钩子（三参形态）：上游是同一条的重载，动作固定为 {@code START_DESTROY_BLOCK}。
     */
    public static PlayerInteractEvent.LeftClickBlock onLeftClickBlock(class_1657 player, class_2338 pos,
            class_2350 face) {
        return onLeftClickBlock(player, pos, face, class_2846.class_2847.field_12968);
    }

    /**
     * 左键方块钩子：把网络包的动作折成事件里的 {@code Action} 之后发事件，并始终返回事件对象。
     */
    public static PlayerInteractEvent.LeftClickBlock onLeftClickBlock(class_1657 player, class_2338 pos,
            class_2350 face, class_2846.class_2847 action) {
        PlayerInteractEvent.LeftClickBlock event =
                new PlayerInteractEvent.LeftClickBlock(player, pos, face,
                        PlayerInteractEvent.LeftClickBlock.Action.convert(action));
        MinecraftForge.EVENT_BUS.post(event);
        return event;
    }

    /**
     * 右键实体钩子：事件被取消时返回调用方先前设进事件的「取消结果」（模组说这次交互算什么），
     * 否则返回 {@code null} 表示「没意见，继续原版流程」。{@code null} 是上游这条判据的合法结局之一。
     */
    public static class_1269 onInteractEntity(class_1657 player, class_1297 target, class_1268 hand) {
        PlayerInteractEvent.EntityInteract event = new PlayerInteractEvent.EntityInteract(player, hand, target);
        MinecraftForge.EVENT_BUS.post(event);
        return event.isCanceled() ? event.getCancellationResult() : null;
    }

    /**
     * 作物生长前钩子：上游判据是 {@code result == ALLOW || (result == DEFAULT && defaultValue)}。
     *
     * <p>{@code ALLOW} 只是「允许长」，真正的推进仍由原版随机刻决定；我们这条判据只回一个布尔，
     * 与上游同义。{@code DENY} 时返回 {@code false}，调用点据此取消这次随机刻。
     */
    public static boolean onCropsGrowPre(class_1937 level, class_2338 pos, class_2680 state, boolean defaultValue) {
        BlockEvent.CropGrowEvent.Pre event = new BlockEvent.CropGrowEvent.Pre(level, pos, state);
        MinecraftForge.EVENT_BUS.post(event);
        if (event.getResult() == Event.Result.ALLOW) {
            return true;
        }
        return event.getResult() == Event.Result.DEFAULT && defaultValue;
    }

    /**
     * 作物生长后通知：{@code originalState} 取调用方传进来的「生长前状态」，当前状态从世界里现读
     * ——上游字节码就是把 {@code level.getBlockState(pos)} 当第四个构造参数。
     */
    public static void onCropsGrowPost(class_1937 level, class_2338 pos, class_2680 state) {
        MinecraftForge.EVENT_BUS.post(
                new BlockEvent.CropGrowEvent.Post(level, pos, state, level.method_8320(pos)));
    }

    /**
     * 「玩家手上的工具能不能采下这个方块」——上游 {@code ForgeHooks.isCorrectToolForDrops}。
     *
     * <p><b>依据</b>：{@code forge-1.20.1-47.4.28-universal.jar} 的 {@code javap -p -c} 只有两条分支，
     * 顺序与返回值都照抄：{@code block.requiresCorrectToolForDrops()} 为假 → {@code doPlayerHarvestCheck(player, block, true)}；
     * 为真 → 直接 {@code player.hasCorrectToolForDrops(block)}（这一支<b>不</b>派发 {@code PlayerEvent.HarvestCheck}，
     * 上游就是如此；早先内联在 {@code BlockEvent.BreakEvent} 里的版本两支都派发，是偏差，已收到这里）。
     *
     * <p><b>为什么它必须在这里</b>：{@code IForgeBlock#canHarvestBlock} 与 {@code BlockEvent.BreakEvent} 的经验值计算
     * 都要问这一句，两处各写一份就是「同一判据两处实现」——本项目明令禁止的形态。
     */
    public static boolean isCorrectToolForDrops(class_2680 block, class_1657 player) {
        if (!block.method_29291()) {
            return ForgeEventFactory.doPlayerHarvestCheck(player, block, true);
        }
        return player.method_7305(block);
    }
    /** 上游：查询「默认创建者模组」。 */
    public static String getDefaultCreatorModId(class_1799 itemStack) {
        class_1792 item = itemStack.method_7909();
        class_2960 registryName = net.minecraftforge.registries.ForgeRegistries.ITEMS.getKey(item);
        String modId = registryName == null ? null : registryName.method_12836();
        if ("minecraft".equals(modId)) {
            if (item instanceof net.minecraft.class_1772) {
                class_2499 enchantmentsNbt = net.minecraft.class_1772.method_7806(itemStack);
                if (enchantmentsNbt.size() == 1) {
                    class_2960 id = class_2960.method_12829(enchantmentsNbt.method_10602(0).method_10558("id"));
                    if (id != null && net.minecraftforge.registries.ForgeRegistries.ENCHANTMENTS.containsKey(id)) {
                        return id.method_12836();
                    }
                }
            } else if (item instanceof net.minecraft.class_1812 || item instanceof net.minecraft.class_1833) {
                class_1842 potionType = net.minecraft.class_1844.method_8063(itemStack);
                class_2960 id = net.minecraftforge.registries.ForgeRegistries.POTIONS.getKey(potionType);
                if (id != null) {
                    return id.method_12836();
                }
            } else if (item instanceof net.minecraft.class_1826) {
                class_2960 id = net.minecraftforge.registries.ForgeRegistries.ENTITY_TYPES.getKey(
                        ((net.minecraft.class_1826) item).method_8015(null));
                if (id != null) {
                    return id.method_12836();
                }
            }
        }
        return modId;
    }

    /** 上游：掠夺等级查询事件（按给定 level 派发并取回结果）。 */
    public static int getLootingLevel(class_1309 target, class_1282 cause, int level) {
        LootingLevelEvent event = new LootingLevelEvent(target, cause, level);
        MinecraftForge.EVENT_BUS.post(event);
        return event.getLootingLevel();
    }

    /** 上游：原版生物换目标时派发的事件。 */
    public static LivingChangeTargetEvent onLivingChangeTarget(
            class_1309 entity, class_1309 originalTarget, LivingChangeTargetEvent.ILivingTargetType targetType) {
        LivingChangeTargetEvent event = new LivingChangeTargetEvent(entity, originalTarget, targetType);
        MinecraftForge.EVENT_BUS.post(event);
        return event;
    }

    /** 上游：客户端长按挖掘左键时派发的事件。 */
    public static PlayerInteractEvent.LeftClickBlock onClientMineHold(class_1657 player, class_2338 pos, class_2350 face) {
        PlayerInteractEvent.LeftClickBlock evt = new PlayerInteractEvent.LeftClickBlock(
                player, pos, face, PlayerInteractEvent.LeftClickBlock.Action.CLIENT_HOLD);
        MinecraftForge.EVENT_BUS.post(evt);
        return evt;
    }

    /** 上游：把文本里的 URL 变成可点击的蓝色下划线链接。 */
    public static class_2561 newChatWithLinks(String string, boolean allowMissingHeader) {
        class_5250 ichat = null;
        java.util.regex.Matcher matcher = URL_PATTERN.matcher(string);
        int lastEnd = 0;
        while (matcher.find()) {
            int start = matcher.start();
            int end = matcher.end();
            String part = string.substring(lastEnd, start);
            if (part.length() > 0) {
                if (ichat == null) {
                    ichat = class_2561.method_43470(part);
                } else {
                    ichat.method_27693(part);
                }
            }
            lastEnd = end;
            String url = string.substring(start, end);
            class_5250 link = class_2561.method_43470(url);
            boolean uriValid = true;
            try {
                if (new java.net.URI(url).getScheme() != null) {
                    // 已有 scheme，直接做成链接
                } else if (!allowMissingHeader) {
                    if (ichat == null) {
                        ichat = class_2561.method_43470(url);
                    } else {
                        ichat.method_27693(url);
                    }
                    continue;
                } else {
                    url = "http://" + url;
                }
            } catch (java.net.URISyntaxException e) {
                if (ichat == null) {
                    ichat = class_2561.method_43470(url);
                } else {
                    ichat.method_27693(url);
                }
                uriValid = false;
            }
            if (!uriValid) {
                continue;
            }
            class_2558 click = new class_2558(class_2558.class_2559.field_11749, url);
            link.method_10862(link.method_10866().method_10958(click).method_30938(true)
                    .method_27703(class_5251.method_27718(class_124.field_1078)));
            if (ichat == null) {
                ichat = class_2561.method_43470("");
            }
            ichat.method_10852(link);
        }
        String end = string.substring(lastEnd);
        if (ichat == null) {
            ichat = class_2561.method_43470(end);
        } else if (end.length() > 0) {
            ichat.method_10852(class_2561.method_43470(string.substring(lastEnd)));
        }
        return ichat;
    }

    private static final java.util.regex.Pattern URL_PATTERN = java.util.regex.Pattern.compile(
            "((?:[a-z0-9]{2,}:\\/\\/)?(?:(?:[0-9]{1,3}\\.){3}[0-9]{1,3}|(?:[-\\w_]{1,}\\.[a-z]{2,}?))"
                    + "(?::[0-9]{1,5})?.*?(?=[!\"\\u00a7 \\n]|$))", 2);

    /** 原版燃料表（item → 燃烧 tick），由 {@link #updateBurns()} 重建。 */
    private static final java.util.Map<class_1792, Integer> VANILLA_BURNS = new java.util.HashMap<>();

    /** 实体默认属性（模组经 EntityAttributeCreationEvent 注册进来的那份）。 */
    private static final java.util.Map<class_1299<? extends class_1309>, class_5132> FORGE_ATTRIBUTES =
            new java.util.HashMap<>();

    /** 上游：重建原版燃料表（AbstractFurnaceBlockEntity.getFuel）。 */
    public static synchronized void updateBurns() {
        VANILLA_BURNS.clear();
        net.minecraft.class_2609.method_11196().forEach((item, burn) ->
                VANILLA_BURNS.put((class_1792) item, (Integer) burn));
    }

    /**
     * 上游：派发属性注册/修改事件并合并。本仓 {@code class_5132.class_5133} 没有 Forge 补的
     * {@code combine(AttributeSupplier)}，合并那一步做不了，按口径带码拒绝而不是丢掉默认属性表。
     */
    @Deprecated
    public static void modifyAttributes() {
        throw new UnsupportedOperationException(dev.unimute.host.HostFailure.SHIM_MEMBER_UNIMPLEMENTED
                + " ForgeHooks.modifyAttributes：class_5132.class_5133 缺 Forge 补成员 combine(AttributeSupplier)，"
                + "无法把修改事件合进默认属性表");
    }

    /** 上游：创造模式物品栏填充内容时派发 BuildCreativeModeTabContentsEvent。 */
    public static void onCreativeModeTabBuildContents(class_1761 tab, class_5321<class_1761> tabKey,
            class_1761.class_7914 originalGenerator, class_1761.class_8128 params, class_1761.class_7704 output) {
        net.minecraftforge.common.util.MutableHashedLinkedMap<class_1799, class_1761.class_7705> entries =
                new net.minecraftforge.common.util.MutableHashedLinkedMap<>(
                        net.minecraftforge.common.util.MutableHashedLinkedMap.BASIC,
                        (key, left, right) -> class_1761.class_7705.field_40191);
        originalGenerator.accept(params, (stack, vis) -> {
            if (stack.method_7947() != 1) {
                throw new IllegalArgumentException("The stack count must be 1");
            }
            entries.put(stack, vis);
        });
        net.minecraftforge.fml.ModLoader.get().postEvent(
                new net.minecraftforge.event.BuildCreativeModeTabContentsEvent(tab, tabKey, params, entries));
        for (java.util.Map.Entry<class_1799, class_1761.class_7705> entry : entries) {
            output.method_45417(entry.getKey(), entry.getValue());
        }
    }


    // region generated by tools/shim-gen from net.minecraftforge:forge:1.20.1-47.4.28:universal sha256=9a6e4341cb5fc92ac6efdea4a9bc7e83cdec75c0f996f9af376c58af7ea7bf97；不要手改，改请改生成器
    public static boolean canContinueUsing(net.minecraft.class_1799 a0, net.minecraft.class_1799 a1) {
        throw new UnsupportedOperationException(dev.unimute.host.HostFailure.SHIM_MEMBER_UNIMPLEMENTED + " 本成员由 shim-gen 生成、语义未实现 net.minecraftforge.common.ForgeHooks#canContinueUsing(Lnet/minecraft/world/item/ItemStack;Lnet/minecraft/world/item/ItemStack;)Z");
    }
    public static boolean canEntityDestroy(net.minecraft.class_1937 a0, net.minecraft.class_2338 a1, net.minecraft.class_1309 a2) {
        throw new UnsupportedOperationException(dev.unimute.host.HostFailure.SHIM_MEMBER_UNIMPLEMENTED + " 本成员由 shim-gen 生成、语义未实现 net.minecraftforge.common.ForgeHooks#canEntityDestroy(Lnet/minecraft/world/level/Level;Lnet/minecraft/core/BlockPos;Lnet/minecraft/world/entity/LivingEntity;)Z");
    }
    public static boolean canUseEntitySelectors(net.minecraft.class_2172 a0) {
        throw new UnsupportedOperationException(dev.unimute.host.HostFailure.SHIM_MEMBER_UNIMPLEMENTED + " 本成员由 shim-gen 生成、语义未实现 net.minecraftforge.common.ForgeHooks#canUseEntitySelectors(Lnet/minecraft/commands/SharedSuggestionProvider;)Z");
    }
    public static boolean checkStructureNamespace(java.lang.String a0) {
        throw new UnsupportedOperationException(dev.unimute.host.HostFailure.SHIM_MEMBER_UNIMPLEMENTED + " 本成员由 shim-gen 生成、语义未实现 net.minecraftforge.common.ForgeHooks#checkStructureNamespace(Ljava/lang/String;)Z");
    }
    public static void deserializeTagAdditions(java.util.List a0, com.google.gson.JsonObject a1, java.util.List a2) {
        throw new UnsupportedOperationException(dev.unimute.host.HostFailure.SHIM_MEMBER_UNIMPLEMENTED + " 本成员由 shim-gen 生成、语义未实现 net.minecraftforge.common.ForgeHooks#deserializeTagAdditions(Ljava/util/List;Lcom/google/gson/JsonObject;Ljava/util/List;)V");
    }
    public static void dropXpForBlock(net.minecraft.class_2680 a0, net.minecraft.class_3218 a1, net.minecraft.class_2338 a2, net.minecraft.class_1799 a3) {
        throw new UnsupportedOperationException(dev.unimute.host.HostFailure.SHIM_MEMBER_UNIMPLEMENTED + " 本成员由 shim-gen 生成、语义未实现 net.minecraftforge.common.ForgeHooks#dropXpForBlock(Lnet/minecraft/world/level/block/state/BlockState;Lnet/minecraft/server/level/ServerLevel;Lnet/minecraft/core/BlockPos;Lnet/minecraft/world/item/ItemStack;)V");
    }
    public static java.lang.String encodeLifecycle(com.mojang.serialization.Lifecycle a0) {
        throw new UnsupportedOperationException(dev.unimute.host.HostFailure.SHIM_MEMBER_UNIMPLEMENTED + " 本成员由 shim-gen 生成、语义未实现 net.minecraftforge.common.ForgeHooks#encodeLifecycle(Lcom/mojang/serialization/Lifecycle;)Ljava/lang/String;");
    }
    public static com.google.common.collect.Multimap getAttributeModifiers(net.minecraft.class_1799 a0, net.minecraft.class_1304 a1, com.google.common.collect.Multimap a2) {
        throw new UnsupportedOperationException(dev.unimute.host.HostFailure.SHIM_MEMBER_UNIMPLEMENTED + " 本成员由 shim-gen 生成、语义未实现 net.minecraftforge.common.ForgeHooks#getAttributeModifiers(Lnet/minecraft/world/item/ItemStack;Lnet/minecraft/world/entity/EquipmentSlot;Lcom/google/common/collect/Multimap;)Lcom/google/common/collect/Multimap;");
    }
    public static java.util.Map getAttributesView() {
        throw new UnsupportedOperationException(dev.unimute.host.HostFailure.SHIM_MEMBER_UNIMPLEMENTED + " 本成员由 shim-gen 生成、语义未实现 net.minecraftforge.common.ForgeHooks#getAttributesView()Ljava/util/Map;");
    }
    /**
     * 上游 47.4.28：空堆给 0；否则取原版燃料表（{@code AbstractFurnaceBlockEntity.getFuel}）里的 tick 数，
     * 再经 {@code ForgeEventFactory.getItemBurnTime}（{@code FurnaceFuelBurnTimeEvent}）。
     *
     * <p>少了上游 {@code ItemStack#getBurnTime(RecipeType)} 这个 Forge 补丁方法（模组可在
     * {@code IForgeItem} 上覆写它）：本视图里没有那个补丁，退到原版表；事件仍是唯一的覆写口。
     */
    public static int getBurnTime(net.minecraft.class_1799 stack, net.minecraft.class_3956 recipeType) {
        if (stack.method_7960()) {
            return 0;
        }
        if (VANILLA_BURNS.isEmpty()) {
            updateBurns();
        }
        int ret = VANILLA_BURNS.getOrDefault(stack.method_7909(), 0);
        return ForgeEventFactory.getItemBurnTime(stack, ret, recipeType);
    }
    public static net.minecraft.class_1799 getCraftingRemainingItem(net.minecraft.class_1799 a0) {
        throw new UnsupportedOperationException(dev.unimute.host.HostFailure.SHIM_MEMBER_UNIMPLEMENTED + " 本成员由 shim-gen 生成、语义未实现 net.minecraftforge.common.ForgeHooks#getCraftingRemainingItem(Lnet/minecraft/world/item/ItemStack;)Lnet/minecraft/world/item/ItemStack;");
    }
    public static double getEntityVisibilityMultiplier(net.minecraft.class_1309 a0, net.minecraft.class_1297 a1, double a2) {
        throw new UnsupportedOperationException(dev.unimute.host.HostFailure.SHIM_MEMBER_UNIMPLEMENTED + " 本成员由 shim-gen 生成、语义未实现 net.minecraftforge.common.ForgeHooks#getEntityVisibilityMultiplier(Lnet/minecraft/world/entity/LivingEntity;Lnet/minecraft/world/entity/Entity;D)D");
    }
    public static org.apache.commons.lang3.function.TriFunction getLootTableDeserializer(com.google.gson.Gson a0, java.lang.String a1) {
        throw new UnsupportedOperationException(dev.unimute.host.HostFailure.SHIM_MEMBER_UNIMPLEMENTED + " 本成员由 shim-gen 生成、语义未实现 net.minecraftforge.common.ForgeHooks#getLootTableDeserializer(Lcom/google/gson/Gson;Ljava/lang/String;)Lorg/apache/commons/lang3/function/TriFunction;");
    }
    public static java.util.List getModPacks() {
        throw new UnsupportedOperationException(dev.unimute.host.HostFailure.SHIM_MEMBER_UNIMPLEMENTED + " 本成员由 shim-gen 生成、语义未实现 net.minecraftforge.common.ForgeHooks#getModPacks()Ljava/util/List;");
    }
    public static java.util.List getModPacksWithVanilla() {
        throw new UnsupportedOperationException(dev.unimute.host.HostFailure.SHIM_MEMBER_UNIMPLEMENTED + " 本成员由 shim-gen 生成、语义未实现 net.minecraftforge.common.ForgeHooks#getModPacksWithVanilla()Ljava/util/List;");
    }
    public static net.minecraft.class_1799 getProjectile(net.minecraft.class_1309 a0, net.minecraft.class_1799 a1, net.minecraft.class_1799 a2) {
        throw new UnsupportedOperationException(dev.unimute.host.HostFailure.SHIM_MEMBER_UNIMPLEMENTED + " 本成员由 shim-gen 生成、语义未实现 net.minecraftforge.common.ForgeHooks#getProjectile(Lnet/minecraft/world/entity/LivingEntity;Lnet/minecraft/world/item/ItemStack;Lnet/minecraft/world/item/ItemStack;)Lnet/minecraft/world/item/ItemStack;");
    }
    public static net.minecraft.class_2941 getSerializer(int a0, net.minecraft.class_3513 a1) {
        throw new UnsupportedOperationException(dev.unimute.host.HostFailure.SHIM_MEMBER_UNIMPLEMENTED + " 本成员由 shim-gen 生成、语义未实现 net.minecraftforge.common.ForgeHooks#getSerializer(ILnet/minecraft/util/CrudeIncrementalIntIdentityHashBiMap;)Lnet/minecraft/network/syncher/EntityDataSerializer;");
    }
    public static int getSerializerId(net.minecraft.class_2941 a0, net.minecraft.class_3513 a1) {
        throw new UnsupportedOperationException(dev.unimute.host.HostFailure.SHIM_MEMBER_UNIMPLEMENTED + " 本成员由 shim-gen 生成、语义未实现 net.minecraftforge.common.ForgeHooks#getSerializerId(Lnet/minecraft/network/syncher/EntityDataSerializer;Lnet/minecraft/util/CrudeIncrementalIntIdentityHashBiMap;)I");
    }
    public static net.minecraft.class_7492 getServerChatSubmittedDecorator() {
        throw new UnsupportedOperationException(dev.unimute.host.HostFailure.SHIM_MEMBER_UNIMPLEMENTED + " 本成员由 shim-gen 生成、语义未实现 net.minecraftforge.common.ForgeHooks#getServerChatSubmittedDecorator()Lnet/minecraft/network/chat/ChatDecorator;");
    }
    public static net.minecraft.class_7046.class_7047 getStructureConversion(java.lang.String a0) {
        throw new UnsupportedOperationException(dev.unimute.host.HostFailure.SHIM_MEMBER_UNIMPLEMENTED + " 本成员由 shim-gen 生成、语义未实现 net.minecraftforge.common.ForgeHooks#getStructureConversion(Ljava/lang/String;)Lnet/minecraft/util/datafix/fixes/StructuresBecomeConfiguredFix$Conversion;");
    }
    public static net.minecraft.class_6862 getTagFromVanillaTier(net.minecraft.class_1834 a0) {
        throw new UnsupportedOperationException(dev.unimute.host.HostFailure.SHIM_MEMBER_UNIMPLEMENTED + " 本成员由 shim-gen 生成、语义未实现 net.minecraftforge.common.ForgeHooks#getTagFromVanillaTier(Lnet/minecraft/world/item/Tiers;)Lnet/minecraft/tags/TagKey;");
    }
    public static net.minecraftforge.fluids.FluidType getVanillaFluidType(net.minecraft.class_3611 fluid) {
        java.util.Optional<net.minecraftforge.fluids.FluidType> known =
                net.minecraftforge.fluids.FluidTypeRegistry.get(fluid);
        if (known.isPresent()) {
            return known.get();
        }
        net.minecraftforge.fluids.FluidType created = vanillaDefaultType(fluid);
        if (created != null) {
            net.minecraftforge.fluids.FluidTypeRegistry.register(created, fluid);
            return created;
        }
        throw new RuntimeException("Mod fluids must override getFluidType.");
    }

    private static net.minecraftforge.fluids.FluidType vanillaDefaultType(net.minecraft.class_3611 fluid) {
        if (fluid == net.minecraft.class_3612.field_15906) {
            return new net.minecraftforge.fluids.FluidType(net.minecraftforge.fluids.FluidType.Properties.create()
                    .descriptionId("block.minecraft.empty"));
        }
        if (fluid == net.minecraft.class_3612.field_15910 || fluid == net.minecraft.class_3612.field_15909) {
            return new net.minecraftforge.fluids.FluidType(net.minecraftforge.fluids.FluidType.Properties.create()
                    .descriptionId("block.minecraft.water"));
        }
        if (fluid == net.minecraft.class_3612.field_15908 || fluid == net.minecraft.class_3612.field_15907) {
            return new net.minecraftforge.fluids.FluidType(net.minecraftforge.fluids.FluidType.Properties.create()
                    .descriptionId("block.minecraft.lava").lightLevel(15).density(3000).viscosity(6000).temperature(1300));
        }
        return null;
    }
    public static boolean hasNoElements(net.minecraft.class_1856 a0) {
        throw new UnsupportedOperationException(dev.unimute.host.HostFailure.SHIM_MEMBER_UNIMPLEMENTED + " 本成员由 shim-gen 生成、语义未实现 net.minecraftforge.common.ForgeHooks#hasNoElements(Lnet/minecraft/world/item/crafting/Ingredient;)Z");
    }
    /**
     * 上游 47.4.28：旁观者不算在梯子上；配置 {@code fullBoundingBoxLadders} 关时只看给定位置，
     * 开时扫实体包围盒覆盖的每个方块。梯子的判据在 1.20.1 视图里用原版 {@code BlockTags.CLIMBABLE}
     * 标签（{@code BlockState#is(TagKey)}），上游那个 Forge 补丁的 {@code BlockState#isLadder} 这里没有。
     */
    public static java.util.Optional isLivingOnLadder(net.minecraft.class_2680 state, net.minecraft.class_1937 level,
            net.minecraft.class_2338 pos, net.minecraft.class_1309 entity) {
        if (entity instanceof net.minecraft.class_1657 && entity.method_7325()) {
            return java.util.Optional.empty();
        }
        if (!ForgeConfig.SERVER.fullBoundingBoxLadders.get()) {
            return state.method_26164(net.minecraft.class_3481.field_22414)
                    ? java.util.Optional.of(pos) : java.util.Optional.empty();
        }
        net.minecraft.class_238 bb = entity.method_5829();
        int minX = net.minecraft.class_3532.method_15357(bb.field_1323);
        int minY = net.minecraft.class_3532.method_15357(bb.field_1322);
        int minZ = net.minecraft.class_3532.method_15357(bb.field_1321);
        for (int y = minY; (double) y < bb.field_1325; y++) {
            for (int x = minX; (double) x < bb.field_1320; x++) {
                for (int z = minZ; (double) z < bb.field_1324; z++) {
                    net.minecraft.class_2338 tmp = new net.minecraft.class_2338(x, y, z);
                    if (level.method_8320(tmp).method_26164(net.minecraft.class_3481.field_22414)) {
                        return java.util.Optional.of(tmp);
                    }
                }
            }
        }
        return java.util.Optional.empty();
    }
    /** 反序列化期间压住的战利品表上下文栈（{@code LootTableContext} 被 {@code LootPool} 等读取）。 */
    private static final ThreadLocal<java.util.Deque<LootTableContext>> LOOT_CONTEXT =
            ThreadLocal.withInitial(java.util.ArrayDeque::new);

    /**
     * 上游 47.4.28：压上下文 → {@code gson.fromJson} → 弹出；非 custom 表过
     * {@code ForgeEventFactory.loadLootTable}（{@code LootTableLoadEvent}）。
     *
     * <p>上游还有 {@code ret.setLootTableId(name)} 与 {@code ret.freeze()} 两句 Forge 补丁方法，
     * 这两个成员在本视图的 {@code class_52} 上不存在，因此这里不做（表上下文仍由本方法维持）。
     */
    public static net.minecraft.class_52 loadLootTable(com.google.gson.Gson gson, net.minecraft.class_2960 name,
            com.google.gson.JsonElement data, boolean custom) {
        net.minecraft.class_52 ret;
        java.util.Deque<LootTableContext> que = LOOT_CONTEXT.get();
        try {
            que.push(new LootTableContext(name, custom));
            ret = gson.fromJson(data, net.minecraft.class_52.class);
        } catch (com.google.gson.JsonParseException e) {
            throw e;
        } finally {
            que.pop();
        }
        if (!custom) {
            ret = ForgeEventFactory.loadLootTable(name, ret);
        }
        return ret;
    }
    public static net.minecraft.class_1291 loadMobEffect(net.minecraft.class_2487 a0, java.lang.String a1, net.minecraft.class_1291 a2) {
        throw new UnsupportedOperationException(dev.unimute.host.HostFailure.SHIM_MEMBER_UNIMPLEMENTED + " 本成员由 shim-gen 生成、语义未实现 net.minecraftforge.common.ForgeHooks#loadMobEffect(Lnet/minecraft/nbt/CompoundTag;Ljava/lang/String;Lnet/minecraft/world/effect/MobEffect;)Lnet/minecraft/world/effect/MobEffect;");
    }
    public static java.util.List modifyLoot(java.util.List a0, net.minecraft.class_47 a1) {
        throw new UnsupportedOperationException(dev.unimute.host.HostFailure.SHIM_MEMBER_UNIMPLEMENTED + " 本成员由 shim-gen 生成、语义未实现 net.minecraftforge.common.ForgeHooks#modifyLoot(Ljava/util/List;Lnet/minecraft/world/level/storage/loot/LootContext;)Ljava/util/List;");
    }
    public static it.unimi.dsi.fastutil.objects.ObjectArrayList modifyLoot(net.minecraft.class_2960 a0, it.unimi.dsi.fastutil.objects.ObjectArrayList a1, net.minecraft.class_47 a2) {
        throw new UnsupportedOperationException(dev.unimute.host.HostFailure.SHIM_MEMBER_UNIMPLEMENTED + " 本成员由 shim-gen 生成、语义未实现 net.minecraftforge.common.ForgeHooks#modifyLoot(Lnet/minecraft/resources/ResourceLocation;Lit/unimi/dsi/fastutil/objects/ObjectArrayList;Lnet/minecraft/world/level/storage/loot/LootContext;)Lit/unimi/dsi/fastutil/objects/ObjectArrayList;");
    }
    public static net.minecraft.class_2561 newChatWithLinks(java.lang.String a0) {
        throw new UnsupportedOperationException(dev.unimute.host.HostFailure.SHIM_MEMBER_UNIMPLEMENTED + " 本成员由 shim-gen 生成、语义未实现 net.minecraftforge.common.ForgeHooks#newChatWithLinks(Ljava/lang/String;)Lnet/minecraft/network/chat/Component;");
    }
    public static boolean onAnvilChange(net.minecraft.class_1706 a0, net.minecraft.class_1799 a1, net.minecraft.class_1799 a2, net.minecraft.class_1263 a3, java.lang.String a4, int a5, net.minecraft.class_1657 a6) {
        throw new UnsupportedOperationException(dev.unimute.host.HostFailure.SHIM_MEMBER_UNIMPLEMENTED + " 本成员由 shim-gen 生成、语义未实现 net.minecraftforge.common.ForgeHooks#onAnvilChange(Lnet/minecraft/world/inventory/AnvilMenu;Lnet/minecraft/world/item/ItemStack;Lnet/minecraft/world/item/ItemStack;Lnet/minecraft/world/Container;Ljava/lang/String;ILnet/minecraft/world/entity/player/Player;)Z");
    }
    public static float onAnvilRepair(net.minecraft.class_1657 a0, net.minecraft.class_1799 a1, net.minecraft.class_1799 a2, net.minecraft.class_1799 a3) {
        throw new UnsupportedOperationException(dev.unimute.host.HostFailure.SHIM_MEMBER_UNIMPLEMENTED + " 本成员由 shim-gen 生成、语义未实现 net.minecraftforge.common.ForgeHooks#onAnvilRepair(Lnet/minecraft/world/entity/player/Player;Lnet/minecraft/world/item/ItemStack;Lnet/minecraft/world/item/ItemStack;Lnet/minecraft/world/item/ItemStack;)F");
    }
    /**
     * 上游 47.4.28：判定「这锤子能不能砸这个方块」的三档（手空着 / 工具能不能采 / 游戏模式的限制），
     * 发 {@code BlockEvent.BreakEvent}，被取消时给玩家回一份方块更新与方块实体更新包，返回掉落经验或 -1。
     */
    public static int onBlockBreakEvent(net.minecraft.class_1937 level, net.minecraft.class_1934 gameType,
            net.minecraft.class_3222 entityPlayer, net.minecraft.class_2338 pos) {
        boolean preCancelEvent = false;
        net.minecraft.class_1799 itemstack = entityPlayer.method_6047();
        if (!itemstack.method_7960()
                && !itemstack.method_7909().method_7885(level.method_8320(pos), level, pos, entityPlayer)) {
            preCancelEvent = true;
        }
        if (gameType.method_8387()) {
            if (gameType == net.minecraft.class_1934.field_9219) {
                preCancelEvent = true;
            }
            if (!(entityPlayer.method_7294()
                    || !itemstack.method_7960()
                            && itemstack.method_7940(
                                    net.minecraft.class_7923.field_41175,
                                    new net.minecraft.class_2694(level, pos, false)))) {
                preCancelEvent = true;
            }
        }
        if (level.method_8321(pos) == null) {
            entityPlayer.field_13987.method_14364(new net.minecraft.class_2626(pos,
                    level.method_8316(pos).method_15759()));
        }
        net.minecraft.class_2680 state = level.method_8320(pos);
        net.minecraftforge.event.level.BlockEvent.BreakEvent event =
                new net.minecraftforge.event.level.BlockEvent.BreakEvent(level, pos, state, entityPlayer);
        event.setCanceled(preCancelEvent);
        MinecraftForge.EVENT_BUS.post(event);
        if (event.isCanceled()) {
            entityPlayer.field_13987.method_14364(new net.minecraft.class_2626(level, pos));
            net.minecraft.class_2586 blockEntity = level.method_8321(pos);
            if (blockEntity != null) {
                net.minecraft.class_2596<?> pkt = blockEntity.method_38235();
                if (pkt != null) {
                    entityPlayer.field_13987.method_14364(pkt);
                }
            }
        }
        return event.isCanceled() ? -1 : event.getExpToDrop();
    }
    public static net.minecraft.class_1934 onChangeGameType(net.minecraft.class_1657 a0, net.minecraft.class_1934 a1, net.minecraft.class_1934 a2) {
        throw new UnsupportedOperationException(dev.unimute.host.HostFailure.SHIM_MEMBER_UNIMPLEMENTED + " 本成员由 shim-gen 生成、语义未实现 net.minecraftforge.common.ForgeHooks#onChangeGameType(Lnet/minecraft/world/entity/player/Player;Lnet/minecraft/world/level/GameType;Lnet/minecraft/world/level/GameType;)Lnet/minecraft/world/level/GameType;");
    }
    public static java.util.Collection onCheckCreativeTabs(net.minecraft.class_1761[] a0) {
        throw new UnsupportedOperationException(dev.unimute.host.HostFailure.SHIM_MEMBER_UNIMPLEMENTED + " 本成员由 shim-gen 生成、语义未实现 net.minecraftforge.common.ForgeHooks#onCheckCreativeTabs([Lnet/minecraft/world/item/CreativeModeTab;)Ljava/util/Collection;");
    }
    public static void onDifficultyChange(net.minecraft.class_1267 a0, net.minecraft.class_1267 a1) {
        throw new UnsupportedOperationException(dev.unimute.host.HostFailure.SHIM_MEMBER_UNIMPLEMENTED + " 本成员由 shim-gen 生成、语义未实现 net.minecraftforge.common.ForgeHooks#onDifficultyChange(Lnet/minecraft/world/Difficulty;Lnet/minecraft/world/Difficulty;)V");
    }
    public static void onEmptyClick(net.minecraft.class_1657 a0, net.minecraft.class_1268 a1) {
        throw new UnsupportedOperationException(dev.unimute.host.HostFailure.SHIM_MEMBER_UNIMPLEMENTED + " 本成员由 shim-gen 生成、语义未实现 net.minecraftforge.common.ForgeHooks#onEmptyClick(Lnet/minecraft/world/entity/player/Player;Lnet/minecraft/world/InteractionHand;)V");
    }
    public static void onEmptyLeftClick(net.minecraft.class_1657 a0) {
        throw new UnsupportedOperationException(dev.unimute.host.HostFailure.SHIM_MEMBER_UNIMPLEMENTED + " 本成员由 shim-gen 生成、语义未实现 net.minecraftforge.common.ForgeHooks#onEmptyLeftClick(Lnet/minecraft/world/entity/player/Player;)V");
    }
    public static void onEntityEnterSection(net.minecraft.class_1297 a0, long a1, long a2) {
        throw new UnsupportedOperationException(dev.unimute.host.HostFailure.SHIM_MEMBER_UNIMPLEMENTED + " 本成员由 shim-gen 生成、语义未实现 net.minecraftforge.common.ForgeHooks#onEntityEnterSection(Lnet/minecraft/world/entity/Entity;JJ)V");
    }
    public static boolean onFarmlandTrample(net.minecraft.class_1937 a0, net.minecraft.class_2338 a1, net.minecraft.class_2680 a2, float a3, net.minecraft.class_1297 a4) {
        throw new UnsupportedOperationException(dev.unimute.host.HostFailure.SHIM_MEMBER_UNIMPLEMENTED + " 本成员由 shim-gen 生成、语义未实现 net.minecraftforge.common.ForgeHooks#onFarmlandTrample(Lnet/minecraft/world/level/Level;Lnet/minecraft/core/BlockPos;Lnet/minecraft/world/level/block/state/BlockState;FLnet/minecraft/world/entity/Entity;)Z");
    }
    public static int onGrindstoneChange(net.minecraft.class_1799 a0, net.minecraft.class_1799 a1, net.minecraft.class_1263 a2, int a3) {
        throw new UnsupportedOperationException(dev.unimute.host.HostFailure.SHIM_MEMBER_UNIMPLEMENTED + " 本成员由 shim-gen 生成、语义未实现 net.minecraftforge.common.ForgeHooks#onGrindstoneChange(Lnet/minecraft/world/item/ItemStack;Lnet/minecraft/world/item/ItemStack;Lnet/minecraft/world/Container;I)I");
    }
    public static boolean onGrindstoneTake(net.minecraft.class_1263 a0, net.minecraft.class_3914 a1, java.util.function.Function a2) {
        throw new UnsupportedOperationException(dev.unimute.host.HostFailure.SHIM_MEMBER_UNIMPLEMENTED + " 本成员由 shim-gen 生成、语义未实现 net.minecraftforge.common.ForgeHooks#onGrindstoneTake(Lnet/minecraft/world/Container;Lnet/minecraft/world/inventory/ContainerLevelAccess;Ljava/util/function/Function;)Z");
    }
    public static net.minecraft.class_1269 onInteractEntityAt(net.minecraft.class_1657 a0, net.minecraft.class_1297 a1, net.minecraft.class_239 a2, net.minecraft.class_1268 a3) {
        throw new UnsupportedOperationException(dev.unimute.host.HostFailure.SHIM_MEMBER_UNIMPLEMENTED + " 本成员由 shim-gen 生成、语义未实现 net.minecraftforge.common.ForgeHooks#onInteractEntityAt(Lnet/minecraft/world/entity/player/Player;Lnet/minecraft/world/entity/Entity;Lnet/minecraft/world/phys/HitResult;Lnet/minecraft/world/InteractionHand;)Lnet/minecraft/world/InteractionResult;");
    }
    public static net.minecraft.class_1269 onInteractEntityAt(net.minecraft.class_1657 a0, net.minecraft.class_1297 a1, net.minecraft.class_243 a2, net.minecraft.class_1268 a3) {
        throw new UnsupportedOperationException(dev.unimute.host.HostFailure.SHIM_MEMBER_UNIMPLEMENTED + " 本成员由 shim-gen 生成、语义未实现 net.minecraftforge.common.ForgeHooks#onInteractEntityAt(Lnet/minecraft/world/entity/player/Player;Lnet/minecraft/world/entity/Entity;Lnet/minecraft/world/phys/Vec3;Lnet/minecraft/world/InteractionHand;)Lnet/minecraft/world/InteractionResult;");
    }
    public static net.minecraft.class_1269 onItemRightClick(net.minecraft.class_1657 a0, net.minecraft.class_1268 a1) {
        throw new UnsupportedOperationException(dev.unimute.host.HostFailure.SHIM_MEMBER_UNIMPLEMENTED + " 本成员由 shim-gen 生成、语义未实现 net.minecraftforge.common.ForgeHooks#onItemRightClick(Lnet/minecraft/world/entity/player/Player;Lnet/minecraft/world/InteractionHand;)Lnet/minecraft/world/InteractionResult;");
    }
    public static boolean onItemStackedOn(net.minecraft.class_1799 a0, net.minecraft.class_1799 a1, net.minecraft.class_1735 a2, net.minecraft.class_5536 a3, net.minecraft.class_1657 a4, net.minecraft.class_5630 a5) {
        throw new UnsupportedOperationException(dev.unimute.host.HostFailure.SHIM_MEMBER_UNIMPLEMENTED + " 本成员由 shim-gen 生成、语义未实现 net.minecraftforge.common.ForgeHooks#onItemStackedOn(Lnet/minecraft/world/item/ItemStack;Lnet/minecraft/world/item/ItemStack;Lnet/minecraft/world/inventory/Slot;Lnet/minecraft/world/inventory/ClickAction;Lnet/minecraft/world/entity/player/Player;Lnet/minecraft/world/entity/SlotAccess;)Z");
    }
    public static void onLivingBreathe(net.minecraft.class_1309 a0, int a1, int a2) {
        throw new UnsupportedOperationException(dev.unimute.host.HostFailure.SHIM_MEMBER_UNIMPLEMENTED + " 本成员由 shim-gen 生成、语义未实现 net.minecraftforge.common.ForgeHooks#onLivingBreathe(Lnet/minecraft/world/entity/LivingEntity;II)V");
    }
    public static boolean onLivingDrops(net.minecraft.class_1309 a0, net.minecraft.class_1282 a1, java.util.Collection a2, int a3, boolean a4) {
        throw new UnsupportedOperationException(dev.unimute.host.HostFailure.SHIM_MEMBER_UNIMPLEMENTED + " 本成员由 shim-gen 生成、语义未实现 net.minecraftforge.common.ForgeHooks#onLivingDrops(Lnet/minecraft/world/entity/LivingEntity;Lnet/minecraft/world/damagesource/DamageSource;Ljava/util/Collection;IZ)Z");
    }
    public static void onLivingJump(net.minecraft.class_1309 a0) {
        throw new UnsupportedOperationException(dev.unimute.host.HostFailure.SHIM_MEMBER_UNIMPLEMENTED + " 本成员由 shim-gen 生成、语义未实现 net.minecraftforge.common.ForgeHooks#onLivingJump(Lnet/minecraft/world/entity/LivingEntity;)V");
    }
    public static net.minecraft.class_4095 onLivingMakeBrain(net.minecraft.class_1309 a0, net.minecraft.class_4095 a1, com.mojang.serialization.Dynamic a2) {
        throw new UnsupportedOperationException(dev.unimute.host.HostFailure.SHIM_MEMBER_UNIMPLEMENTED + " 本成员由 shim-gen 生成、语义未实现 net.minecraftforge.common.ForgeHooks#onLivingMakeBrain(Lnet/minecraft/world/entity/LivingEntity;Lnet/minecraft/world/entity/ai/Brain;Lcom/mojang/serialization/Dynamic;)Lnet/minecraft/world/entity/ai/Brain;");
    }
    public static net.minecraftforge.event.entity.living.LivingSwapItemsEvent.Hands onLivingSwapHandItems(net.minecraft.class_1309 a0) {
        throw new UnsupportedOperationException(dev.unimute.host.HostFailure.SHIM_MEMBER_UNIMPLEMENTED + " 本成员由 shim-gen 生成、语义未实现 net.minecraftforge.common.ForgeHooks#onLivingSwapHandItems(Lnet/minecraft/world/entity/LivingEntity;)Lnet/minecraftforge/event/entity/living/LivingSwapItemsEvent$Hands;");
    }
    public static int onNoteChange(net.minecraft.class_1937 a0, net.minecraft.class_2338 a1, net.minecraft.class_2680 a2, int a3, int a4) {
        throw new UnsupportedOperationException(dev.unimute.host.HostFailure.SHIM_MEMBER_UNIMPLEMENTED + " 本成员由 shim-gen 生成、语义未实现 net.minecraftforge.common.ForgeHooks#onNoteChange(Lnet/minecraft/world/level/Level;Lnet/minecraft/core/BlockPos;Lnet/minecraft/world/level/block/state/BlockState;II)I");
    }
    public static net.minecraft.class_1269 onPlaceItemIntoWorld(net.minecraft.class_1838 a0) {
        throw new UnsupportedOperationException(dev.unimute.host.HostFailure.SHIM_MEMBER_UNIMPLEMENTED + " 本成员由 shim-gen 生成、语义未实现 net.minecraftforge.common.ForgeHooks#onPlaceItemIntoWorld(Lnet/minecraft/world/item/context/UseOnContext;)Lnet/minecraft/world/InteractionResult;");
    }
    public static boolean onPlayerAttackTarget(net.minecraft.class_1657 a0, net.minecraft.class_1297 a1) {
        throw new UnsupportedOperationException(dev.unimute.host.HostFailure.SHIM_MEMBER_UNIMPLEMENTED + " 本成员由 shim-gen 生成、语义未实现 net.minecraftforge.common.ForgeHooks#onPlayerAttackTarget(Lnet/minecraft/world/entity/player/Player;Lnet/minecraft/world/entity/Entity;)Z");
    }
    public static net.minecraft.class_1542 onPlayerTossEvent(net.minecraft.class_1657 a0, net.minecraft.class_1799 a1, boolean a2) {
        throw new UnsupportedOperationException(dev.unimute.host.HostFailure.SHIM_MEMBER_UNIMPLEMENTED + " 本成员由 shim-gen 生成、语义未实现 net.minecraftforge.common.ForgeHooks#onPlayerTossEvent(Lnet/minecraft/world/entity/player/Player;Lnet/minecraft/world/item/ItemStack;Z)Lnet/minecraft/world/entity/item/ItemEntity;");
    }
    public static net.minecraft.class_2561 onServerChatSubmittedEvent(net.minecraft.class_3222 a0, java.lang.String a1, net.minecraft.class_2561 a2) {
        throw new UnsupportedOperationException(dev.unimute.host.HostFailure.SHIM_MEMBER_UNIMPLEMENTED + " 本成员由 shim-gen 生成、语义未实现 net.minecraftforge.common.ForgeHooks#onServerChatSubmittedEvent(Lnet/minecraft/server/level/ServerPlayer;Ljava/lang/String;Lnet/minecraft/network/chat/Component;)Lnet/minecraft/network/chat/Component;");
    }
    public static net.minecraftforge.event.entity.living.ShieldBlockEvent onShieldBlock(net.minecraft.class_1309 a0, net.minecraft.class_1282 a1, float a2) {
        throw new UnsupportedOperationException(dev.unimute.host.HostFailure.SHIM_MEMBER_UNIMPLEMENTED + " 本成员由 shim-gen 生成、语义未实现 net.minecraftforge.common.ForgeHooks#onShieldBlock(Lnet/minecraft/world/entity/LivingEntity;Lnet/minecraft/world/damagesource/DamageSource;F)Lnet/minecraftforge/event/entity/living/ShieldBlockEvent;");
    }
    public static boolean onTravelToDimension(net.minecraft.class_1297 a0, net.minecraft.class_5321 a1) {
        throw new UnsupportedOperationException(dev.unimute.host.HostFailure.SHIM_MEMBER_UNIMPLEMENTED + " 本成员由 shim-gen 生成、语义未实现 net.minecraftforge.common.ForgeHooks#onTravelToDimension(Lnet/minecraft/world/entity/Entity;Lnet/minecraft/resources/ResourceKey;)Z");
    }
    public static boolean onVanillaGameEvent(net.minecraft.class_1937 a0, net.minecraft.class_5712 a1, net.minecraft.class_243 a2, net.minecraft.class_5712.class_7397 a3) {
        throw new UnsupportedOperationException(dev.unimute.host.HostFailure.SHIM_MEMBER_UNIMPLEMENTED + " 本成员由 shim-gen 生成、语义未实现 net.minecraftforge.common.ForgeHooks#onVanillaGameEvent(Lnet/minecraft/world/level/Level;Lnet/minecraft/world/level/gameevent/GameEvent;Lnet/minecraft/world/phys/Vec3;Lnet/minecraft/world/level/gameevent/GameEvent$Context;)Z");
    }
    public static com.mojang.serialization.Lifecycle parseLifecycle(java.lang.String a0) {
        throw new UnsupportedOperationException(dev.unimute.host.HostFailure.SHIM_MEMBER_UNIMPLEMENTED + " 本成员由 shim-gen 生成、语义未实现 net.minecraftforge.common.ForgeHooks#parseLifecycle(Ljava/lang/String;)Lcom/mojang/serialization/Lifecycle;");
    }
    public static void readAdditionalLevelSaveData(net.minecraft.class_2487 a0, net.minecraft.class_32.class_7411 a1) {
        throw new UnsupportedOperationException(dev.unimute.host.HostFailure.SHIM_MEMBER_UNIMPLEMENTED + " 本成员由 shim-gen 生成、语义未实现 net.minecraftforge.common.ForgeHooks#readAdditionalLevelSaveData(Lnet/minecraft/nbt/CompoundTag;Lnet/minecraft/world/level/storage/LevelStorageSource$LevelDirectory;)V");
    }
    public static java.lang.String readPoolName(com.google.gson.JsonObject a0) {
        throw new UnsupportedOperationException(dev.unimute.host.HostFailure.SHIM_MEMBER_UNIMPLEMENTED + " 本成员由 shim-gen 生成、语义未实现 net.minecraftforge.common.ForgeHooks#readPoolName(Lcom/google/gson/JsonObject;)Ljava/lang/String;");
    }
    public static java.util.Map readTypedPackFormats(com.google.gson.JsonObject a0) {
        throw new UnsupportedOperationException(dev.unimute.host.HostFailure.SHIM_MEMBER_UNIMPLEMENTED + " 本成员由 shim-gen 生成、语义未实现 net.minecraftforge.common.ForgeHooks#readTypedPackFormats(Lcom/google/gson/JsonObject;)Ljava/util/Map;");
    }
    public static void saveMobEffect(net.minecraft.class_2487 a0, java.lang.String a1, net.minecraft.class_1291 a2) {
        throw new UnsupportedOperationException(dev.unimute.host.HostFailure.SHIM_MEMBER_UNIMPLEMENTED + " 本成员由 shim-gen 生成、语义未实现 net.minecraftforge.common.ForgeHooks#saveMobEffect(Lnet/minecraft/nbt/CompoundTag;Ljava/lang/String;Lnet/minecraft/world/effect/MobEffect;)V");
    }
    public static boolean shouldSuppressEnderManAnger(net.minecraft.class_1560 a0, net.minecraft.class_1657 a1, net.minecraft.class_1799 a2) {
        throw new UnsupportedOperationException(dev.unimute.host.HostFailure.SHIM_MEMBER_UNIMPLEMENTED + " 本成员由 shim-gen 生成、语义未实现 net.minecraftforge.common.ForgeHooks#shouldSuppressEnderManAnger(Lnet/minecraft/world/entity/monster/EnderMan;Lnet/minecraft/world/entity/player/Player;Lnet/minecraft/world/item/ItemStack;)Z");
    }
    public static <T> net.minecraft.class_7225.class_7226<T> wrapRegistryLookup(
            final net.minecraft.class_7225.class_7226<T> lookup) {
        return new net.minecraft.class_7225.class_7226.class_7875<T>() {
            @Override
            protected net.minecraft.class_7225.class_7226<T> method_46725() {
                return lookup;
            }

            @Override
            public java.util.stream.Stream<net.minecraft.class_6885.class_6888<T>> method_42020() {
                return java.util.stream.Stream.empty();
            }

            @Override
            public java.util.Optional<net.minecraft.class_6885.class_6888<T>> method_46733(
                    net.minecraft.class_6862<T> key) {
                return java.util.Optional.of(net.minecraft.class_6885.method_45924(lookup, key));
            }
        };
    }
    public static void writeAdditionalLevelSaveData(net.minecraft.class_5219 a0, net.minecraft.class_2487 a1) {
        throw new UnsupportedOperationException(dev.unimute.host.HostFailure.SHIM_MEMBER_UNIMPLEMENTED + " 本成员由 shim-gen 生成、语义未实现 net.minecraftforge.common.ForgeHooks#writeAdditionalLevelSaveData(Lnet/minecraft/world/level/storage/WorldData;Lnet/minecraft/nbt/CompoundTag;)V");
    }
    public static void writeTypedPackFormats(com.google.gson.JsonObject a0, net.minecraft.class_3272 a1) {
        throw new UnsupportedOperationException(dev.unimute.host.HostFailure.SHIM_MEMBER_UNIMPLEMENTED + " 本成员由 shim-gen 生成、语义未实现 net.minecraftforge.common.ForgeHooks#writeTypedPackFormats(Lcom/google/gson/JsonObject;Lnet/minecraft/server/packs/metadata/pack/PackMetadataSection;)V");
    }
    public ForgeHooks() {
        super();
    }
    public static interface BiomeCallbackFunction {
        net.minecraft.class_1959 apply(net.minecraft.class_1959.class_5482 a0, net.minecraft.class_4763 a1, net.minecraft.class_5485 a2, net.minecraft.class_5483 a3);
    }
    public static class LootTableContext {
        public final class_2960 name;
        public final boolean vanilla;
        public final boolean custom;
        public int poolCount;

        private LootTableContext(class_2960 name, boolean custom) {
            this.name = name;
            this.custom = custom;
            this.vanilla = "minecraft".equals(this.name.method_12836());
        }
    }
    // endregion generated by tools/shim-gen
    // region forge1211gen net/minecraftforge/common/ForgeHooks
    public  static net.minecraft.class_1767 getDyeColorFromItemStack(net.minecraft.class_1799 a0) {
        throw new UnsupportedOperationException(dev.unimute.host.HostFailure.SHIM_MEMBER_UNIMPLEMENTED + " 本成员由 shim-gen 生成、语义未实现 net.minecraftforge.common.ForgeHooks#getDyeColorFromItemStack(Lnet/minecraft/class_1799;)Lnet/minecraft/class_1767;");
    }
    public  static net.minecraft.class_2596 getEntitySpawnPacket(net.minecraft.class_1297 a0) {
        throw new UnsupportedOperationException(dev.unimute.host.HostFailure.SHIM_MEMBER_UNIMPLEMENTED + " 本成员由 shim-gen 生成、语义未实现 net.minecraftforge.common.ForgeHooks#getEntitySpawnPacket(Lnet/minecraft/class_1297;)Lnet/minecraft/class_2596;");
    }
    public  static void handleClientConfigurationComplete(net.minecraft.class_2535 a0) {
        throw new UnsupportedOperationException(dev.unimute.host.HostFailure.SHIM_MEMBER_UNIMPLEMENTED + " 本成员由 shim-gen 生成、语义未实现 net.minecraftforge.common.ForgeHooks#handleClientConfigurationComplete(Lnet/minecraft/class_2535;)V");
    }
    public  static boolean onCustomPayload(net.minecraft.class_2899 a0, net.minecraft.class_2535 a1) {
        throw new UnsupportedOperationException(dev.unimute.host.HostFailure.SHIM_MEMBER_UNIMPLEMENTED + " 本成员由 shim-gen 生成、语义未实现 net.minecraftforge.common.ForgeHooks#onCustomPayload(Lnet/minecraft/class_2899;Lnet/minecraft/class_2535;)Z");
    }
    public  static boolean onCustomPayload(net.minecraft.class_2913 a0, net.minecraft.class_2535 a1) {
        throw new UnsupportedOperationException(dev.unimute.host.HostFailure.SHIM_MEMBER_UNIMPLEMENTED + " 本成员由 shim-gen 生成、语义未实现 net.minecraftforge.common.ForgeHooks#onCustomPayload(Lnet/minecraft/class_2913;Lnet/minecraft/class_2535;)Z");
    }
    public  static boolean readAndTestCondition(net.minecraft.class_6903 a0, com.google.gson.JsonObject a1) {
        throw new UnsupportedOperationException(dev.unimute.host.HostFailure.SHIM_MEMBER_UNIMPLEMENTED + " 本成员由 shim-gen 生成、语义未实现 net.minecraftforge.common.ForgeHooks#readAndTestCondition(Lnet/minecraft/class_6903;Lcom/google/gson/JsonObject;)Z");
    }
    public  static com.google.gson.JsonObject readConditionalAdvancement(net.minecraft.class_6903 a0, com.google.gson.JsonObject a1) {
        throw new UnsupportedOperationException(dev.unimute.host.HostFailure.SHIM_MEMBER_UNIMPLEMENTED + " 本成员由 shim-gen 生成、语义未实现 net.minecraftforge.common.ForgeHooks#readConditionalAdvancement(Lnet/minecraft/class_6903;Lcom/google/gson/JsonObject;)Lcom/google/gson/JsonObject;");
    }
    // endregion forge1211gen
    // region forge1211gen2 net/minecraftforge/common/ForgeHooks
    public  static com.mojang.serialization.Codec createLootTablePoolCodec(com.mojang.serialization.Codec a0) {
        throw new UnsupportedOperationException(dev.unimute.host.HostFailure.SHIM_MEMBER_UNIMPLEMENTED + " 本成员由 shim-gen 生成、语义未实现 net.minecraftforge.common.ForgeHooks#createLootTablePoolCodec(Lcom/mojang/serialization/Codec;)Lcom/mojang/serialization/Codec;");
    }
    public  static com.mojang.serialization.Codec enhanceIngredientCodec(com.mojang.serialization.Codec a0) {
        throw new UnsupportedOperationException(dev.unimute.host.HostFailure.SHIM_MEMBER_UNIMPLEMENTED + " 本成员由 shim-gen 生成、语义未实现 net.minecraftforge.common.ForgeHooks#enhanceIngredientCodec(Lcom/mojang/serialization/Codec;)Lcom/mojang/serialization/Codec;");
    }
    public  static boolean onAnvilChange(net.minecraft.class_1706 a0, net.minecraft.class_1799 a1, net.minecraft.class_1799 a2, net.minecraft.class_1263 a3, java.lang.String a4, long a5, net.minecraft.class_1657 a6) {
        throw new UnsupportedOperationException(dev.unimute.host.HostFailure.SHIM_MEMBER_UNIMPLEMENTED + " 本成员由 shim-gen 生成、语义未实现 net.minecraftforge.common.ForgeHooks#onAnvilChange(Lnet/minecraft/class_1706;Lnet/minecraft/class_1799;Lnet/minecraft/class_1799;Lnet/minecraft/class_1263;Ljava/lang/String;JLnet/minecraft/class_1657;)Z");
    }
    public  static boolean onCustomPayload(net.minecraftforge.event.network.CustomPayloadEvent a0) {
        throw new UnsupportedOperationException(dev.unimute.host.HostFailure.SHIM_MEMBER_UNIMPLEMENTED + " 本成员由 shim-gen 生成、语义未实现 net.minecraftforge.common.ForgeHooks#onCustomPayload(Lnet/minecraftforge/event/network/CustomPayloadEvent;)Z");
    }
    public  static net.minecraft.class_1269 onInteractEntityAt(net.minecraft.class_1297 a0, net.minecraft.class_1657 a1, net.minecraft.class_243 a2, net.minecraft.class_1268 a3) {
        throw new UnsupportedOperationException(dev.unimute.host.HostFailure.SHIM_MEMBER_UNIMPLEMENTED + " 本成员由 shim-gen 生成、语义未实现 net.minecraftforge.common.ForgeHooks#onInteractEntityAt(Lnet/minecraft/class_1297;Lnet/minecraft/class_1657;Lnet/minecraft/class_243;Lnet/minecraft/class_1268;)Lnet/minecraft/class_1269;");
    }
    public  static net.minecraft.class_2561 onServerChatSubmittedEvent(net.minecraft.class_3222 a0, net.minecraft.class_2561 a1) {
        throw new UnsupportedOperationException(dev.unimute.host.HostFailure.SHIM_MEMBER_UNIMPLEMENTED + " 本成员由 shim-gen 生成、语义未实现 net.minecraftforge.common.ForgeHooks#onServerChatSubmittedEvent(Lnet/minecraft/class_3222;Lnet/minecraft/class_2561;)Lnet/minecraft/class_2561;");
    }
    public  static void readAdditionalLevelSaveData(net.minecraft.class_32.class_5143 a0, net.minecraft.class_32.class_7411 a1) {
        throw new UnsupportedOperationException(dev.unimute.host.HostFailure.SHIM_MEMBER_UNIMPLEMENTED + " 本成员由 shim-gen 生成、语义未实现 net.minecraftforge.common.ForgeHooks#readAdditionalLevelSaveData(Lnet/minecraft/class_32$class_5143;Lnet/minecraft/class_32$class_7411;)V");
    }
    public  static void writeCondition(net.minecraftforge.common.crafting.conditions.ICondition a0, com.google.gson.JsonObject a1) {
        throw new UnsupportedOperationException(dev.unimute.host.HostFailure.SHIM_MEMBER_UNIMPLEMENTED + " 本成员由 shim-gen 生成、语义未实现 net.minecraftforge.common.ForgeHooks#writeCondition(Lnet/minecraftforge/common/crafting/conditions/ICondition;Lcom/google/gson/JsonObject;)V");
    }
    // endregion forge1211gen2
}
