package dev.unimute.inject;

import java.util.List;
import java.util.Map;
import java.util.Objects;

/**
 * 单个注解解析时可见的上下文：Mixin 类、处理器方法、{@code @Mixin} 声明的目标类与宿主方法清单。
 *
 * <p>目标类是 {@code @Mixin} 的整体声明，处理器注解对每个目标类各产出一条计划——Mixin 的语义是
 * 一个类针对全部 targets 生效，少给任何一个目标出计划都等于悄悄缩小了注入范围。
 */
record ParseContext(
        String mixinClass,
        String handlerName,
        String handlerDescriptor,
        List<String> targetClasses,
        TargetMethodInventory inventory,
        TargetNameTranslation translation) {

    ParseContext {
        mixinClass = Texts.require(mixinClass, "parseContext.mixinClass");
        handlerName = Texts.require(handlerName, "parseContext.handlerName");
        handlerDescriptor = Texts.require(handlerDescriptor, "parseContext.handlerDescriptor");
        targetClasses = List.copyOf(targetClasses);
        Objects.requireNonNull(inventory, "parseContext.inventory");
        Objects.requireNonNull(translation, "parseContext.translation");
    }

    /** 不带翻译的上下文：成员名按字面量核对，行为与没有翻译入口时逐字相同。 */
    ParseContext(String mixinClass, String handlerName, String handlerDescriptor, List<String> targetClasses,
            TargetMethodInventory inventory) {
        this(mixinClass, handlerName, handlerDescriptor, targetClasses, inventory, TargetNameTranslation.IDENTITY);
    }

    /** 混合类的内部名：refmap 的键就是它。 */
    String mixinClassInternal() {
        return mixinClass.replace('.', '/');
    }

    /**
     * 一个成员选择器在 {@code translatedTargetClass} 这个坐标系里的写法。
     *
     * <p>翻译器说不翻（空）时用原文——那是「这个名字两边同名」，不是「成员不存在」。
     */
    String memberSelector(String translatedTargetClass, String requestedMember) {
        return translation.translateMember(mixinClassInternal(), translatedTargetClass, requestedMember)
                .orElse(requestedMember);
    }

    /**
     * 把 {@code @At(target = "L…;name(desc)")} 的 owner 与成员一并翻到宿主命名空间。
     *
     * <p>为什么这一格也要翻：`@At` 的 target 是**另一条指令**（被调用的方法/字段），它和选择器一样写在
     * 制品的命名空间里——Forge 制品写 mojmap（`Lnet/minecraft/client/gui/widget/GridWidget;forEachChild(...)V`），
     * Fabric 制品写 intermediary。宿主字节里只有一套名字，不翻就一条都匹配不上，
     * 而落空会以 `AT_TARGET_NOT_FOUND` 之类的形状出现，读的人会去查模组的 `@At` 写错了没有。
     *
     * <p>三段一起给的形态才有 owner 可翻；解析不出来的字面量原样交回，由下游带码拒绝（那里才知道该报哪个码）。
     *
     * <p><b>落点一律经 {@link dev.unimute.inject.injectAt.AtTarget#parse} 造</b>，不直接调构造函数：
     * 后者对不合法的三段抛 {@link IllegalArgumentException}，而「制品写了一个我们不认识的落点」是
     * 正常输入，必须走拒绝码，不许变成装配期崩溃（真实事故：refmap 的整条字面量被当成成员名交到这里，
     * 崩在 {@code AtTarget.<init>}，stdout 一条拒绝行都没有）。
     */
    InjectionPoint hostAtTarget(InjectionPoint at, String translatedTargetClass) {
        return at.target()
                .flatMap(dev.unimute.inject.injectAt.AtTarget::parse)
                .map(parsed -> withAtTarget(at, translateAtTarget(parsed)))
                .orElse(at);
    }

    /**
     * 落点的三段翻译：先问「整条」，问不到再只换名字、描述符按原文保留。
     *
     * <p>为什么先问整条：制品 refmap 的一条值同时声明了 owner、名字与描述符（而且 owner 是<b>真实声明类</b>，
     * 与注解里写的那一层可能不同）。只换名字会把落点指到注解写的类上——落点还在、不报错，但一处都不匹配。
     */
    private dev.unimute.inject.injectAt.AtTarget translateAtTarget(dev.unimute.inject.injectAt.AtTarget parsed) {
        String owner = hostNamespaceOf(parsed.owner());
        return translation
                .translateAtTarget(mixinClassInternal(), owner, parsed.name(), parsed.descriptor())
                .or(() -> translation
                        .translateMemberName(mixinClassInternal(), owner, parsed.name(), parsed.descriptor())
                        .flatMap(name -> dev.unimute.inject.injectAt.AtTarget
                                .parse("L" + owner + ";" + name + parsed.descriptor())))
                .orElse(parsed);
    }

    private String hostNamespaceOf(String requestedOwner) {
        return switch (translation.translate(requestedOwner)) {
            case TargetNameTranslation.Outcome.Translated translated -> translated.internalName();
            case TargetNameTranslation.Outcome.ModOwnClass own -> own.internalName();
            case TargetNameTranslation.Outcome.NotInVersion absent -> requestedOwner;
            case TargetNameTranslation.Outcome.NotIndexed absent -> requestedOwner;
        };
    }

    private static InjectionPoint withAtTarget(InjectionPoint at, dev.unimute.inject.injectAt.AtTarget target) {
        return new InjectionPoint(at.kind(),
                java.util.Optional.of(target.describe()),
                at.ordinal(), at.shift(), at.shiftAmount(), at.opcode(), at.constant());
    }

    /** 裸名在宿主命名空间里的一组拼写；翻译器说不翻（空集）时就是制品原文。 */
    java.util.Set<String> bareNames(String translatedTargetClass, String requestedName) {
        java.util.Set<String> translated =
                translation.translateBareName(mixinClassInternal(), translatedTargetClass, requestedName);
        return translated.isEmpty() ? java.util.Set.of(requestedName) : translated;
    }

    /**
     * 成员名的翻译：命中就换名，未命中保留原文。描述符始终由调用方保留，翻译只换名字。
     */
    String memberName(String translatedTargetClass, String name, String descriptor) {
        return translation.translateMemberName(mixinClassInternal(), translatedTargetClass, name, descriptor)
                .orElse(name);
    }

    /** 名字与描述符分开给时的整串形态：{@code @Accessor} 是字段（{@code name:desc}），{@code @Invoker} 是方法。 */
    String memberSelector(String translatedTargetClass, String name, String descriptor) {
        return MemberSelectorText.selectorOf(memberName(translatedTargetClass, name, descriptor), descriptor);
    }

    /**
     * 拒绝里该带的目标类，<b>只在目标唯一时</b>。
     *
     * <p>不带目标类的拒绝到台账里就是一栏空串，读的人无法判断这条是「模组在自己的类上写坏了选择器」
     * 还是「这条压根打在 JDK 类上、我们本来就不改写」——后者该按平台目标跳过，而不是记成拒绝。
     * 多目标时留空：随便挑一个会让读的人以为是全部。
     */
    String soleTargetOrEmpty() {
        return targetClasses.size() == 1 ? targetClasses.get(0) : "";
    }

    /** 处理器方法成员，{@code name+descriptor}。 */
    String handlerMember() {
        return handlerName + handlerDescriptor;
    }
}
