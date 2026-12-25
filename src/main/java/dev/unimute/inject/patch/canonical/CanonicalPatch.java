package dev.unimute.inject.patch.canonical;

import java.util.Optional;
import java.util.regex.Pattern;

/**
 * 一条规范补丁：按功能定义的一份补丁，同一行里同时带 Forge 与 NeoForge 两家的别名与模组侧参数。
 *
 * <p>合键（{@link #mergeKey()}）只由 MC 版本与原版坐标（类 / 成员 / 描述符 / 位置）决定，不含加载器；
 * 所以两家的别名落在同一个键上，说明它们是同一处补丁的两个名字，不是两条补丁。一个键在注入时只落一次。
 *
 * <p>表里的 {@code -} 表示该加载器没有这个别名（允许缺一列）；它不等于空串，也不等于「任意加载器」。
 */
public record CanonicalPatch(
        String functionId,
        String mcVersion,
        String targetClass,
        String targetMember,
        String targetDescriptor,
        String position,
        String hookSignature,
        Alias forge,
        Alias neoforge,
        String summary) {

    /** 表里表示「该加载器没有这一列」的占位符。 */
    public static final String ABSENT = "-";

    private static final Pattern FUNCTION_ID = Pattern.compile("[a-z][a-z0-9_]*(\\.[a-z][a-z0-9_]*)+");
    private static final Pattern MC_VERSION = Pattern.compile("\\d+\\.\\d+(\\.\\d+)?");
    private static final Pattern CLASS_NAME = Pattern.compile("[A-Za-z_$][\\w$]*(\\.[A-Za-z_$][\\w$]*)+");
    private static final Pattern POSITION = Pattern.compile("[A-Z][A-Z0-9_]*");

    /** 补丁来源加载器。两家都是输入格式，不是运行期主导。 */
    public enum Loader {
        FORGE,
        NEOFORGE
    }

    /**
     * 一家加载器的别名与模组侧参数。
     *
     * @param hook     上游钩子：{@code 类#方法(描述符)}，不含 {@code -}
     * @param modParam 模组怎么接：事件类 / 接口 / 回调，以及它在哪条事件总线上
     * @param evidence 来源证据：{@code <上游 patches 相对路径>:<行号>}，行号可 {@code sed -n} 复算
     */
    public record Alias(String hook, String modParam, String evidence) {
        public Alias {
            requireText(hook, "alias.hook");
            requireText(modParam, "alias.modParam");
            requireText(evidence, "alias.evidence");
            if (ABSENT.equals(hook) || ABSENT.equals(modParam) || ABSENT.equals(evidence)) {
                throw new IllegalArgumentException("别名三列要么全有、要么全缺（由 hook 列决定），不许半填：" + hook);
            }
        }
    }

    public CanonicalPatch {
        requireMatch(functionId, FUNCTION_ID, "functionId");
        requireMatch(mcVersion, MC_VERSION, "mcVersion");
        requireMatch(targetClass, CLASS_NAME, "targetClass");
        requireText(targetMember, "targetMember");
        requireText(targetDescriptor, "targetDescriptor");
        requireMatch(position, POSITION, "position");
        requireText(hookSignature, "hookSignature");
        requireText(summary, "summary");
        if (forge == null && neoforge == null) {
            throw new IllegalArgumentException(functionId + "@" + mcVersion
                    + " 两家别名都是空的：一条没有任何钩子的行不是补丁，只是描述");
        }
        if ("CLASS_DECL".equals(position) && !ABSENT.equals(targetMember)) {
            throw new IllegalArgumentException("CLASS_DECL 行的 target_member 必须是 -（类级坐标没有成员）：" + targetMember);
        }
    }

    /** 指定加载器的别名；那一列是 {@code -} 时为空。 */
    public Optional<Alias> alias(Loader loader) {
        return Optional.ofNullable(loader == Loader.FORGE ? forge : neoforge);
    }

    /**
     * 合键：同一 MC 版本、同一原版方法的同一位置只允许一条规范补丁。
     *
     * <p>不含加载器：两家别名共享同一个键，合并后只应用一次。
     */
    public String mergeKey() {
        return mcVersion + "|" + targetClass + "#" + targetMember + targetDescriptor + "@" + position;
    }

    private static void requireText(String value, String field) {
        if (value == null || value.isBlank()) {
            throw new IllegalArgumentException(field + " 不能为空");
        }
    }

    private static void requireMatch(String value, Pattern pattern, String field) {
        requireText(value, field);
        if (!pattern.matcher(value).matches()) {
            throw new IllegalArgumentException(field + " 形态不合法：" + value);
        }
    }
}
