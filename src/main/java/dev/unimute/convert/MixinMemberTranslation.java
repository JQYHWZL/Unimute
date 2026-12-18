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
 * 而它们各自在本仓的三条转换路径（Fabric / Forge / NeoForge）里都有一份循环。收口在这里，
 * 「两处翻译口径不一致」就不会再靠人工比对三条循环来发现。
 *
 * <p>三态由 {@link RefMap.MemberTranslation} 承载：翻到了就换名字（<b>连带换成它声明的真实 owner</b>），
 * 同名多条不猜，翻不出来记一句我方缺口说明交回调用方入束——<b>不静默放过</b>。
 */
public final class MixinMemberTranslation {

    /**
     * 一处翻译结局。
     *
     * @param ownerInternal 落点所属类（内部名）：翻到时是映射表声明的真实声明类，否则是调用方给的那个
     * @param member        交给下游的名字：翻到时是运行期名字，否则原样保留
     * @param gap           翻不出来时的缺口说明；翻到或本来就在运行期命名空间时为空
     */
    public record Outcome(String ownerInternal, String member, Optional<String> gap) {}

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
            return new Outcome(owner, selector, Optional.empty());
        }
        RefMap.MemberTranslation state = refMap.translateMember(mixinInternal, owner, member);
        if (state instanceof RefMap.MemberTranslation.Translated translated) {
            String renamed = qualified.isPresent()
                    ? "L" + translated.ownerInternal() + ";" + translated.member()
                    : translated.member();
            return new Outcome(translated.ownerInternal(), renamed, Optional.empty());
        }
        return new Outcome(owner, selector, Optional.of(reason(selector, state)));
    }

    /**
     * 把 {@code @Slice} 两端的成员落点各翻一次；{@code JUMP}/{@code CONSTANT} 与写坏的端点原样留下
     * （写坏的端点由既有拒绝路径处理，这里不改它的形态）。
     *
     * @param gaps 翻不出来的端点把说明追加到这里，由调用方入束（一条一处，含选择器原文）
     */
    public static UmIr.Slice translateSlice(
            RefMap refMap, String mixinInternal, String ownerInternal, UmIr.Slice slice, List<String> gaps) {
        return Optional.ofNullable(slice)
                .map(window -> new UmIr.Slice(
                        translateAt(refMap, mixinInternal, ownerInternal, window.from(), gaps),
                        translateAt(refMap, mixinInternal, ownerInternal, window.to(), gaps)))
                .orElse(null);
    }

    private static UmIr.SliceAt translateAt(
            RefMap refMap, String mixinInternal, String ownerInternal, UmIr.SliceAt at, List<String> gaps) {
        return Optional.ofNullable(at)
                .filter(endpoint -> MEMBER_TARGETS.contains(endpoint.kind()))
                .filter(endpoint -> endpoint.target() != null && !endpoint.target().isBlank())
                .map(endpoint -> {
                    Outcome outcome = translate(refMap, mixinInternal, ownerInternal, endpoint.target());
                    outcome.gap().ifPresent(gaps::add);
                    return outcome.member().equals(endpoint.target())
                            ? endpoint
                            : new UmIr.SliceAt(endpoint.kind(), outcome.member(), endpoint.ordinal(), endpoint.args());
                })
                .orElse(at);
    }

    /** 一句人能读懂的缺口说明：点名哪一个选择器、翻不出来的原因是哪一种。 */
    private static String reason(String selector, RefMap.MemberTranslation state) {
        return switch (state) {
            case RefMap.MemberTranslation.Ambiguous ambiguous ->
                    "选择器 \"" + selector + "\" 在制品 refmap 里同名多条且描述符区分不开（" + ambiguous.candidates()
                            + "），我们不猜：猜错会把注入挪到另一个成员上";
            case RefMap.MemberTranslation.NotInRefmap missing -> missing.tablePresent()
                    ? "选择器 \"" + selector + "\" 不在制品 refmap（混合类 " + missing.mixinClass()
                            + "）里，我们还没有别的表能把它翻到运行期命名空间：这是我们的视野缺口，"
                            + "不是该成员不存在"
                    : "混合类 " + missing.mixinClass() + " 在制品 refmap 里没有表，选择器 \"" + selector
                            + "\" 无从翻译：这是我们的视野缺口，不是该成员不存在";
            case RefMap.MemberTranslation.Translated ignored -> throw new IllegalStateException(
                    "翻到了的结局不该走到这里：" + selector);
        };
    }
}
