package dev.unimute.host;

import java.util.List;

/**
 * 修饰符闸登记在案的 11 条例外：每一行都是「我们有意与上游不同」，带码、被点名的成员、一句人话。
 *
 * <h2>为什么产品里要有一份</h2>
 *
 * <p>闸门的表在 {@code tools/classgate/shims/fabric/modifier-exceptions.tsv}，它<b>不在运行期 classpath 上</b>
 * （那是工具的输入）。而启动摘要「本次加载我们放弃了什么」必须说得出这 11 条——它们是模组会撞上的
 * 可见性/抽象性差异，不写出来就是藏账。两份不许漂：{@code StartupGaveUpSectionsTest} 逐条比对
 * 成员名与人话，与 TSV 有任何一处不同即失败。
 *
 * <h2>第 8 列为什么不在这里</h2>
 *
 * <p>TSV 的第 8 列（why-not-simple）是给开发者看的推理：它解释「为什么不能简单补全」，
 * 里面含着要改原版构造器/字段表这类实现判断。产品只印第 7 列（现状 + 回改条件），
 * 第 8 列不进摘要——玩家读的屏不是设计讨论的落点。
 *
 * <h2>两档不是一回事</h2>
 *
 * <p>{@code FORGE_PATCH_MEMBER_ABSENT} 是<b>我们没做到</b>（上游把实现放在补丁注入的成员里，本宿主没有成员注入），
 * 这一档是债；{@code SHIM_IMPLEMENTED_PER_INSTANCE} 与 {@code MIXIN_ARGS_GENERATED_SUBCLASS} 是
 * <b>我们放在别处实现了</b>（接口 default / 我们的变换直接持有实参），不是缺口。
 * 两档的条数分别印在摘要节的标题里：合成一个数会让读的人以为 11 条全是欠账。
 */
public final class ModifierExceptions {

    /** 「上游把实现放在补丁成员里、本宿主没有成员注入」：这一档是加载器的债。
     *  码名引用 {@link dev.unimute.failure.HostCodes#FORGE_PATCH_MEMBER_ABSENT}——第二份字面量定义
     *  会让登记与产出分处两地（SC009）。 */
    public static final String PATCH_MEMBER_ABSENT = dev.unimute.failure.HostCodes.FORGE_PATCH_MEMBER_ABSENT;

    /** 「同一语义放在接口 default 里」：不是缺口。 */
    public static final String IMPLEMENTED_PER_INSTANCE = "SHIM_IMPLEMENTED_PER_INSTANCE";

    /** 「上游靠生成期子类、我们的变换直接持有实参」：不是缺口。 */
    public static final String MIXIN_ARGS_GENERATED_SUBCLASS = "MIXIN_ARGS_GENERATED_SUBCLASS";

    /**
     * 一条例外。
     *
     * @param member 被点名的成员：{@code 包名.类#成员}（描述符已截掉——摘要里印的是给人看的名字，不是选择器）
     * @param code   闸门里那条码（决定它是债还是「别处实现了」，不进摘要正文）
     * @param human  TSV 第 7 列原文：现状 + 回改条件
     */
    public record Entry(String member, String code, String human) {
        public Entry {
            if (member == null || member.isBlank() || !member.contains("#")) {
                throw new IllegalArgumentException("例外必须点名到 类#成员: " + member);
            }
            if (code == null || code.isBlank()) {
                throw new IllegalArgumentException("例外必须带码: " + member);
            }
            if (human == null || human.isBlank()) {
                throw new IllegalArgumentException("例外必须带一句人话: " + member);
            }
        }

        /** 这一条是不是加载器的债（不是「我们在别处做了」）。 */
        public boolean owes() {
            return PATCH_MEMBER_ABSENT.equals(code);
        }
    }

