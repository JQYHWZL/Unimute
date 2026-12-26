package dev.unimute.inject.extras;

import dev.unimute.inject.InjectionPoint;
import java.util.Objects;
import java.util.OptionalInt;

/**
 * 一条 MixinExtras 注入计划：在哪个目标类的哪个方法里、按哪个注入点、由哪个处理器承担、计数要求是什么。
 *
 * <p>与 {@code inject/InjectionPlan} 分开存而不是复用：那个记录带 {@code @Group}、{@code locals}、
 * {@code constant}、{@code declaredBy} 四维，全是别的注解族的维度，MixinExtras 七族一个都不用；
 * 复用就得给它们填占位值，而占位值在记录表上读起来像「作者写了」。
 *
 * @param mixinClass      声明这条注入的 Mixin 类（点分名）
 * @param kind            七族之一
 * @param handler         处理器 {@code name+descriptor}
 * @param targetClass     目标类（内部名）
 * @param methodName      目标方法名
 * @param methodDescriptor 目标方法描述符
 * @param selector        制品里写的选择器原文，用于记录表溯源
 * @param at              注入点；{@code @WrapMethod} 没有注入点，为空
 * @param require         注解的 {@code require}；没写时为空（上游缺省 -1 = 用配置值）
 * @param expect          注解的 {@code expect}；没写时为空
 * @param allow           注解的 {@code allow}；没写时为空（缺省 -1 = 不限）
 */
