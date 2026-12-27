package net.minecraftforge.common.loot;

import dev.unimute.failure.HostCodes;
import com.google.gson.JsonDeserializationContext;
import com.google.gson.JsonObject;
import com.google.gson.JsonSerializationContext;
import java.lang.invoke.MethodHandle;
import net.minecraft.class_2960;
import net.minecraft.class_3518;
import net.minecraft.class_47;
import net.minecraft.class_5335;
import net.minecraft.class_5341;
import net.minecraft.class_5342;

/**
 * 「这条掉落是不是来自某张战利品表」的条件（对标 Forge 1.20.1 / 47.4.28 的
 * {@code net.minecraftforge.common.loot.LootTableIdCondition}）。
 *
 * <p>上游形状（{@code javap -p -s} 原文）：{@code public class LootTableIdCondition implements LootItemCondition}，
 * 两个静态常量（{@link #LOOT_TABLE_ID}、{@link #UNKNOWN_LOOT_TABLE}）、一个私有字段 {@code targetLootTableId}、
 * 私有构造器、{@code getType()}、{@code test(LootContext)}、静态 {@code builder(ResourceLocation)}，
 * 以及嵌套的 {@code Builder} 与 {@code Serializer}（后者实现原版 {@code Serializer<LootTableIdCondition>}）。
 *
 * <p><b>{@code test} 为什么不直接点名 getter</b>：{@code LootContext#getQueriedLootTableId()} 是 Forge 在
 * 运行期由 donor 注入到 {@code class_47} 上的成员，**不在我们的编译视图里**（{@code build.gradle} 的
 * {@code compileOnly} 是原始 intermediary jar + AT 视图，AT 只放宽访问、不新增成员）。直接写
 * {@code context.getQueriedLootTableId()} 是 {@code cannot find symbol}——那个编译错是对的，它在说「这个成员
 * 不在编译视图里」。所以这里用一次 {@link MethodHandle} 取句柄：**取不到就在类初始化时抛带码的异常**，
 * 绝不 catch 后返回 {@code null}/返回 {@link #UNKNOWN_LOOT_TABLE} 兜底——那是把「我们没补上」伪装成
 * 「模组没设表 id」，两种结论对玩家的意义完全相反。
 *
 * <p><b>这份依赖的边界</b>（写在类上，免得后人把「取不到句柄」当成产品坏了）：
 * 本类的 {@code test} 依赖 donor 在运行期补进 {@code class_47} 的 {@code getQueriedLootTableId()}，
 * 取用逻辑放在 {@link LootContextPatchFace}——「类在、成员不在时带码响亮失败」这条判据由它自己的单测验。
 * 本类自身无法在单测视图里加载：它 implements 的原版接口（{@code class_5341} 等）在
 * {@code src/test/java/net/minecraft/} 下没有桩，{@code defineClass} 阶段就会失败——所以本类的行为
 * 由真机探针与本条件的消费者（战利品条件求值）验证，不由单测自证。
 * **不许为了让它可测而在 {@code src/test/java/net/minecraft/} 下造原版类桩**：影子桩会遮蔽真类，
 * 今天已因此产出过一条假结论。
 *
 * <p><b>本类没有条件求值</b>：{@code Serializer} 只读写 {@code {"loot_table_id": "<id>"}}，
 * 不含 {@code ICondition} 那一套（那是 {@code ConditionalRecipe} 一族的东西）。
 *
 * <p><b>与模组的优先级</b>：本类属于<b>兜底实现</b>——模组若自带同名类，以模组的为准（一个名字一个定义者）；
 * 只有模组没有提供时，才落到本类。上面的实现范围描述的是<b>本类自己</b>的行为，不因这条而改变。
 */
public class LootTableIdCondition implements class_5341 {

    /** 条件类型常量（原版 {@code LootItemConditionType} 包一个我们自己的序列化器）。 */
    public static final class_5342 LOOT_TABLE_ID = new class_5342(new Serializer());

    /** 「查不到表 id」的哨兵值；原版 {@code LootContext} 的补丁 getter 在缺失时返回它。 */
    public static final class_2960 UNKNOWN_LOOT_TABLE = class_2960.method_60655("forge", "unknown_loot_table");

    /**
     * 补丁成员 {@code class_47#getQueriedLootTableId()} 的取用句柄，**第一次真正用的时候**才解析。
     *
     * <p>以前它挂在本类的静态字段上，于是「补丁面没落地」会让<b>类初始化</b>就抛——而模组只要摸到
     * {@link LootTableIdCondition} 这个类型（注册序列化器、静态引用 {@code LOOT_TABLE_ID}）就会撞上，
     * 症状是「模组一注册战利品条件就崩」，与它有没有真的去问这条掉落表无关。
     * 现在交给 holder 类：类初始化不再碰补丁面，第一次 {@code test(...)} 才解析，
     * 取不到仍然是带码的响亮失败（{@code SHIM_PATCH_MEMBER_ABSENT}），只是落点从「注册时」挪到「真正问时」。
     */
    private static final java.util.concurrent.atomic.AtomicReference<MethodHandle> QUERIED_LOOT_TABLE_ID =
            new java.util.concurrent.atomic.AtomicReference<>();

