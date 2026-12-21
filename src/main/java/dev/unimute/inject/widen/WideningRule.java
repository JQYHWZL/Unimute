package dev.unimute.inject.widen;

import java.util.Objects;
import java.util.Set;

/**
 * 一条「放宽宿主类可见性」的规则，<b>已经被格式前端解析并投影到宿主命名空间</b>。
 *
 * <h2>为什么两种格式共用这一种形状</h2>
 *
 * <p>Fabric 的 access widener（{@code .accesswidener}）与 Forge / NeoForge 的 access transformer
 * （{@code META-INF/accesstransformer.cfg}）语义上几乎一致：都点名「某个类或某个成员」，都只放宽不收紧，
 * 同一目标被多条声明要求时取最宽的那一条。差别只在**文本语法**与**目标命名空间**。所以字节改写只有一份实现
 * （{@link WideningPlan}），两个格式各出一个前端把原文翻成这个记录——而不是各写一套 ASM 访问器，
 * 那种写法迟早出现「AT 放宽了、AW 没放宽」这类只有特定制品才撞得到的分叉。
 *
 * @param frontend   这条规则来自哪个格式前端：只用于把命中事实回送给产它的那一侧记录
 * @param id         前端内部的序号（AW 是声明下标、AT 是规则序号），回送事实时用它定位原文
 * @param target     目标种类：类 / 字段 / 方法
 * @param names      成员名（AW 的中间名与 AT 的后备名可能不止一个）；类级规则为空集
 * @param descriptor 目标描述符；空串表示「不按描述符筛选」（AT 老写法常见，AW 的类级条目也是）
 * @param visibility 要求的可见性档位；{@code null} 表示这条规则只动 {@code final}
 * @param finalMode  {@code final} 位怎么动：保持 / 去掉 / 加上
 * @param source      原文位置（制品内的文件、行号或声明序号），自证行靠它指回原文
 * @param raw         原文（去掉注释后的那一行），出问题时贴的就是它
 * @param transitive  AW 的 {@code transitive-*} 声明：应用层与普通声明同效，只在记录里单独计数
 */
public record WideningRule(
        Frontend frontend,
        int id,
        Target target,
        Set<String> names,
        String descriptor,
        Visibility visibility,
        Final finalMode,
        String source,
        String raw,
        boolean transitive) {

    /** 规则来自哪个格式前端。 */
    public enum Frontend {

        /** {@code META-INF/accesstransformer.cfg}（Forge / NeoForge）。 */
        ACCESS_TRANSFORMER("access-transform"),

        /** {@code *.accesswidener}（Fabric）。 */
        ACCESS_WIDENER("access-widener");

        private final String component;

        Frontend(String component) {
            this.component = component;
        }

        /** 自证行的组件名：两种格式各自的行首，读日志的人一眼能分出是哪一份声明落的地。 */
        public String component() {
            return component;
        }
    }

    /** 规则指向的字节形态。 */
    public enum Target {
        CLASS,
        FIELD,
        METHOD
    }

    /**
     * 可见性四档，<b>顺序即宽窄</b>：同一目标被多条规则要求不同档位时，宽的那个胜（上游行为）。
     *
     * <p>{@code DEFAULT}（包内可见）比 {@code PRIVATE} 宽：包内可见至少允许同包访问。这与
     * {@code AccessTransformerRule.AccessLevel} 的排序逐档一致，两边不会各说各话。
     */
    public enum Visibility {
        PRIVATE,
        DEFAULT,
        PROTECTED,
        PUBLIC;

        public int rank() {
            return ordinal();
        }

        /** 字节里的 access 位 → 这一档；{@code default} 就是三个可见性位都没设。 */
        public static Visibility of(int access) {
            if ((access & 0x0001) != 0) {
                return PUBLIC;
            }
            if ((access & 0x0004) != 0) {
                return PROTECTED;
            }
            if ((access & 0x0002) != 0) {
                return PRIVATE;
            }
            return DEFAULT;
        }

        /** 自证行里的词：与 cfg / aw 里能写的词一一对应。 */
        public String word() {
            return name().toLowerCase(java.util.Locale.ROOT);
        }
    }

    /** {@code final} 位：没写后缀就不动这一位（{@code public} 不等于「顺手清 final」）。 */
    public enum Final {
        KEEP,
        REMOVE,
        ADD
    }

    public WideningRule {
        Objects.requireNonNull(frontend, "widening.frontend");
        Objects.requireNonNull(target, "widening.target");
        Objects.requireNonNull(finalMode, "widening.finalMode");
        Objects.requireNonNull(source, "widening.source");
        Objects.requireNonNull(raw, "widening.raw");
        names = Set.copyOf(names);
        if (target == Target.CLASS && !names.isEmpty()) {
            throw new IllegalArgumentException("类级规则不该带成员名：" + raw);
        }
        if (target != Target.CLASS && names.isEmpty()) {
            throw new IllegalArgumentException("成员级规则没有成员名：" + raw);
        }
        if (descriptor == null) {
            throw new IllegalArgumentException("描述符必须是空串而不是 null（空串 = 不按描述符筛选）：" + raw);
        }
    }

    /** 这条规则要不要动 {@code final} 位。 */
    public boolean touchesFinal() {
        return finalMode != Final.KEEP;
    }

    /**
     * 这条规则是否点名了某个成员。
     *
     * <p>{@code descriptor} 为空时只按名字匹配——这是 AT 老写法的常态，也是 AW 类级条目的形态；
     * 写了描述符就必须整条相等，否则同一个类里的同名重载会被一起改掉。
     */
    public boolean coversMember(String name, String memberDescriptor) {
        if (target == Target.CLASS || !names.contains(name)) {
            return false;
        }
        return descriptor.isEmpty() || descriptor.equals(memberDescriptor);
    }

    /** 记录用的身份：前端 + 该前端内部的序号在同一份计划里唯一。 */
    public String key() {
        return frontend.name() + "#" + id;
    }
}