public record ExtrasPlan(
        String mixinClass,
        ExtrasKind kind,
        String handler,
        String targetClass,
        String methodName,
        String methodDescriptor,
        String selector,
        java.util.Optional<InjectionPoint> at,
        OptionalInt require,
        OptionalInt expect,
        OptionalInt allow,
        java.util.Optional<DescFilter> descFilter,
        java.util.Optional<dev.unimute.inject.arg.Slice> slice,
        java.util.Optional<DescPoint> descPoint) {

    /** 原 11 参构造兼容：不带 desc / slice 筛选。 */
    public ExtrasPlan(
            String mixinClass,
            ExtrasKind kind,
            String handler,
            String targetClass,
            String methodName,
            String methodDescriptor,
            String selector,
            java.util.Optional<InjectionPoint> at,
            OptionalInt require,
            OptionalInt expect,
            OptionalInt allow) {
        this(mixinClass, kind, handler, targetClass, methodName, methodDescriptor, selector, at,
                require, expect, allow, java.util.Optional.empty(), java.util.Optional.empty(),
                java.util.Optional.empty());
    }

    public ExtrasPlan {
        Objects.requireNonNull(mixinClass, "extrasPlan.mixinClass");
        Objects.requireNonNull(kind, "extrasPlan.kind");
        Objects.requireNonNull(handler, "extrasPlan.handler");
        Objects.requireNonNull(targetClass, "extrasPlan.targetClass");
        Objects.requireNonNull(methodName, "extrasPlan.methodName");
        Objects.requireNonNull(methodDescriptor, "extrasPlan.methodDescriptor");
        Objects.requireNonNull(selector, "extrasPlan.selector");
        Objects.requireNonNull(at, "extrasPlan.at");
        Objects.requireNonNull(require, "extrasPlan.require");
        Objects.requireNonNull(expect, "extrasPlan.expect");
        Objects.requireNonNull(allow, "extrasPlan.allow");
        descFilter = descFilter == null ? java.util.Optional.empty() : descFilter;
        descPoint = descPoint == null ? java.util.Optional.empty() : descPoint;
        if (descPoint.isPresent() && at.isPresent()) {
            throw new IllegalArgumentException("at 与 descPoint 不能同时非空（互斥定位路径）");
        }
        if (kind == ExtrasKind.WRAP_METHOD ? (at.isPresent() || descPoint.isPresent())
                : (at.isEmpty() && descPoint.isEmpty())) {
            // @WrapMethod 整方法接管，没有注入点；其余六族要么有普通注入点 at，要么有 descPoint。
            throw new IllegalArgumentException(kind + " 的注入点维度不对: at=" + at + ", descPoint=" + descPoint);
        }
        slice = slice == null ? java.util.Optional.empty() : slice;
    }

    /** 目标成员 {@code name+descriptor}，与记录表的成员格式一致。 */
    public String targetSelector() {
        return methodName + methodDescriptor;
    }

    /** 记录表里那一栏「注入点」的文本。 */
    public String atText() {
        String base = at.map(InjectionPoint::describe)
                .orElseGet(() -> descPoint.map(DescPoint::describe).orElse("<whole-method>"));
        if (descFilter.isPresent() && descPoint.isEmpty()) {
            base = base + " " + descFilter.get().describe();
        }
        if (slice.isPresent()) {
            base = base + " " + slice.get().describe();
        }
        return base;
    }

        /**
     * 由 {@code @At.desc}（而不是 {@code @At.target} 字面量）指定目标成员的注入点。
     *
     * <p>为什么不往 {@link InjectionPoint} 里塞合成 {@code target} 字符串：自研 {@code InjectionPoint}
     * 的紧凑构造器要求 {@code INVOKE/FIELD} 必须有 {@code target} 字面量，塞占位串会污染台账文本；
     * 单独建 {@code DescPoint} 能把作者写的 {@code kind}/{@code ordinal}/{@code shift}/{@code opcode}
     * 与 {@code DescFilter} 原样存下，与 {@code at} 互斥、只有一条定位路径。
     */
    public record DescPoint(
            dev.unimute.inject.AtKind kind,
            OptionalInt ordinal,
            java.util.Optional<dev.unimute.inject.AtShift> shift,
            OptionalInt shiftAmount,
            OptionalInt opcode,
            DescFilter filter) {

        public DescPoint {
            java.util.Objects.requireNonNull(kind, "descPoint.kind");
            java.util.Objects.requireNonNull(ordinal, "descPoint.ordinal");
            shift = shift == null ? java.util.Optional.empty() : shift;
            java.util.Objects.requireNonNull(shiftAmount, "descPoint.shiftAmount");
            java.util.Objects.requireNonNull(opcode, "descPoint.opcode");
            java.util.Objects.requireNonNull(filter, "descPoint.filter");
        }

        /** 位移条数（与 {@code InjectionPoint.shiftDelta()} 同口径）。 */
        public int shiftDelta() {
            return shift.map(value -> value.delta(shiftAmount.orElse(1))).orElse(0);
        }

        /** 台账文本：只写真实存在的判别条件，不伪造 target 字面量。 */
        public String describe() {
            StringBuilder text = new StringBuilder(kind.name());
            if (ordinal.isPresent()) {
                text.append(" ordinal=").append(ordinal.getAsInt());
            }
            if (shift.isPresent()) {
                text.append(" shift=").append(shift.get().name())
                        .append(" by=").append(shiftAmount.orElse(1));
            }
            if (opcode.isPresent()) {
                text.append(" opcode=").append(opcode.getAsInt());
            }
            return text.append(' ').append(filter.describe()).toString();
        }
    }

    /**
     * 上游 {@code @At.desc}（类型为 {@code @Desc}）解析出的成员筛选条件。
     *
     * <p>上游依据（mixin-0.8.5.jar {@code InjectionPointData.getTarget} 与 {@code DynamicSelectorDesc} 字节码）：
     * <ul>
     *   <li>{@code @At.target} 为空时才看 {@code desc}；{@code desc.id} 缺省为 {@code "at"}（忽略大小写），
     *       只有 {@code "at"} 才指当前注入点的目标成员（其它 id 属于动态选择器注册表，本包带码拒绝）。</li>
     *   <li>{@code owner}（{@code Class}）：默认 {@code void.class} 表示不限属主；{@code value}（字符串成员名）
     *       为空表示不限名字（上游 {@code Strings.emptyToNull}）。</li>
     *   <li>{@code args}/{@code ret}：写了 {@code ret} 就对字段比字段描述符、对方法比返回部分；
     *       写了 {@code args} 就对方法比参数列表；两者都没写则不限签名。每条约束写了就真筛，不静默丢弃。</li>
     * </ul>
     */
    public record DescFilter(
            java.util.Optional<String> ownerInternal,
            java.util.Optional<String> memberName,
            java.util.Optional<String> fieldDesc,
            java.util.Optional<java.util.List<String>> methodArgDescs,
            java.util.Optional<String> methodReturnDesc) {

        public DescFilter {
            ownerInternal = ownerInternal == null ? java.util.Optional.empty() : ownerInternal;
            memberName = memberName == null ? java.util.Optional.empty() : memberName;
            fieldDesc = fieldDesc == null ? java.util.Optional.empty() : fieldDesc;
            methodArgDescs = methodArgDescs.map(java.util.List::copyOf);
            methodReturnDesc = methodReturnDesc == null ? java.util.Optional.empty() : methodReturnDesc;
        }

        public boolean matchesMethod(org.objectweb.asm.tree.MethodInsnNode call) {
            if (ownerInternal.isPresent() && !ownerInternal.get().equals(call.owner)) {
                return false;
            }
            if (memberName.isPresent() && !memberName.get().equals(call.name)) {
                return false;
            }
            if (methodArgDescs.isPresent()) {
                org.objectweb.asm.Type[] actualArgs = org.objectweb.asm.Type.getArgumentTypes(call.desc);
                java.util.List<String> wanted = methodArgDescs.get();
                if (actualArgs.length != wanted.size()) {
                    return false;
                }
                for (int i = 0; i < actualArgs.length; i++) {
                    if (!actualArgs[i].getDescriptor().equals(wanted.get(i))) {
                        return false;
                    }
                }
            }
            if (methodReturnDesc.isPresent()
                    && !org.objectweb.asm.Type.getReturnType(call.desc).getDescriptor().equals(methodReturnDesc.get())) {
                return false;
            }
            return true;
        }

        public boolean matchesField(org.objectweb.asm.tree.FieldInsnNode field) {
            if (ownerInternal.isPresent() && !ownerInternal.get().equals(field.owner)) {
                return false;
            }
            if (memberName.isPresent() && !memberName.get().equals(field.name)) {
                return false;
            }
            return fieldDesc.map(desc -> desc.equals(field.desc)).orElse(true);
        }

        public String describe() {
            StringBuilder text = new StringBuilder("@Desc(");
            boolean comma = false;
            if (ownerInternal.isPresent()) {
                text.append("owner=L").append(ownerInternal.get()).append(';');
                comma = true;
            }
            if (memberName.isPresent()) {
                if (comma) {
                    text.append(", ");
                }
                text.append("value=\"").append(memberName.get()).append('"');
                comma = true;
            }
            if (fieldDesc.isPresent()) {
                if (comma) {
                    text.append(", ");
                }
                text.append("fieldType=").append(fieldDesc.get());
                comma = true;
            }
            if (methodArgDescs.isPresent() || methodReturnDesc.isPresent()) {
                if (comma) {
                    text.append(", ");
                }
                StringBuilder md = new StringBuilder("methodSig=(");
                methodArgDescs.ifPresent(list -> list.forEach(md::append));
                md.append(')').append(methodReturnDesc.orElse("*"));
                text.append(md);
            }
            return text.append(')').toString();
        }
    }

    /**
     * 选择器 {@code name(descriptor)} 的解析结果。
     *
     * <p>只接受带描述符的形态：{@code tick} 这种裸名在宿主里命中多条同名重载时，挑第一条会把注入
     * 静默挪到另一个成员上——落点还在、记录表还写 {@code APPLIED}，实际打在没人走的方法里。
     */
    public record Selector(String name, String descriptor) {

        public Selector {
            Objects.requireNonNull(name, "extras.selector.name");
            Objects.requireNonNull(descriptor, "extras.selector.descriptor");
        }

        /** 解析 {@code name(desc)}；形态不成立时返回空（调用方带码拒绝）。 */
        public static java.util.Optional<Selector> parse(String text) {
            if (text == null) {
                return java.util.Optional.empty();
            }
            String trimmed = text.trim();
            int paren = trimmed.indexOf('(');
            if (paren <= 0 || trimmed.indexOf(')', paren) < 0) {
                return java.util.Optional.empty();
            }
            String name = trimmed.substring(0, paren);
            String descriptor = trimmed.substring(paren);
            return ExtrasDescriptors.isMethodDescriptor(descriptor)
                    ? java.util.Optional.of(new Selector(name, descriptor))
                    : java.util.Optional.empty();
        }
    }
}
