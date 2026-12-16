package net.fabricmc.loader.language;

import java.io.IOException;

/**
 * 上游 {@code fabric-loader 0.15.11} 的 {@code net.fabricmc.loader.language.LanguageAdapter}（旧包名一族，
 * 上游自己标了 {@code @Deprecated}）。
 * upstream: fabric-loader 0.15.11 net/fabricmc/loader/language/LanguageAdapter.java（default 方法返回 null 就是上游契约）
 *
 * <p><b>依据</b>：{@code fabric-loader-0.15.11-sources.jar} 里同名文件逐行对照（jar sha256 见
 * {@code tools/classgate/upstream/manifest.tsv} 的 {@code fabric-loader-0.15.11} 行）。真实的 1.20.1 制品
 * 仍按这个包名链接：{@code fabric-language-kotlin-1.14.2+kotlin.2.4.21.jar} 引用了
 * {@code LanguageAdapter} 与 {@code LanguageAdapter$Options}
 * （{@code tools/classgate/workorders/shims-to-fill.tsv} 的 P0 行）。名字里的 {@code loader.language}
 * 与新版 {@code loader.api} 是两个<b>不同</b>的类型，不能互相顶替。
 *
 * <h2>逐成员：做了 / 没做</h2>
 * <ul>
 *   <li>{@link #createInstance(String, Options)}：实现，default 方法照抄上游——先请
 *       {@link JavaLanguageAdapter#getClass(String, Options)} 取类，取到才往下走；取不到返回 {@code null}
 *       （上游就是返回 {@code null}，不是抛；模组侧按 null 分支走）。{@link IOException} 折成
 *       {@link LanguageAdapterException}，消息原文 {@code "I/O error!"}。
 *       <p><b>为什么「取不到类就返回 {@code null}」不改写成抛异常／{@link java.util.Optional}</b>：
 *       上游方法签名是「返回 {@code Object}」，对「这个类在当前环境不适用」的答复就是 {@code null}；
 *       {@code fabric-language-kotlin} 这类模组正是按 {@code null} 分支走的。改成抛异常会把「本该跳过」
 *       变成「崩溃」，改成 {@code Optional} 则是改上游契约（调用方的字节码按 {@code Object} 调）。
 *       所以保留上游原样的返回，并按仓库既有的垫片范围豁免登记（{@code check/RuleScanner#shimExempt}，
 *       凭据是本类 javadoc 的 {@code upstream:} 行）。</li>
 *   <li>{@link #createInstance(Class, Options)}：抽象，由实现方给（上游同样只有声明）。</li>
 *   <li>{@link Options#getMissingSuperclassBehavior()}：实现，返回字段值；字段没有 setter——上游只允许
 *       经 {@link Options.Builder} 设置，这里照抄这个约束（多一个 setter 会让模组按上游不存在的能力分支）。</li>
 *   <li>{@link Options.Builder}：实现，{@code private} 构造 + 静态 {@code create()}，方法名
 *       {@code missingSuperclassBehaviour}（英式拼写，<b>上游原文如此</b>，改成 {@code Behavior} 就是
 *       运行期 {@code NoSuchMethodError}）。</li>
 *   <li>{@link MissingSuperclassBehavior}：实现，常量 {@code RETURN_NULL}、{@code CRASH}，顺序照上游
 *       （{@code ordinal()} 对模组可见）。</li>
 * </ul>
 */
@Deprecated
public interface LanguageAdapter {

    /** 父类缺失时的行为。上游顺序：{@code RETURN_NULL} 先，{@code CRASH} 后。 */
    enum MissingSuperclassBehavior {
        /** 返回 {@code null}，让调用方跳过。 */
        RETURN_NULL,
        /** 抛 {@link ClassNotFoundException}。 */
        CRASH
    }

    /** 按类名的默认实现：先取类，取到再交给 {@link #createInstance(Class, Options)}。 */
    default Object createInstance(String classString, Options options) throws ClassNotFoundException, LanguageAdapterException {
        try {
            Class<?> c = JavaLanguageAdapter.getClass(classString, options);

            if (c != null) {
                return createInstance(c, options);
            } else {
                return null;
            }
        } catch (IOException e) {
            throw new LanguageAdapterException("I/O error!", e);
        }
    }

    Object createInstance(Class<?> baseClass, Options options) throws LanguageAdapterException;

    /** 适配器选项；只有 {@link Builder} 能写。 */
    class Options {
        private MissingSuperclassBehavior missingSuperclassBehavior;

        public MissingSuperclassBehavior getMissingSuperclassBehavior() {
            return missingSuperclassBehavior;
        }

        /** 选项构造器。上游是 {@code private} 构造 + {@code create()}，照抄。 */
        public static class Builder {
            private final Options options;

            private Builder() {
                options = new Options();
            }

            public static Builder create() {
                return new Builder();
            }

            public Builder missingSuperclassBehaviour(MissingSuperclassBehavior value) {
                options.missingSuperclassBehavior = value;
                return this;
            }

            public Options build() {
                return options;
            }
        }
    }
}
