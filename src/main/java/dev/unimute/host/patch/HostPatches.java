package dev.unimute.host.patch;

import dev.unimute.host.HostJournal;

import dev.unimute.host.HostLauncher;
import dev.unimute.host.StaticMemberPatch;
import dev.unimute.inject.patch.ForgeVanillaPatchTable;
import java.util.List;

/**
 * 装配点：把「往原版类里补成员」接到宿主的定义前机制上——**与 AT 同一个时机：装载器已构造、
 * 但任何原版类的字节还没被取过之前**。
 *
 * <p>为什么必须在这个时机：类一旦 {@code defineClass}，字节就定死了；AT 也一样只能在那之前改。
 * 两条产品入口（接缝 {@code HostLauncher} 与命令行 {@code LoaderMain}）都调这一个函数，
 * 「什么时候补」因此只有一处答案。
 *
 * <p><b>三道门禁，各自一句话</b>：①本次启动一个模组都没有 ⇒ 不装（补出来的成员没有消费者，且零模组对照要求
 * 原版类字节与游戏 jar 逐字节相同）；②带了模组但分发没带 donor 产物 ⇒ 不装 + 打一行说明（这条与
 * {@code HostClassLoader} 那条 {@code STATIC_MEMBER_PATCH_UNAVAILABLE} 门面缺口是同一件事的两个出口：一个给
 * 日志读者、一个给「本次加载我们放弃了什么」，都指向同一个码，**不许静默**——少装了的后果是模组撞
 * {@code NoSuchMethodError}，而报错指向模组自己）；③两者都在 ⇒ 装配并自证目标类清单。
 */
public final class HostPatches {

    private HostPatches() {}

    /**
     * 上游补丁层：需求 → 计划 → 装。
     *
     * <p>与 donor 那几道门禁分开：上游补丁里既有「补成员」（要 donor）也有「改 access 位」（不要 donor），
     * 拿 donor 在不在当门槛会把后者一起挡掉。零模组时不装（没有消费者，而且零模组对照要求原版类逐字节相同）。
     */
    /**
     * 「补丁表里的哪些成员这次真的有人需要」：按本次加载集合引用到的 {@code 类#成员} 判。
     *
     * <p>两套类名都要认：目标原版类那条是官方名（模组字节码里的写法），
     * 接口 default 那一条声明在 {@code net/minecraftforge/**} 上——那个包名不被重映射，模组里就是它本名。
     * 少认一种的后果是「该补的没补」，而症状是模组链接期 {@code NoSuchMethodError}、报错指向模组。
     */
    private static java.util.Set<String> demandedMemberKeys() {
        UpstreamPatchDemand.Plan plan = UpstreamPatchLayer.plan();
        java.util.Set<String> keys = new java.util.LinkedHashSet<>();
        for (dev.unimute.inject.patch.ForgeVanillaPatchTable.Entry entry
                : dev.unimute.inject.patch.ForgeVanillaPatchTable.entries()) {
            String official = entry.officialName().replace('.', '/');
            String declared = entry.declaredBy();
            for (dev.unimute.inject.patch.ClassPatchAppender.Member member : entry.members()) {
                if (plan.referencedMembers().contains(official + "#" + member.name())
                        || plan.referencedMembers().contains(declared + "#" + member.name())) {
                    keys.add(entry.targetClass() + "#" + member.name());
                }
            }
        }
        return keys;
    }

    private static void installUpstreamPlan(int modCount, java.util.List<java.nio.file.Path> modJars) {
        int rows = UpstreamPatchTable.entries().size();
        if (modCount == 0) {
            UpstreamPatchLayer.install(UpstreamPatchDemand.Plan.empty());
            HostJournal.out().println("UPSTREAM_PATCH plan entries=" + rows
                    + " demanded=0 note=本次启动没有模组：上游补丁一条都不应用，原版类按原样定义");
            return;
        }
        if (modJars.isEmpty()) {
            UpstreamPatchLayer.install(UpstreamPatchDemand.Plan.empty());
            HostJournal.out().println("UPSTREAM_PATCH plan entries=" + rows
                    + " demanded=0 note=这次装配没带制品路径：按「没人需要」处理，"
                    + "需要上游补丁的模组会在链接期撞 NoSuchMethodError");
            return;
        }
        UpstreamPatchLayer.install(UpstreamPatchDemand.plan(modJars));
    }

