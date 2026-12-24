package dev.unimute.coexist;

import dev.unimute.merge.AtMerge;
import dev.unimute.merge.InjectionMerge;
import java.util.Objects;

/**
 * 共存房间输出表的一行：注册项 / 网络通道 / 事件订阅 / 成员 / Mixin 注入点 / AT 规则。
 *
 * <p><b>身份按规范化键比，不按字节比</b>：
 *
 * <ul>
 *   <li>{@link #identity()} 是同一闸门判「重合」用的规范化键；</li>
 *   <li>{@link #declaration()} 是这份声明的语义指纹，用来分辨「同一身份下语义其实不同」的声明
 *       （例如同一注入点一条 {@code @Inject}、一条 {@code @Redirect}），交给既有合并层判冲突；</li>
 *   <li>字节摘要只作证据记录，不参与任何身份比较。</li>
 * </ul>
 */
public sealed interface OutputClaim {

    /** 产出这条输出的加载器变体（同一间房里的哪一家）。 */
    String variant();

    OutputKind kind();

    /** 规范化身份键（注册项/通道 {@code modid:path}、成员 {@code owner#name+descriptor}、注入点 {@code 类#方法描述符 @At}）。 */
    String identity();

    /** 归一化后的声明语义指纹（不含字节）。 */
    String declaration();

    /** 可复查的来处。 */
    String sourceRef();

    /** 注册项：{@code modid:path}。 */
    record Registration(
            String variant,
            String modId,
            String path,
            String registryKey,
            String valueClass,
            String sourceRef)
            implements OutputClaim {

        public Registration {
            variant = CoexistKeys.requireText(variant, "registration.variant");
            modId = CoexistKeys.requireText(modId, "registration.modId");
            path = CoexistKeys.requireText(path, "registration.path");
            registryKey = CoexistKeys.requireText(registryKey, "registration.registryKey");
            valueClass = CoexistKeys.requireText(valueClass, "registration.valueClass");
            sourceRef = CoexistKeys.requireText(sourceRef, "registration.sourceRef");
        }

        @Override
        public OutputKind kind() {
            return OutputKind.REGISTRATION;
        }

        @Override
        public String identity() {
            return CoexistKeys.registration(modId, path);
        }

        @Override
        public String declaration() {
            return registryKey + "|" + valueClass;
        }
    }

    /** 网络通道：{@code modid:path}。 */
    record Channel(String variant, String modId, String path, String sourceRef) implements OutputClaim {

        public Channel {
            variant = CoexistKeys.requireText(variant, "channel.variant");
            modId = CoexistKeys.requireText(modId, "channel.modId");
            path = CoexistKeys.requireText(path, "channel.path");
            sourceRef = CoexistKeys.requireText(sourceRef, "channel.sourceRef");
        }

        @Override
        public OutputKind kind() {
            return OutputKind.CHANNEL;
        }

        @Override
        public String identity() {
            return CoexistKeys.channel(modId, path);
        }

        @Override
        public String declaration() {
            return "channel";
        }
    }

    /** 事件订阅：事件类型 + 监听器成员键。 */
    record Event(
            String variant,
            String eventType,
            String listenerOwner,
            String listenerName,
            String listenerDescriptor,
            String sourceRef)
            implements OutputClaim {

        public Event {
            variant = CoexistKeys.requireText(variant, "event.variant");
            eventType = CoexistKeys.requireText(eventType, "event.eventType");
            listenerOwner = CoexistKeys.requireText(listenerOwner, "event.listenerOwner");
            listenerName = CoexistKeys.requireText(listenerName, "event.listenerName");
            listenerDescriptor = CoexistKeys.orEmpty(listenerDescriptor);
            sourceRef = CoexistKeys.requireText(sourceRef, "event.sourceRef");
        }

        @Override
        public OutputKind kind() {
            return OutputKind.EVENT;
        }

        @Override
        public String identity() {
            return eventType + "|"
                    + CoexistKeys.member(listenerOwner, listenerName, listenerDescriptor);
        }

        @Override
        public String declaration() {
            return "event-subscription";
        }
    }

