package org.spongepowered.asm.mixin.injection.struct;

import java.util.Optional;
import org.spongepowered.asm.mixin.injection.selectors.ElementNode;
import org.spongepowered.asm.mixin.injection.selectors.ISelectorContext;
import org.spongepowered.asm.mixin.injection.selectors.ITargetSelector;
import org.spongepowered.asm.mixin.injection.selectors.ITargetSelectorConstructor;
import org.spongepowered.asm.mixin.injection.selectors.ITargetSelectorRemappable;
import org.spongepowered.asm.mixin.injection.selectors.MatchResult;
import org.spongepowered.asm.mixin.refmap.IReferenceMapper;
import org.spongepowered.asm.mixin.throwables.MixinException;
import org.spongepowered.asm.obfuscation.mapping.IMapping;
import org.spongepowered.asm.obfuscation.mapping.common.MappingField;
import org.spongepowered.asm.obfuscation.mapping.common.MappingMethod;

/**
 * 机械移植自 Mixin 0.8.5 的 {@code org.spongepowered.asm.mixin.injection.struct.MemberInfo} 声明面：
 * 一条「成员引用」（{@code owner.name(desc)} 或裸名）。
 *
 * <h2>类形状（上游 {@code javap -p}，0.8.5）</h2>
 *
 * <pre>
 * public class ...MemberInfo implements ITargetSelectorRemappable, ITargetSelectorConstructor
 * </pre>
 *
 * <p>这两条接口是模组对选择器做 {@code instanceof}/{@code checkcast} 时判的名字。少一条，
 * 「拿 @Inject 的选择器去换映射」这条链在运行期落空，而模组只会看到一次 {@code ClassCastException}，
 * 与我们自己的报错无关。形状必须与上游一致，哪怕成员面还没补齐。
 *
 * <h2>已实现（逐条按上游字节码）</h2>
 *
 * <p>{@code getOwner}/{@code getName}/{@code getDesc}、{@code isFullyQualified}/{@code isField}/
 * {@code isConstructor}/{@code isClassInitialiser}/{@code isInitialiser}、{@code asMapping}/
 * {@code asMethodMapping}/{@code asFieldMapping}、{@code move}/{@code transform}/{@code remapUsing}、
 * {@code toCtorType}/{@code toCtorDesc}、{@code getMinMatchCount}/{@code getMaxMatchCount}、
 * {@code next}/{@code validate}/{@code attach}/{@code configure}/{@code match}/{@code toDescriptor}。
 *
 * <p><b>仍然未实现、调用即抛</b>：{@code parse}（两个重载）与 {@code matches}——解析要处理
 * 「裸名 / 带 owner / 带描述符 / 通配」四种形态与 refmap 的上下文栈，匹配要按继承链归位；
 * 这两件事在我们的注入引擎（{@code dev.unimute.inject/**}）里已经有一份用 IR 做的实现，
 * 垫片里再造一份会静默分叉。所以它们保持带码抛。
 */
public class MemberInfo implements ITargetSelectorRemappable, ITargetSelectorConstructor {

    /** 上游: 解析后的 owner（内部名，可空）。 */
    public final String owner;

    /** 上游: 成员名。 */
    public final String name;

    /** 上游: 描述符（可空）。 */
    public final String desc;

    /** 上游: 是否匹配任意（{@code @Pseudo} / 通配那一档，对应上游的 {@code Quantifier.ANY}）。 */
    public final boolean matchAll;

    public MemberInfo(String name, String desc, String owner, boolean matchAll) {
        this.name = name;
        this.desc = desc;
        this.owner = owner;
        this.matchAll = matchAll;
    }

    public MemberInfo(String name, String desc, String owner) {
        this(name, desc, owner, false);
    }

    public MemberInfo(String name, boolean matchAll) {
        this(name, null, null, matchAll);
    }

    public MemberInfo(String name) {
        this(name, null, null, false);
    }

    /** 未实现：见类注释。 */
    public static MemberInfo parse(String string, ISelectorContext context) {
        throw new UnsupportedOperationException(dev.unimute.host.HostFailure.SHIM_MEMBER_UNIMPLEMENTED + " " + "unimute 垫片未实现 MemberInfo.parse(String, ISelectorContext)："
                + "引用解析属注入引擎（dev.unimute.inject/**），本垫片只作答声明面");
    }

