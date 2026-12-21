package dev.unimute.host.early;

import java.util.ArrayList;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Objects;
import java.util.Set;

/**
 * 最早介入的那条链：类定义**之前**就地改写字节。
 *
 * <p><b>Provenance</b>：形态取自 {@code MinecraftForge-1.20.x@732411cb
 * fmlloader/src/main/java/net/minecraftforge/fml/loading/FMLServiceProvider.java:80-83}（`transformers()`
 * 交出 coremod 的变压器）与 {@code modlauncher@10.2.4 cpw.mods.modlauncher.api.ITransformer}
 * （`transform(T, ITransformerVotingContext)` / `targets()` / `castVote(...)`）；发现侧取自
 * {@code .../moddiscovery/ModFileParser.java:58-76}（读 `META-INF/coremods.json`）。
 * <b>未抄上游实现体</b>：modlauncher 的投票与 `ITransformerVotingContext` 是它自己的类加载管线的产物，
 * 我们这边的「一次加载一个字节入口」不需要投票——这里按我们的结构重新定义协议（见下），
 * 只保留上游那三件事的顺序：**声明的目标 → 逐个改写 → 定义**。
 *
 * <h2>为什么协议长这样（内部化，而不是改名）</h2>
 * 上游 {@code ITransformer} 绑在 modlauncher 的 {@code ITransformerVotingContext} 上，投票结果决定
 * 「这一轮谁改写」。我们没有多轮、也没有服务层，只有 {@code HostClassLoader} 一个字节入口，所以：
 * <ul>
 *   <li>{@code targets()} 保留（上游语义：只改声明过的类）；</li>
 *   <li>投票换成**登记序**：{@link #install} 的顺序就是应用顺序，确定性由调用方给，不由哈希集给；</li>
 *   <li>失败语义按我们的口径：一个变压器抛出 ⇒ 记 {@link #THREW} 并**停用这一个**，其余继续，
 *       类照常定义。上游此时会让类加载失败；我们不把模组的补丁错误升成整次启动失败，
 *       但每一行都点名「哪个变压器、哪个类、什么异常」。</li>
 * </ul>
 */
public final class EarlyTransforms {

    /** 变压器抛出：模组/制品侧的改写缺陷，按模组级失败记账。 */
    public static final String THREW = "EARLY_TRANSFORM_THREW";

    /** 一个早期变压器。目标名用内部名（{@code net/minecraft/class_310}），与字节的写法一致。 */
    public interface Transformer {
        /** 台账与停用范围都按这个 id：同名两次登记是调用方的错，{@link #install} 直接拒绝。 */
        String id();

        /** 声明要改的类（内部名）。空集表示「不改任何类」——那不是通配。 */
        Set<String> targets();

        /** 改字节；不许返回 {@code null}（返回 null 视为「什么都不做」是静默降级的经典形态）。 */
        byte[] apply(String internalName, byte[] bytes);
    }

    private static final List<Transformer> TRANSFORMERS = new ArrayList<>();
    private static final List<String> EVIDENCE = new ArrayList<>();
    private static final Set<String> DISABLED = new LinkedHashSet<>();

    private EarlyTransforms() {}

    /**
     * 装一批变压器（按给定顺序应用，重复 id 直接拒绝）。
     *
     * <p>每次加载装一次：{@link #reset()} 由装配层在启动最开始调，避免同一个 JVM 里第二次启动
     * 沿用上一次的变压器（那会让「本次没人改过字节」这句话变成假的）。
     */
    public static void install(List<Transformer> transformers) {
        Objects.requireNonNull(transformers, "transformers");
        Set<String> seen = new LinkedHashSet<>();
        // 已经装过的那一批也是命名空间的一部分：只在新列表里查重，会让第二次 install 静默追加一个同名变压器，
        // 而「谁改了这类字节」从此永远查不清。
        for (Transformer known : TRANSFORMERS) {
            seen.add(known.id());
        }
        for (Transformer transformer : transformers) {
            Objects.requireNonNull(transformer, "transformer");
            if (transformer.id() == null || transformer.id().isBlank()) {
                throw new IllegalArgumentException("早期变压器的 id 不得为空：台账与停用范围都按它点名");
            }
            if (!seen.add(transformer.id())) {
                throw new IllegalArgumentException("早期变压器 id 重复: " + transformer.id()
                        + "（同名两个变压器会让「谁改了这类字节」永远查不清）");
            }
            TRANSFORMERS.add(transformer);
        }
        EVIDENCE.add("early-transform chain=installed count=" + TRANSFORMERS.size()
                + " ids=" + String.join(",", seen));
    }

    /** 本次启动的变压器条数。 */
    public static int size() {
        return TRANSFORMERS.size();
    }

    /**
     * 对一份字节跑完整条链。
     *
     * <p>没有变压器声明这个类时**原样返回同一个数组**（不是拷贝）：字节相等是「我们没动过」的证据，
     * 拷贝一份会让下游的引用比较失效，也会让「零作用」看起来像一次改写。
     *
     * @param internalName 内部名（{@code a/b/C}）
     * @param bytes        上游已经跑过 AT / 接口注入之后的那份字节
     */
    public static byte[] apply(String internalName, byte[] bytes) {
        Objects.requireNonNull(internalName, "internalName");
        Objects.requireNonNull(bytes, "bytes");
        if (TRANSFORMERS.isEmpty()) {
            return bytes;
        }
        byte[] current = bytes;
        int order = 0;
        for (Transformer transformer : TRANSFORMERS) {
            if (DISABLED.contains(transformer.id()) || !transformer.targets().contains(internalName)) {
                order++;
                continue;
            }
            int before = current.length;
            try {
                byte[] next = transformer.apply(internalName, current);
                if (next == null) {
                    throw new IllegalStateException("变压器返回了 null（那不是「不变」，是把字节丢了）");
                }
                current = next;
                EVIDENCE.add("early-transform order=" + order + " id=" + transformer.id()
                        + " class=" + internalName + " bytes=" + before + "->" + current.length);
            } catch (RuntimeException | LinkageError thrown) {
                reportDefect(transformer.id(), internalName, order, thrown);
            }
            order++;
        }
        return current;
    }

    /**
     * 失败汇：停用这个变压器 + 记一行带码的证据。
     *
     * <p>唯一的失败汇（SC008）：这个类里不许再出现第二个「记一条码 + 印一行」的名字，
     * 否则重写的人凭记忆写第二个名字时，一整条失败出路会被静默带走。
     */
    private static void reportDefect(String id, String internalName, int order, Throwable thrown) {
        DISABLED.add(id);
        EVIDENCE.add("early-transform order=" + order + " id=" + id
                + " class=" + internalName + " state=DISABLED code=" + THREW + " detail="
                + thrown.getClass().getName()
                + (thrown.getMessage() == null ? "" : ": " + thrown.getMessage()));
    }

    /** 本次启动的记录行（安装行 + 每次真实改写的行 + 停用行），顺序即发生顺序。 */
    public static List<String> evidenceLines() {
        return List.copyOf(EVIDENCE);
    }

    /** 本次启动被停用的变压器 id（抛出过的那些）。 */
    public static Set<String> disabled() {
        return Set.copyOf(DISABLED);
    }

    /** 装配最开始调：清空变压器与台账，跨启动不许串。 */
    public static void reset() {
        TRANSFORMERS.clear();
        EVIDENCE.clear();
        DISABLED.clear();
    }
}
