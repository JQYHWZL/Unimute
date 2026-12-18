package dev.unimute.versions;

import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

/**
 * 「这一份身份该看哪个桶」的<b>唯一</b>判断：{@code Versions} 与 {@code host/LoaderIdentity} 都调它，
 * {@code preflight/host} 的 {@code VersionBucket} 只负责把契约读出来再交给这里——同一个版本键不许两处各解释一次。
 *
 * <p>为什么需要桶：矩阵在 1.21.1 沙箱里跑 1.21.1 制品，我们却答 {@code minecraft=1.20.1}，于是
 * {@code TARGET_VERSION_MISMATCH}——结局对，债在「身份表没有桶维度」。
 *
 * <p>四条读取规则（顺序固定，不依赖遍历顺序）：
 * <ol>
 *   <li>{@code buckets[T]} 存在 → 用它；</li>
 *   <li>不存在 → <b>只有当顶层 {@code identities.minecraft == T}</b> 时才用默认桶
 *       （这条让 1.20.1 行为逐字不变）；</li>
 *   <li>都不满足 → 缺桶，消息里必须点名 {@code 现有桶=[…]}（排序后）；</li>
 *   <li>一律<b>按声明键精确取值</b>，不取「第一个命中」——两个桶在文件里的顺序对调，答案必须相同。</li>
 * </ol>
 */
public final class BucketSelection {

    /** 默认桶的名字（顶层 {@code identities}）：日志与消息里就用这个词，不再另起一个称呼。 */
    public static final String DEFAULT_BUCKET = "default";

    /** 一次选桶的结局。 */
    public sealed interface Answer {

        /**
         * 选到了。
         *
         * @param bucket     桶名；默认桶是 {@link #DEFAULT_BUCKET}
         * @param identities 这个桶里的身份 → 版本
         */
        record Selected(String bucket, Map<String, String> identities) implements Answer {
            public Selected {
                identities = Map.copyOf(identities);
            }
        }

        /**
         * 没有这个版本的桶。
         *
         * @param target   请求的目标版本
         * @param existing 契约里现有的桶名（<b>排序后</b>），直接进用户可见的消息
         */
        record Missing(String target, List<String> existing) implements Answer {
            public Missing {
                existing = List.copyOf(existing);
            }
        }
    }

    private BucketSelection() {}

    /**
     * 按目标版本选桶。
     *
     * @param target            目标版本 T（由「制品声明 + 沙箱版本」定，不由这里推导）
     * @param defaultIdentities 顶层 {@code identities}（默认桶）
     * @param buckets           {@code buckets}：桶名 → 该桶的 identities
     */
    public static Answer select(
            String target, Map<String, String> defaultIdentities, Map<String, Map<String, String>> buckets) {
        Map<String, Map<String, String>> declared = new LinkedHashMap<>(buckets);
        Map<String, String> exact = declared.get(target);
        if (exact != null) {
            return new Answer.Selected(target, exact);
        }
        // 默认桶只在「它就是目标版本」时兜底：这条是 1.20.1 行为逐字不变的依据。
        if (target.equals(defaultIdentities.get("minecraft"))) {
            return new Answer.Selected(DEFAULT_BUCKET, defaultIdentities);
        }
        List<String> existing = new ArrayList<>(declared.keySet());
        java.util.Collections.sort(existing);
        return new Answer.Missing(target, existing);
    }

    /**
     * 缺桶时的用户可见消息：<b>必须点名现有桶</b>，否则读的人无法判断是「我们没配」还是「配错了名字」。
     */
    public static String refusalMessage(Answer.Missing missing) {
        return "没有 " + missing.target() + " 的桶，现有桶=" + missing.existing();
    }
}
