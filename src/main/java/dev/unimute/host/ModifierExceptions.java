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

    /** 「上游把实现放在补丁成员里、本宿主没有成员注入」：这一档是加载器的债。 */
    public static final String PATCH_MEMBER_ABSENT = "FORGE_PATCH_MEMBER_ABSENT";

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
                    "这条铁轨此刻往哪个方向走要读原版 rail 的 shape 与相邻连接，实现落在补丁后的 BaseRailBlock 上；本宿主没有成员注入，所以体改成带码抛，不返回一个「看着像」的方向。等 P1 成员通道补上这条后，改回 abstract。"),
            new Entry("net.minecraftforge.common.extensions.IForgeBaseRailBlock#isFlexibleRail",
                    "FORGE_PATCH_MEMBER_ABSENT",
                    "「这条轨道能不能弯」在上游由补丁后的 BaseRailBlock 回答；本宿主没有成员注入，体带码抛。P1 通道补上后改回 abstract。"),
            new Entry("net.minecraftforge.common.extensions.IForgeBlock#canSustainPlant",
                    "FORGE_PATCH_MEMBER_ABSENT",
                    "「这块地能不能托住这株植物」在上游是补丁后 Block 的一个方法；本宿主没有成员注入，体带码抛。P1 成员通道补上后改回 abstract。"),
            new Entry("net.minecraftforge.common.extensions.IForgeBlockEntity#getPersistentData",
                    "FORGE_PATCH_MEMBER_ABSENT",
                    "上游返回的是补丁注入到 BlockEntity 上的那个持久化 CompoundTag；本宿主没有注入那个字段，所以体带码抛。P1 成员通道补上字段后改回 abstract。"),
            new Entry("net.minecraftforge.common.extensions.IForgeEntity#getFluidTypeHeight",
                    "FORGE_PATCH_MEMBER_ABSENT",
                    "实体浸在某类流体里的高度在上游读补丁注入的每实例映射表；我们没有那张表，所以体带码抛（2026-12-17 由 return 0.0D 改来）。P1 通道补上后改回 abstract。"),
            new Entry("net.minecraftforge.common.extensions.IForgeEntity#isInFluidType",
                    "FORGE_PATCH_MEMBER_ABSENT",
                    "对上面那张流体高度表做 allMatch/anyMatch；表不存在，体带码抛。P1 通道补上后改回 abstract。"),
            new Entry("net.minecraftforge.common.extensions.IForgeIntrinsicHolderTagAppender#getKey",
                    "FORGE_PATCH_MEMBER_ABSENT",
                    "把值换成注册键这件事在上游由补丁后的 IntrinsicHolderTagsProvider 做；本宿主没有成员注入，体带码抛。P1 成员通道补上后改回 abstract。"),
            new Entry("net.minecraftforge.common.extensions.IForgeMobEffectInstance#getCurativeItems",
                    "SHIM_IMPLEMENTED_PER_INSTANCE",
                    "这条**我们真的实现了**：每实例一份列表（身份键，不按 equals），初值一项牛奶桶；上游把同一语义放在补丁面的字段里。不需要回改。"),
            new Entry("net.minecraftforge.common.extensions.IForgeMobEffectInstance#setCurativeItems",
                    "SHIM_IMPLEMENTED_PER_INSTANCE",
                    "与上一行写同一份存储（整份替换，复制进新列表，不共享调用方的集合）。不需要回改。"),
            new Entry("org.spongepowered.asm.mixin.injection.invoke.arg.Args#set",
                    "MIXIN_ARGS_GENERATED_SUBCLASS",
                    "改一格实参：越界抛 ArgumentIndexOutOfBoundsException，类型由调用点的 checkcast 给判据。本类可实例化，不需要生成子类。不需要回改。"),
            new Entry("org.spongepowered.asm.mixin.injection.invoke.arg.Args#setAll",
                    "MIXIN_ARGS_GENERATED_SUBCLASS",
                    "整组替换：个数与既有格数不符抛 ArgumentCountException（上游同一预期值）。不需要回改。")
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