    /** 成员：{@code owner#name+descriptor}。 */
    record Member(
            String variant, String owner, String name, String descriptor, String sourceRef)
            implements OutputClaim {

        public Member {
            variant = CoexistKeys.requireText(variant, "member.variant");
            owner = CoexistKeys.requireText(owner, "member.owner");
            name = CoexistKeys.requireText(name, "member.name");
            descriptor = CoexistKeys.orEmpty(descriptor);
            sourceRef = CoexistKeys.requireText(sourceRef, "member.sourceRef");
        }

        @Override
        public OutputKind kind() {
            return OutputKind.MEMBER;
        }

        @Override
        public String identity() {
            return CoexistKeys.member(owner, name, descriptor);
        }

        @Override
        public String declaration() {
            return "member";
        }
    }

    /** Mixin 注入点。 */
    record Injection(
            String variant,
            String mixinClass,
            String targetClass,
            String targetMember,
            String descriptor,
            InjectionMerge.Kind injectorKind,
            String atKind,
            String atTarget,
            int ordinal,
            String extra,
            int priority,
            String sourceRef)
            implements OutputClaim {

        public Injection {
            variant = CoexistKeys.requireText(variant, "injection.variant");
            mixinClass = CoexistKeys.requireText(mixinClass, "injection.mixinClass");
            targetClass = CoexistKeys.requireText(targetClass, "injection.targetClass");
            targetMember = CoexistKeys.orEmpty(targetMember);
            descriptor = CoexistKeys.orEmpty(descriptor);
            Objects.requireNonNull(injectorKind, "injection.injectorKind");
            atKind = CoexistKeys.orEmpty(atKind);
            atTarget = CoexistKeys.orEmpty(atTarget);
            extra = CoexistKeys.orEmpty(extra);
            sourceRef = CoexistKeys.requireText(sourceRef, "injection.sourceRef");
        }

        @Override
        public OutputKind kind() {
            return OutputKind.INJECTION;
        }

        @Override
        public String identity() {
            return CoexistKeys.injectionPoint(
                    targetClass, targetMember, descriptor, atKind, atTarget, ordinal, extra);
        }

        @Override
        public String declaration() {
            return injectorKind.name() + "|" + mixinClass + "|priority=" + priority;
        }

        /** 交给既有合并层 {@link InjectionMerge} 的同一份声明（不另造判据）。 */
        public InjectionMerge.Claim toMergeClaim() {
            return new InjectionMerge.Claim(
                    variant,
                    mixinClass,
                    CoexistKeys.normalizeClass(targetClass),
                    targetMember,
                    descriptor,
                    injectorKind,
                    atKind,
                    atTarget,
                    ordinal,
                    extra,
                    priority);
        }
    }

    /** Access Transformer 规则。 */
    record At(
            String variant,
            String origin,
            String targetClass,
            String member,
            String descriptor,
            AtMerge.Target targetKind,
            AtMerge.Visibility access,
            AtMerge.Final finalMode,
            String raw,
            String sourceRef)
            implements OutputClaim {

        public At {
            variant = CoexistKeys.requireText(variant, "at.variant");
            origin = CoexistKeys.requireText(origin, "at.origin");
            targetClass = CoexistKeys.requireText(targetClass, "at.targetClass");
            member = CoexistKeys.orEmpty(member);
            descriptor = CoexistKeys.orEmpty(descriptor);
            Objects.requireNonNull(targetKind, "at.targetKind");
            Objects.requireNonNull(access, "at.access");
            Objects.requireNonNull(finalMode, "at.finalMode");
            raw = CoexistKeys.orEmpty(raw);
            sourceRef = CoexistKeys.requireText(sourceRef, "at.sourceRef");
            if (targetKind == AtMerge.Target.CLASS && !member.isEmpty()) {
                throw new IllegalArgumentException("类级 AT 规则却带着成员名：" + raw);
            }
            if (targetKind != AtMerge.Target.CLASS && member.isEmpty()) {
                throw new IllegalArgumentException("成员级 AT 规则没有成员名：" + raw);
            }
        }

        @Override
        public OutputKind kind() {
            return OutputKind.ACCESS_TRANSFORMER;
        }

        @Override
        public String identity() {
            return CoexistKeys.accessTransformer(targetClass, member, descriptor, targetKind);
        }

        @Override
        public String declaration() {
            return targetKind.name() + "|" + access.name() + "|" + finalMode.name();
        }

        /** 交给既有合并层 {@link AtMerge} 的同一份规则（不另造判据）。 */
        public AtMerge.Rule toRule() {
            return new AtMerge.Rule(
                    variant,
                    origin,
                    CoexistKeys.normalizeClass(targetClass),
                    member,
                    descriptor,
                    targetKind,
                    access,
                    finalMode,
                    raw);
        }
    }
}
