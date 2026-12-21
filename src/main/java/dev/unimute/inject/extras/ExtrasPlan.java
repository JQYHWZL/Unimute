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
        OptionalInt allow) {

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
        if (kind == ExtrasKind.WRAP_METHOD ? at.isPresent() : at.isEmpty()) {
            // @WrapMethod 整方法接管，没有注入点；其余六族的注入点是计划的一部分，缺了就没有落点。
            throw new IllegalArgumentException(kind + " 的注入点维度不对: " + at);
        }
    }

    /** 目标成员 {@code name+descriptor}，与记录表的成员格式一致。 */
    public String targetSelector() {
        return methodName + methodDescriptor;
    }

    /** 记录表里那一栏「注入点」的文本。 */
    public String atText() {
        return at.map(InjectionPoint::describe).orElse("<whole-method>");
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