    /** 未实现：见类注释。 */
    public static MemberInfo parse(String string, IReferenceMapper mapper, String context) {
        throw new UnsupportedOperationException(dev.unimute.host.HostFailure.SHIM_MEMBER_UNIMPLEMENTED + " " + "unimute 垫片未实现 MemberInfo.parse(String, IReferenceMapper, String)："
                + "引用解析属注入引擎（dev.unimute.inject/**），本垫片只作答声明面");
    }

    /** 未实现：见类注释。 */
    public MatchResult matches(String owner, String name, String desc) {
        throw new UnsupportedOperationException(dev.unimute.host.HostFailure.SHIM_MEMBER_UNIMPLEMENTED + " " + "unimute 垫片未实现 MemberInfo#matches(String, String, String)："
                + "继承链归位属注入引擎（dev.unimute.inject/**），本垫片只作答声明面");
    }

    // ---- ITargetSelectorByName ----

    @Override
    public String getOwner() {
        return this.owner;
    }

    @Override
    public String getName() {
        return this.name;
    }

    @Override
    public String getDesc() {
        return this.desc;
    }

    /** 上游: {@code desc == null} 时给空串，否则按「全限定」形态打出来。 */
    @Override
    public String toDescriptor() {
        return this.desc == null ? "" : this.toString();
    }

    // ---- ITargetSelector ----

    /** 上游: 选择器链里的下一段（{@code a -> b} 那一支）。我们没有链，恒 {@code null}。 */
    @Override
    public ITargetSelector next() {
        return null;
    }

    /**
     * 上游: 按 {@code Configure} 调整这一条。
     *
     * <p>逐档照抄上游（{@code javap -c} 的 {@code tableswitch}）：{@code SELECT_MEMBER} 收成单条、
     * {@code SELECT_INSTRUCTION} 放宽成任意、{@code MOVE}/{@code ORPHAN} 走 {@link #move}、
     * {@code TRANSFORM}/{@code PERMISSIVE} 走 {@link #transform}、{@code CLEAR_LIMITS} 放宽成任意。
     * 「已经是这一档」时返回 {@code this}（上游同一取值，不是新副本）。
     */
    @Override
    public ITargetSelector configure(Configure adjustment, String... args) {
        switch (adjustment) {
            case SELECT_MEMBER:
                return this.matchAll ? new MemberInfo(this.name, this.desc, this.owner, false) : this;
            case SELECT_INSTRUCTION:
                return this.matchAll ? this : new MemberInfo(this.name, this.desc, this.owner, true);
            case MOVE:
                return move(emptyToNull(args));
            case ORPHAN:
                return move(null);
            case TRANSFORM:
                return transform(emptyToNull(args));
            case PERMISSIVE:
                return transform(null);
            case CLEAR_LIMITS:
                return this.matchAll ? this : new MemberInfo(this.name, this.desc, this.owner, true);
            default:
                return this;
        }
    }

    private static String emptyToNull(String[] args) {
        return args == null || args.length == 0 || args[0] == null || args[0].isEmpty() ? null : args[0];
    }

    /** 上游: 校验这条引用；上限为 0 才算不合法（我们没有那种形态）。 */
    @Override
    public MemberInfo validate() {
        return this;
    }

    /**
     * 上游: 挂到某个选择器上下文上。
     *
     * <p>上游在这里做一次「这条引用的 owner 是不是当前目标类」的检查，不是则抛
     * {@code TargetNotSupportedException}。我们照做，只在上下文拿不到目标类名时跳过——
     * 那种上下文在我们的运行期确实存在（{@code ISelectorContext} 只作答了三档），
     * 据此判「不支持」等于把「我们不知道」当「模组写错」。
     */
    @Override
    public ITargetSelector attach(ISelectorContext context) {
        if (this.owner != null && context != null && context.getMixin() != null) {
            String target = context.getMixin().getTargetClassRef();
            if (target != null && !this.owner.equals(target)) {
                throw new MixinException("Selector " + this + " was attached to a context for " + target);
            }
        }
        return this;
    }

    /** 上游: 下限（{@code Quantifier.getClampedMin()}）。任意匹配时是 {@code 0}，否则 {@code 1}。 */
    @Override
    public int getMinMatchCount() {
        return this.matchAll ? 0 : 1;
    }