    /**
     * 装一次、只读。
     *
     * @param modCount 本次启动计划里的制品数。**0 ⇒ 一份补丁都不装**：补丁面的成员补的是「模组字节
     *        {@code invokevirtual} 到原版类」的那条调用，一个模组都没有时没有任何字节会调它们；而补丁一旦装上，
     *        原版类就不再是原版字节，零模组对照（{@code §3.2}：原版类字节与游戏 jar 逐字节相同）当场失效。
     *        <p>这条门禁与 {@link ForgePatchMembers#donorsBundled()} 是**两件事**，不许互相折：donor 回答
     *        「这次分发包里有没有补出来的成员字节」（发布产物永远带），本参数回答「这次启动有没有消费者」。
     *        零模组 + 带 donor 正是 2026-12-17 那次 {@code ClassFormatError: Arguments can't fit into locals}
     *        的入口条件：门禁只问 donor，于是零模组也把补丁装进了原版类。
     */
    /**
     * {@code getTickTime} 的语义差自证行（Captain 2026-12-17 批的 (a) 案）。
     *
     * <p>原版 {@code MinecraftServer} 只有<b>一个</b> {@code long[]} 计时数组，Forge 按维度拆成多份是它自己的
     * 结构；我们拿不到那份拆分，于是对**任何** {@code ResourceKey} 都返回同一个数组。语料 0 引用，
     * 玩家拿到可用数组比拿到异常有用——但这条差必须每次都打出来，不许静默。
     */
    @SuppressWarnings("unused")
    static String tickTimeScopeLine() {
        return "host-patch semantic member=getTickTime scope=all-dimensions"
                + " note=getTickTime 对所有维度返回同一份数组（原版没有按维度分开的计时）";
    }

    /**
     * 命令行入口的便捷形态：宿主类字节没交上来时按「一个目标类都没有」处理，并**说出来**（不静默装空表）。
     */
    public static void install(int modCount) {
        install(modCount, java.util.Map.of(), java.util.List.of());
    }

    /**
     * 装一次、只读（带宿主字节的那一档）。
     *
     * @param modCount 本次启动计划里的制品数，语义见 {@link #install(int)}
     * @param hostClasses 宿主类字节（内部名 → 装载时会被定义的那一份）。补丁面重建与 define 前装配都吃它：
     *        先按补丁表把「补丁后的宿主类」落成按内容寻址的产物、逐类写清补丁前后 sha，**再从产物里读回来**
     *        交给 define。产物只装补丁面的那几个类；整份客户端 jar 的重写视图归 L3 的索引产线，本处不另产一份。
     */
    public static void install(int modCount, java.util.Map<String, byte[]> hostClasses) {
        install(modCount, hostClasses, java.util.List.of());
    }

