package dev.unimute.host;

import dev.unimute.inject.widen.WideningChain;
import java.util.concurrent.atomic.AtomicBoolean;

/**
 * 宿主类字节的**唯一**补丁流水线：放宽（AT ∪ AW）→ 类级 access 白名单 → 静态成员补丁 → 接口注入。
 *
 * <h2>为什么必须要这一个类</h2>
 *
 * <p>同一批类有两条产出路径：构建期生成**编译视图**（{@code CompileView}，javac 拿它编我们的垫片）与运行期
 * 定义宿主类（{@code HostClassLoader}）。此前两条路各写一遍步骤：编译视图只跑 AT（还有 AW），
 * 而「摘 {@code Ingredient} 的 final」「补成员」「补接口」只在运行期那一条上。后果是
 * **编译期编不过**：{@code class Ingredient extends class_1856} 在 javac 眼里仍是一个 final 类，
 * 而运行期它其实已经可以继承——两套视图各自都对，合起来互相拆台。
 *
 * <p>所以这里只留一份**次序**，两边都调它：谁改动这一步的语义，两条路径同时改，不存在「只改了一边」。
 * 次序本身也是判据：白名单摘位必须在静态成员补丁之前（补丁那一步可能依赖类已不是 abstract），
 * 接口注入在最后（它只加接口名，改完就进 JVM）。
 *
 * <h2>两边读的是同一份规则</h2>
 *
 * <p>规则来源不分叉：放宽来自 {@link WideningChain}（AT 与 AW 合并后的那份计划），类级摘位来自
 * {@link ClassTransforms} 的静态白名单，静态成员来自 {@link StaticMemberPatch} 装好的补丁表，
 * 接口来自 {@link InterfaceInjection} 的表。编译视图那一侧由 {@link CompileView} 在生成前装同一批规则，
 * 所以「同一个类在两边落出同一组 access 位与同一份成员集合」是这份实现的定义，而不是两条实现碰巧一致。
 */
final class ViewPatches {

    /**
     * 「某个类型在这个视图里取不取得到」：换超类要用它。
     *
     * <p>两套视图的视野不同（运行期是宿主加载器，构建期是源 jar + 索引），所以它由调用方回答，
     * 而**不是**在流水线里各判一次：编译视图换成取不到的超类同样会编不过，判据必须一致。
     */
    interface Resolution {

        boolean resolvable(String internalName);

        /**
         * 这个**接口**在我们的视图里取不取得到（接口注入要用它）。
         *
         * <p>与 {@link #resolvable} 分开：换超类取不到是硬失败（带码拒绝），而补接口取不到是我们少一个
         * 垫片实现——那一行跳过并留痕，不让整次构建/启动停在一个我们还没写的类上。
         */
        default boolean resolvableInterface(String internalName) {
            return resolvable(internalName);
        }

        /**
         * 换超类取不到时是不是硬失败。
         *
         * <p>运行期是（延迟解析会把 {@code NoSuchMethodError} 推到第一次实例化，栈还在我们换的构造器上）；
         * 构建期否——编译视图的消费者是 javac，它只看得到本进程 classpath，父类不在那儿时写进去等于让
         * 所有引用这个类的源码编不过。两档由调用方表态，不在流水线里二选一。
         */
        default boolean strictSuperReplacement() {
            return true;
        }
    }

    /** 流水线的次序（逐行打进两边的日志：读的人据此核对「两条路是不是同一条」）。 */
    static final String ORDER = "upstream-patches→upstream-at→widening→class-transforms→static-members→interfaces";

    private static final AtomicBoolean ORDER_REPORTED = new AtomicBoolean();

    private ViewPatches() {}

    /**
     * 把一条流水线应用到一份宿主类字节上。
     *
     * <p>没有命中任何一步时返回<b>同一个数组</b>：调用方据此区分「改了」与「没改」，
     * 也保证没被点名的类一个字节不动。
     */
    static byte[] apply(String internalName, byte[] bytes, Resolution resolution) {
        reportOrder();
        // 第一步是上游补丁：只应用「这次加载真的有人需要」的那几条（没人需要时返回同一个数组）。
        // 放在放宽之前，是为了让「我们改了什么」在日志里归属清楚——AT 那一步不动已经改好的位。
        byte[] current = dev.unimute.host.patch.UpstreamPatchLayer.apply(internalName, bytes);
        // 按需的 AT 附加行（上游比我们多的那 61 条）：没被制品引用的那几条连计划都进不来。
        current = UpstreamWidening.apply(internalName, current);
        current = WideningChain.apply(internalName, current);
        current = ClassTransforms.apply(internalName, current);
        current = StaticMemberPatch.apply(internalName, current);
        return InterfaceInjection.apply(
                internalName,
                current,
                resolution::resolvable,
                resolution::resolvableInterface,
                resolution.strictSuperReplacement());
    }

    /** 这一步改的只是类/成员的可见性与 {@code final}：不变式「除访问位外逐字节相同」对它们成立。 */
    static byte[] applyAccessOnly(String internalName, byte[] bytes) {
        // 编译视图也走同一批规则，但只做「改 access 位」的那一半：这条路的调用方要求
        // 「除访问位外逐字节相同」，补成员会破坏它。顺序与 apply 一致（上游补丁 → 按需 AT → 放宽 → 摘位）。
        byte[] current = dev.unimute.host.patch.UpstreamPatchLayer.applyAccessOnly(internalName, bytes);
        current = UpstreamWidening.apply(internalName, current);
        current = WideningChain.apply(internalName, current);
        return ClassTransforms.apply(internalName, current);
    }

    /** 一步一行，进程里只打一次：{@code order=} 是两条路对齐的唯一可读凭据。 */
    static void reportOrder() {
        if (ORDER_REPORTED.compareAndSet(false, true)) {
            HostJournal.out().println("view-patches order=" + ORDER
                    + "（编译视图与运行期视图共用这一份次序；两套视图对同一批类必须落出同一组 access 位与成员）");
        }
    }
}