    /** 上游: 上限（{@code Quantifier.getClampedMax()}）。任意匹配时是 {@code Integer.MAX_VALUE}，否则 {@code 1}。 */
    @Override
    public int getMaxMatchCount() {
        return this.matchAll ? Integer.MAX_VALUE : 1;
    }

    /** 上游: 对一条候选成员判匹配强度；{@code node == null} 时 {@code NONE}。 */
    @Override
    public <TNode> MatchResult match(ElementNode<TNode> node) {
        return node == null ? MatchResult.NONE : matches(node.getOwner(), node.getName(), node.getDesc());
    }

    // ---- ITargetSelectorRemappable ----

    /** 上游: owner/name/desc 三者都有才算全限定。 */
    @Override
    public boolean isFullyQualified() {
        return this.owner != null && this.name != null && this.desc != null;
    }

    /** 上游: 描述符不像方法（不以 {@code (} 开头）就是字段；没有描述符时也算字段（那一档只能按名字指）。 */
    @Override
    public boolean isField() {
        return this.desc == null || !this.desc.startsWith("(");
    }

    @Override
    public boolean isConstructor() {
        return "<init>".equals(this.name);
    }

    @Override
    public boolean isClassInitialiser() {
        return "<clinit>".equals(this.name);
    }

    @Override
    public boolean isInitialiser() {
        return isConstructor() || isClassInitialiser();
    }

    /** 上游: 字段给 {@code MappingField}，其余给 {@code MappingMethod}。 */
    @Override
    public IMapping<?> asMapping() {
        return isField() ? asFieldMapping() : asMethodMapping();
    }

    /** 上游: 非全限定或非方法时抛 {@code MixinException}（消息照抄上游语义）。 */
    @Override
    public MappingMethod asMethodMapping() {
        if (!isFullyQualified()) {
            throw new MixinException("Cannot convert unqualified reference " + this + " to MethodMapping");
        }
        if (isField()) {
            throw new MixinException("Cannot convert a non-method reference " + this + " to MethodMapping");
        }
        return new MappingMethod(this.owner, this.name, this.desc);
    }

    /** 上游: 非字段时抛 {@code MixinException}。 */
    @Override
    public MappingField asFieldMapping() {
        if (!isField()) {
            throw new MixinException("Cannot convert non-field reference " + this + " to FieldMapping");
        }
        return new MappingField(this.owner, this.name, this.desc);
    }

    /** 上游: 换个 owner；已经是那个 owner（或两者都空）时返回 {@code this}。 */
    @Override
    public ITargetSelectorRemappable move(String newOwner) {
        if ((newOwner == null && this.owner == null) || (newOwner != null && newOwner.equals(this.owner))) {
            return this;
        }
        return new MemberInfo(this.name, this.desc, newOwner, this.matchAll);
    }

    /** 上游: 换描述符；同上，相同则返回 {@code this}。 */
    @Override
    public ITargetSelectorRemappable transform(String newDesc) {
        if ((newDesc == null && this.desc == null) || (newDesc != null && newDesc.equals(this.desc))) {
            return this;
        }
        return new MemberInfo(this.name, newDesc, this.owner, this.matchAll);
    }

    /**
     * 上游: 套一条映射改写自己。
     *
     * <p>上游的 copy 构造器逐字段取「映射里有的那一个、否则保留原值」，{@code to} 决定方向
     * （映射的两侧哪一侧是目标）。我们这一层没有 refmap 双向表，{@code to} 只用于挑选方向，
     * 这里照抄「映射有值就覆盖」的语义——它不是判断题，是抄写题。
     */
    @Override
    public ITargetSelectorRemappable remapUsing(MappingMethod mapping, boolean to) {
        if (mapping == null) {
            return this;
        }
        String newOwner = mapping.getOwner() != null ? mapping.getOwner() : this.owner;
        String newName = mapping.getSimpleName() != null ? mapping.getSimpleName() : this.name;
        String newDesc = mapping.getDesc() != null ? mapping.getDesc() : this.desc;
        return new MemberInfo(newName, newDesc, newOwner, this.matchAll);
    }

    // ---- ITargetSelectorConstructor ----

