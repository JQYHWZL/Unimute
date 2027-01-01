package dev.unimute.convert;

import dev.unimute.ir.UmIr;
import java.util.List;
import java.util.Optional;

/**
 * 源侧成员名 → 宿主命名空间成员名的唯一收口：{@code @Accessor}/{@code @Invoker} 的目标与
 * {@code @At(target = …)} 的落点<b>调的是同一个方法</b>（{@link RefMap#translateMember}）。
 *
 * <p>为什么必须是同一处：这两类名字都写在模组源码的命名空间里，翻不出来时下游的症状一模一样
 * （{@code ACCESSOR_FIELD_ABSENT}、{@code MERGE_SHADOW_MEMBER_ABSENT}、注入落点解析不到），
 * 而它们在本仓的三条转换路径（Fabric / Forge / NeoForge）里各有一份循环。收口在这里，
 * 「两处翻译口径不一致」就不会再靠人工比对三条循环来发现。
 *
 * <p><b>翻不到时不在这里记待办、也不在这里拒绝</b>：refmap 只是第一顺位的表，不是唯一的表——
 * 宿主索引的 mojmap↔intermediary 投影与 SRG 投影在注入期还会再试一次（{@code HostNamespaceTranslation}），
 * 那里才掌握「这个名字到底能不能落到本次宿主上」的全部依据。在转换期把「我这张表里没有」写成
 * 未承载声明，等于替下游宣布它翻不出来：真实语料里 touhoulittlemaid 的 {@code @Accessor("closeSound")}
 * 所在的混合类压根没有 refmap 表，照此记录会把一件正常 Forge 制品按 CLS-006 整件拒掉
 * （CI run 50285844732）。三条结局仍然分开，只是「没翻到」的可见性交给注入期那行
 * {@code injection bare-projection requested=… projected=… not-covered=…}——那里能分清「没走到 / 表空 / 键形态不对」。
 */
public final class MixinMemberTranslation {

    /**
     * 一处翻译结局。
     *
     * @param ownerInternal 落点所属类（内部名）：翻到时是映射表声明的真实声明类，否则是调用方给的那个
     * @param member        交给下游的名字：翻到时是运行期名字，否则原样保留
     */
    public record Outcome(String ownerInternal, String member) {}

    /** {@code @At} 里 target 确实是一个成员的种类：{@code JUMP}/{@code CONSTANT} 的 target 是枚举名与字面量。 */
    private static final java.util.Set<UmIr.SliceAtKind> MEMBER_TARGETS = java.util.EnumSet.of(
            UmIr.SliceAtKind.INVOKE, UmIr.SliceAtKind.FIELD, UmIr.SliceAtKind.NEW, UmIr.SliceAtKind.INSTANTIATE);

    private MixinMemberTranslation() {}

    /**
     * 翻一个选择器。已经是 intermediary 形态的名字不再翻译：制品这样写就是对的，翻一次反而会把它挪走。
     *
     * @param mixinInternal 混合类（refmap 的键）
     * @param ownerInternal {@code @Mixin} 落到的目标类（内部名），表里没写 owner 时用它
     * @param selector      源侧选择器，可带声明类（{@code Lowner;member(descriptor)}）
     */
    public static Outcome translate(RefMap refMap, String mixinInternal, String ownerInternal, String selector) {
        Optional<MemberNamespace.QualifiedSelector> qualified = MemberNamespace.parseQualified(selector);
        String owner = qualified.map(MemberNamespace.QualifiedSelector::owner).orElse(ownerInternal);
        String member = qualified.map(MemberNamespace.QualifiedSelector::member).orElse(selector);
        if (MemberNamespace.classify(member, List.of()) == MemberNamespace.INTERMEDIARY) {
            return new Outcome(owner, selector);
        }
        // 三态在这里分流：只有翻到的那一态改写名字与 owner；同名多条（不猜）与表里没有（视野不够）
        // 都原样下发，交给注入期的投影再试一次——在那里「翻不出来」才有完整依据，也才有可见的记录行。
        if (refMap.translateMember(mixinInternal, owner, member) instanceof RefMap.MemberTranslation.Translated translated) {
            String renamed = qualified.isPresent()
                    ? "L" + translated.ownerInternal() + ";" + translated.member()
                    : translated.member();
            return new Outcome(translated.ownerInternal(), renamed);
        }
        return new Outcome(owner, selector);
    }

