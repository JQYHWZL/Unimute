package dev.unimute.host.patch;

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
 * <p><b>没有 donor 产物时的处置</b>：不装补丁，并打一行说明。这一行与
 * {@code HostClassLoader} 那条 {@code STATIC_MEMBER_PATCH_UNAVAILABLE} 门面缺口是同一件事的两个出口
 * （一个给日志读者、一个给「本次加载我们放弃了什么」），都指向同一个码。**不许静默**：
 * 少装了的后果是模组撞 {@code NoSuchMethodError}，而报错指向模组自己。
 */
public final class HostPatches {

    private HostPatches() {}

    /** 装一次、只读。没有 donor 产物时什么都不装，只留一行说明。 */
    public static void install() {
        int tableRows = ForgeVanillaPatchTable.entries().size();
        // 一次调用传两份：`StaticMemberPatch.install` 是整体替换表，分两次装会静默覆盖前一份。
        // 能力成员（`BlockEntity`/`Entity` 的 `getCapability`）**也放在 donor 分支里**：零模组/无 donor 时
        // `patches` 为空 ⇒ 原版类字节一字不改（§3.2 由构造保证，不依赖调用点记得短路）。
        // 代价写在 docs/known-gaps.md：无 donor 的 Forge 装载本来就在 patch 处带码拒绝，那里少这四个成员不是新增缺陷。
        java.util.List<StaticMemberPatch> patches = new java.util.ArrayList<>();
        if (!ForgePatchMembers.donorsBundled()) {
            // 缺口台账只在这里记一条：装载器构造时还不知道装配点会做什么，那一侧报过就是假账。
            dev.unimute.host.HostClassLoader.reportStaticMemberPatchUnavailable();
            System.out.println("static-member-patch unavailable code=" + HostLauncher.STATIC_MEMBER_PATCH_UNAVAILABLE
                    + " table-rows=" + tableRows + " donors=absent"
                    + " note=表里有 " + tableRows + " 行要补，但本次分发没带 donor 产物"
                    + "（META-INF/unimute-patch-donors.properties 不在）：这些成员一个都不会长出来，"
                    + "需要它们的模组会在链接期撞 NoSuchMethodError");
            return;
        }
        patches.add(new ForgeCapabilityMembers());
        patches.add(new ForgePatchMembers(ForgePatchMembers.bundledDonors()));
        StaticMemberPatch.install(patches);
        System.out.println("static-member-patch installed classes=" + StaticMemberPatch.targetCount()
                + " table-rows=" + tableRows + " donors=present");
    }
}