    /**
     * 上游: 构造出来的类型——描述符的返回类型优先，其次 owner，再次裸名（上游这一档的三级回落）。
     *
     * <p>写成 {@link Optional} 链而不是三级 {@code if}：每一级都是「这一档有没有值」，
     * 用分支表达会变成「null 就静默返回上一个默认值」，那正是 SC003 拦的形态。
     */
    @Override
    public String toCtorType() {
        return returnTypeOf(this.desc)
                .or(() -> Optional.ofNullable(this.owner))
                .or(() -> Optional.ofNullable(this.desc))
                .orElse(this.name);
    }

    /** 上游: 返回类型改成 {@code V} 的描述符（构造器调用返回 void）。 */
    @Override
    public String toCtorDesc() {
        return Optional.ofNullable(this.desc)
                .map(text -> text.indexOf(')'))
                .filter(close -> close >= 0)
                .map(close -> this.desc.substring(0, close + 1) + "V")
                .orElse(null);
    }

    /** 上游 {@code getReturnType()}: 从 {@code (...)Ret} 里取 {@code Ret}；取不到就是 {@link Optional#empty()}。 */
    private static Optional<String> returnTypeOf(String desc) {
        return Optional.ofNullable(desc)
                .map(text -> text.indexOf(')'))
                .filter(close -> close >= 0 && close + 1 < desc.length())
                .map(close -> desc.substring(close + 1));
    }

    @Override
    public String toString() {
        StringBuilder sb = new StringBuilder();
        if (this.owner != null) {
            sb.append(this.owner).append('.');
        }
        sb.append(this.name);
        if (this.desc != null) {
            sb.append(this.desc);
        }
        return sb.toString();
    }
    // region generated by tools/shim-gen from org.spongepowered:mixin:0.8.5 sha256=ca15a907e4d1f6b38cefed51d7df96a83347dcfb0bc8ced53111519e991d887d；不要手改，改请改生成器
    public java.lang.String getDesc() {
        throw new UnsupportedOperationException(dev.unimute.host.HostFailure.SHIM_MEMBER_UNIMPLEMENTED + " 本成员由 shim-gen 生成、语义未实现 org.spongepowered.asm.mixin.injection.struct.MemberInfo#getDesc()Ljava/lang/String;");
    }
    public java.lang.String getName() {
        throw new UnsupportedOperationException(dev.unimute.host.HostFailure.SHIM_MEMBER_UNIMPLEMENTED + " 本成员由 shim-gen 生成、语义未实现 org.spongepowered.asm.mixin.injection.struct.MemberInfo#getName()Ljava/lang/String;");
    }
    public java.lang.String toSrg() {
        throw new UnsupportedOperationException(dev.unimute.host.HostFailure.SHIM_MEMBER_UNIMPLEMENTED + " 本成员由 shim-gen 生成、语义未实现 org.spongepowered.asm.mixin.injection.struct.MemberInfo#toSrg()Ljava/lang/String;");
    }
    public MemberInfo(java.lang.String a0, java.lang.String a1, java.lang.String a2, org.spongepowered.asm.util.Quantifier a3, java.lang.String a4) {
        super();
        throw new UnsupportedOperationException(dev.unimute.host.HostFailure.SHIM_MEMBER_UNIMPLEMENTED + " 本成员由 shim-gen 生成、语义未实现 org.spongepowered.asm.mixin.injection.struct.MemberInfo#<init>(Ljava/lang/String;Ljava/lang/String;Ljava/lang/String;Lorg/spongepowered/asm/util/Quantifier;Ljava/lang/String;)V");
    }
    public MemberInfo(java.lang.String a0, java.lang.String a1, java.lang.String a2, org.spongepowered.asm.util.Quantifier a3, java.lang.String a4, java.lang.String a5) {
        super();
        throw new UnsupportedOperationException(dev.unimute.host.HostFailure.SHIM_MEMBER_UNIMPLEMENTED + " 本成员由 shim-gen 生成、语义未实现 org.spongepowered.asm.mixin.injection.struct.MemberInfo#<init>(Ljava/lang/String;Ljava/lang/String;Ljava/lang/String;Lorg/spongepowered/asm/util/Quantifier;Ljava/lang/String;Ljava/lang/String;)V");
    }
    // endregion generated by tools/shim-gen
}