    /**
     * 取句柄：先看缓存，没有就解析一次。
     *
     * <p>写成 {@code updateAndGet} 而不是「静态字段 + 空判分支」：这样<b>类初始化</b>只造一个空引用，
     * 不碰补丁面；解析失败仍然在第一次真正使用时带码响亮（{@code SHIM_PATCH_MEMBER_ABSENT}）。
     * 静态持有者类那种写法也能做到惰性，但那个类自己会被「逐类初始化」的探针点名——
     * 惰性就白做了，问题只是从一个类挪到另一个类。
     */
    private static MethodHandle handle() {
        return QUERIED_LOOT_TABLE_ID.updateAndGet(
                existing -> existing != null ? existing : LootContextPatchFace.getter(class_47.class));
    }

    private final class_2960 targetLootTableId;

    public LootTableIdCondition(class_2960 targetLootTableId) {
        this.targetLootTableId = targetLootTableId;
    }

    @Override
    public class_5342 method_29325() {
        return LOOT_TABLE_ID;
    }

    /**
     * 上游体只有两句：{@code context.getQueriedLootTableId().equals(targetLootTableId)}。
     * getter 保证非空（缺失时给 {@link #UNKNOWN_LOOT_TABLE}），所以这里**不判空**——加一个判空就是
     * 把上游从不会发生的情形写成我们能静默跳过的一档。
     */
    @Override
    public boolean test(class_47 context) {
        return queriedLootTableId(context).equals(targetLootTableId);
    }

    private static class_2960 queriedLootTableId(class_47 context) {
        try {
            return (class_2960) handle().invoke(context);
        } catch (Throwable failure) {
            throw new IllegalStateException(
                    HostCodes.SHIM_PATCH_MEMBER_INVOKE + ": class_47#getQueriedLootTableId() 取用失败", failure);
        }
    }

    /** 入口：按目标表 id 造一个条件。 */
    public static Builder builder(class_2960 targetLootTableId) {
        return new Builder(targetLootTableId);
    }

    /**
     * 条件的构造器（对标上游 {@code LootTableIdCondition$Builder}）：只存目标表 id，
     * 构造时**拒绝 {@code null}**（上游原文 {@code IllegalArgumentException("Target loot table must not be null")}）。
     */
    public static class Builder implements class_5341.class_210 {

        private final class_2960 targetLootTableId;

        public Builder(class_2960 targetLootTableId) {
            if (targetLootTableId == null) {
                throw new IllegalArgumentException("Target loot table must not be null");
            }
            this.targetLootTableId = targetLootTableId;
        }

        @Override
        public class_5341 build() {
            return new LootTableIdCondition(targetLootTableId);
        }
    }

    /**
     * 读写 {@code {"loot_table_id": "<id>"}}（对标上游 {@code LootTableIdCondition$Serializer}）。
     *
     * <p>反序列化走 {@code GsonHelper.getAsString}——缺键时它自己抛，这正是上游行为；这里不写「缺键就当
     * forge:unknown_loot_table」那种兜底，那会让一条写坏的掉落表看起来像合法数据。
     */
    public static class Serializer implements class_5335<LootTableIdCondition> {

        @Override
        public void method_516(JsonObject json, LootTableIdCondition value,
                JsonSerializationContext context) {
            json.addProperty("loot_table_id", value.targetLootTableId.toString());
        }

        @Override
        public LootTableIdCondition method_517(JsonObject json, JsonDeserializationContext context) {
            return new LootTableIdCondition(class_2960.method_60654(
                    class_3518.method_15265(json, "loot_table_id")));
        }

        public void serialize(JsonObject json, LootTableIdCondition value, JsonSerializationContext context) {
            method_516(json, value, context);
        }

        public LootTableIdCondition deserialize(JsonObject json, JsonDeserializationContext context) {
            return method_517(json, context);
        }
    }
    // region forge1211gen net/minecraftforge/common/loot/LootTableIdCondition
    public static final com.mojang.serialization.MapCodec CODEC = null;
    public static final net.minecraft.class_5342 TYPE = null;
    public net.minecraft.class_5342 getType() {
        throw new UnsupportedOperationException(dev.unimute.host.HostFailure.SHIM_MEMBER_UNIMPLEMENTED + " 本成员由 shim-gen 生成、语义未实现 net.minecraftforge.common.loot.LootTableIdCondition#getType()Lnet/minecraft/class_5342;");
    }
    public int hashCode() {
        throw new UnsupportedOperationException(dev.unimute.host.HostFailure.SHIM_MEMBER_UNIMPLEMENTED + " 本成员由 shim-gen 生成、语义未实现 net.minecraftforge.common.loot.LootTableIdCondition#hashCode()I");
    }
    public net.minecraft.class_2960 id() {
        throw new UnsupportedOperationException(dev.unimute.host.HostFailure.SHIM_MEMBER_UNIMPLEMENTED + " 本成员由 shim-gen 生成、语义未实现 net.minecraftforge.common.loot.LootTableIdCondition#id()Lnet/minecraft/class_2960;");
    }
    // endregion forge1211gen
    // region forge1211gen2 net/minecraftforge/common/loot/LootTableIdCondition
    public boolean equals(java.lang.Object a0) {
        throw new UnsupportedOperationException(dev.unimute.host.HostFailure.SHIM_MEMBER_UNIMPLEMENTED + " 本成员由 shim-gen 生成、语义未实现 net.minecraftforge.common.loot.LootTableIdCondition#equals(Ljava/lang/Object;)Z");
    }
    public java.lang.String toString() {
        throw new UnsupportedOperationException(dev.unimute.host.HostFailure.SHIM_MEMBER_UNIMPLEMENTED + " 本成员由 shim-gen 生成、语义未实现 net.minecraftforge.common.loot.LootTableIdCondition#toString()Ljava/lang/String;");
    }
    // endregion forge1211gen2
}