    /**
     * 把 {@code @Slice} 两端的成员落点各翻一次；{@code JUMP}/{@code CONSTANT} 与写坏的端点原样留下
     * （写坏的端点由既有拒绝路径处理，这里不改它的形态）。
     */
    public static UmIr.Slice translateSlice(
            RefMap refMap, String mixinInternal, String ownerInternal, UmIr.Slice slice) {
        return Optional.ofNullable(slice)
                .map(window -> new UmIr.Slice(
                        translateAt(refMap, mixinInternal, ownerInternal, window.from()),
                        translateAt(refMap, mixinInternal, ownerInternal, window.to())))
                .orElse(null);
    }

    private static UmIr.SliceAt translateAt(
            RefMap refMap, String mixinInternal, String ownerInternal, UmIr.SliceAt at) {
        return Optional.ofNullable(at)
                .filter(endpoint -> MEMBER_TARGETS.contains(endpoint.kind()))
                .filter(endpoint -> endpoint.target() != null && !endpoint.target().isBlank())
                .map(endpoint -> renameNewTargetClass(refMap, mixinInternal, endpoint)
                        .orElseGet(() -> {
                            Outcome outcome = translate(refMap, mixinInternal, ownerInternal, endpoint.target());
                            return outcome.member().equals(endpoint.target())
                                    ? endpoint
                                    : new UmIr.SliceAt(
                                            endpoint.kind(), outcome.member(), endpoint.ordinal(), endpoint.args());
                        }))
                .orElse(at);
    }

    /**
     * {@code @At("NEW")} 落点写成构造器选择器 {@code L<类>;<init>} 时，把落点换成那**类**在运行期的内部名。
     *
     * <p>为什么这里不按「成员」翻：refmap 给这类引用写的对照是<b>类级</b>的
     * （{@code Lnet/minecraft/resource/ProfiledResourceReload;<init> -> net/minecraft/class_4010}，
     * 上游 {@code AnnotatedMixinElementHandlerInjector#remapNewTarget} 走 {@code addClassMapping}），
     * 值是裸类名。NEW 落点要认的是「哪个类的构造」，把 {@code <init>} 留在文本里，下游
     * {@code MemberRef.parseType} 认不出类名（真实锚：fabric-resource-loader-v0 的
     * {@code SimpleResourceReloadMixin}）。换成内部名之后落点与原版语义一致：目标类型就是那个类。
     *
     * <p>没写 {@code <init>} 或没有类级对照时返回空，调用方照旧走成员翻译——不在这里猜类名。
     */
    private static Optional<UmIr.SliceAt> renameNewTargetClass(
            RefMap refMap, String mixinInternal, UmIr.SliceAt endpoint) {
        if (endpoint.kind() != UmIr.SliceAtKind.NEW && endpoint.kind() != UmIr.SliceAtKind.INSTANTIATE) {
            return Optional.empty();
        }
        return MemberNamespace.parseQualified(endpoint.target())
                .filter(qualified -> "<init>".equals(qualified.member()))
                .flatMap(qualified -> renamedNewTarget(refMap, mixinInternal, endpoint, qualified));
    }

    /** 一次类级改名的结论：原类名与改名后不同才产出新端点（同一个名字不算改过）。 */
    private static Optional<UmIr.SliceAt> renamedNewTarget(
            RefMap refMap, String mixinInternal, UmIr.SliceAt endpoint,
            MemberNamespace.QualifiedSelector qualified) {
        String owner = qualified.owner();
        String renamed = refMap.renameClass(mixinInternal, owner);
        if (renamed.equals(owner)) {
            return Optional.empty();
        }
        return Optional.of(new UmIr.SliceAt(
                endpoint.kind(), renamed.replace('.', '/'), endpoint.ordinal(), endpoint.args()));
    }
}