    /**
     * 同 {@link #install(int, java.util.Map)}，另外带上本次每件制品的 jar 路径。
     *
     * <p>路径是**上游补丁层的需求来源**：按字节码里的引用算出「谁需要哪条补丁」，没被需要的一条不应用
     * （{@code UpstreamPatchLayer#apply} 原样返回同一个数组）。不带路径的入口（命令行那一条）按
     * 「没人需要」处理，并打一行说明——静默当成「没人需要」与「我们没算」在日志里分不开。
     */
    public static void install(int modCount, java.util.Map<String, byte[]> hostClasses,
            java.util.List<java.nio.file.Path> modJars) {
        java.util.Objects.requireNonNull(hostClasses, "hostClasses");
        java.util.Objects.requireNonNull(modJars, "modJars");
        installUpstreamPlan(modCount, modJars);
        int tableRows = ForgeVanillaPatchTable.entries().size();
        if (modCount == 0) {
            // 与「没带 donor」分开报：两者都不装，但读者要能分清「没有消费者」与「分发漏了产物」。
            HostJournal.out().println("static-member-patch skipped reason=no-mods targets=0 table-rows=" + tableRows
                    + " note=本次启动没有模组：补丁面的成员没有消费者，原版类字节按原样定义"
                    + "（零模组对照要求与游戏 jar 逐字节相同）");
            // 仍然走一次空装配：表是静态的，第二次装配（同进程里再来一次启动）不能继承上一次的目标类。
            StaticMemberPatch.install(List.of());
            HostPatchDump.recordNone();
            return;
        }
        // 一次调用传两份：`StaticMemberPatch.install` 是整体替换表，分两次装会静默覆盖前一份。
        // 能力成员（`BlockEntity`/`Entity` 的 `getCapability`）与 donor 那份**同一次**装上：`patches` 为空
        // 时一条补丁都不装 ⇒ 原版类字节一字不改。上面两道门禁（零模组、无 donor）都走这条短路。
        // 代价写在 docs/known-gaps.md：无 donor 的 Forge 装载本来就在 patch 处带码拒绝，那里少这四个成员不是新增缺陷。
        java.util.List<StaticMemberPatch> patches = new java.util.ArrayList<>();
        if (!ForgePatchMembers.donorsBundled()) {
            // 缺口记录表只在这里记一条：装载器构造时还不知道装配点会做什么，那一侧报过就是假账。
            dev.unimute.host.HostClassLoader.reportStaticMemberPatchUnavailable();
            HostJournal.out().println("static-member-patch unavailable code=" + HostLauncher.STATIC_MEMBER_PATCH_UNAVAILABLE
                    + " table-rows=" + tableRows + " donors=absent"
                    + " note=表里有 " + tableRows + " 行要补，但本次分发没带 donor 产物"
                    + "（META-INF/unimute-patch-donors.properties 不在）：这些成员一个都不会长出来，"
                    + "需要它们的模组会在链接期撞 NoSuchMethodError");
            HostPatchDump.recordNone();
            return;
        }
        java.util.Set<String> demanded = demandedMemberKeys();
        if (demanded.isEmpty()) {
            // 「表里有行、但这次一个成员都没被引用」：一条都不补。与「分发漏了 donor」分开报。
            HostJournal.out().println("static-member-patch skipped reason=no-demanded-members table-rows=" + tableRows
                    + " note=本次加载集合里没有任何制品引用补丁表里的成员：一个成员都不补，原版类按原样定义");
            StaticMemberPatch.install(java.util.List.of());
            HostPatchDump.recordNone();
            return;
        }
        HostJournal.out().println("static-member-patch demanded rows=" + demanded.size()
                + "（补丁表 " + tableRows + " 行，只装被这些成员点名的行）");
        java.util.Optional<PatchedHostSurface.Built> surface = PatchedHostSurface.build(
                hostClasses::get, ForgePatchMembers.bundledDonors(), PatchedHostSurface.defaultDirectory(),
                demanded);
        if (surface.isEmpty()) {
            // 零作用也是事实：表里有行、宿主里一个目标类都没有（服务端制品就是这么长的），补丁一条都不装。
            HostJournal.out().println("static-member-patch skipped reason=no-target-classes-in-host"
                    + " classes=0 table-rows=" + tableRows
                    + " note=补丁表点名的类在这份宿主 jar 里一个都没有，补丁面没有可补的目标");
            StaticMemberPatch.install(java.util.List.of());
            HostPatchDump.recordNone();
            return;
        }
        // define 前的字节**从产物里取**（surface.forDonor 读的是重建好的 jar），不是现算现用现丢。
        patches.add(new ForgePatchMembers(donorClass -> surface.get().forDonor(donorClass), demanded));
        StaticMemberPatch.install(patches);
        HostJournal.out().println("static-member-patch installed classes=" + StaticMemberPatch.targetCount()
                + " table-rows=" + tableRows + " donors=present");
        // 语义差必须响亮：这条成员对所有维度返回同一份数组，与上游「按维度各一份」不同。
        // 不打印就是「静默的语义差」，比不做更糟；所以它跟 installed 那一行一起出现，由用例钉住文本。
        HostJournal.out().println(tickTimeScopeLine());
    }
}