    private static final List<Entry> ENTRIES = List.of(
            new Entry("net.minecraftforge.common.extensions.IForgeBaseRailBlock#getRailDirection",
                    "FORGE_PATCH_MEMBER_ABSENT",
                    "这一项没有生效：读取铁轨走向需要原版轨道被补丁改写后的形态数据，本版没有该数据；调用它的模组会得到一个明确报错，而不是一个猜出来的方向。"),
            new Entry("net.minecraftforge.common.extensions.IForgeBaseRailBlock#isFlexibleRail",
                    "FORGE_PATCH_MEMBER_ABSENT",
                    "这一项没有生效：能否弯曲依赖原版轨道被补丁改写后的实现，本版没有该实现；调用它的模组会得到一个明确报错。"),
            new Entry("net.minecraftforge.common.extensions.IForgeBlock#canSustainPlant",
                    "FORGE_PATCH_MEMBER_ABSENT",
                    "这一项没有生效：判断能否托住植物需要原版方块被补丁改写后的实现，本版没有该实现；调用它的模组会得到一个明确报错。"),
            new Entry("net.minecraftforge.common.extensions.IForgeBlockEntity#getPersistentData",
                    "FORGE_PATCH_MEMBER_ABSENT",
                    "这一项没有生效：返回的持久化数据由补丁写进原版方块实体的字段提供，本版没有该字段；读取它的模组会得到一个明确报错。"),
            new Entry("net.minecraftforge.common.extensions.IForgeEntity#getFluidTypeHeight",
                    "FORGE_PATCH_MEMBER_ABSENT",
                    "这一项没有生效：流体高度来自补丁写进实体的每实例映射表，本版没有该表；查询它的模组会得到一个明确报错（不再返回 0）。"),
            new Entry("net.minecraftforge.common.extensions.IForgeEntity#isInFluidType",
                    "FORGE_PATCH_MEMBER_ABSENT",
                    "这一项没有生效：它依赖上面那张每实例流体高度表，本版没有该表；查询它的模组会得到一个明确报错。"),
            new Entry("net.minecraftforge.common.extensions.IForgeIntrinsicHolderTagAppender#getKey",
                    "FORGE_PATCH_MEMBER_ABSENT",
                    "这一项没有生效：把值换成注册键由补丁改写后的标签提供者完成，本版没有该实现；调用它的模组会得到一个明确报错。"),
            new Entry("net.minecraftforge.common.extensions.IForgeMobEffectInstance#getCurativeItems",
                    "SHIM_IMPLEMENTED_PER_INSTANCE",
                    "这一项已生效：每份效果实例各自一份可用解除物品列表，默认一项（牛奶桶）。"),
            new Entry("net.minecraftforge.common.extensions.IForgeMobEffectInstance#setCurativeItems",
                    "SHIM_IMPLEMENTED_PER_INSTANCE",
                    "这一项已生效：整份替换可用解除物品列表，复制进自己的存储，不与调用方共享集合。"),
            new Entry("org.spongepowered.asm.mixin.injection.invoke.arg.Args#set",
                    "MIXIN_ARGS_GENERATED_SUBCLASS",
                    "这一项已生效：按下标改写一个参数，越界时报参数下标越界错，类型由调用点判定。"),
            new Entry("org.spongepowered.asm.mixin.injection.invoke.arg.Args#setAll",
                    "MIXIN_ARGS_GENERATED_SUBCLASS",
                    "这一项已生效：整组替换参数，个数与原参数个数不符时报参数个数错。")
    );

    private ModifierExceptions() {}

    /** 11 条，顺序与 TSV 一致（闸门也按那个顺序读）。 */
    public static List<Entry> entries() {
        return ENTRIES;
    }

    /** 要写进摘要的那一行：{@code 类#成员：人话}。码与第 8 列都不进这一行。 */
    public static String line(Entry entry) {
        return entry.member() + "：" + entry.human();
    }

    /** 加载器的债有几条（{@code FORGE_PATCH_MEMBER_ABSENT} 那一档）。 */
    public static long debtCount() {
        return ENTRIES.stream().filter(Entry::owes).count();
    }

    /** 「我们在别处实现了」有几条——它们出现在这一节里是<b>为了说清不是缺口</b>。 */
    public static long implementedElsewhereCount() {
        return ENTRIES.size() - debtCount();
    }
}
