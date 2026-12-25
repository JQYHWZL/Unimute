package dev.unimute.inject.surface;

import dev.unimute.inject.AtKind;
import dev.unimute.inject.injectAt.AtTarget;
import java.util.ArrayList;
import java.util.List;
import java.util.Objects;
import java.util.Optional;
import java.util.OptionalInt;

/**
 * 把注入层的落点解析接到注入点面上：某个模组 Mixin 的 {@code @At} 能不能落到加载器预插的那条调用上。
 *
 * <p>判据与注入层同口径：{@code @At("INVOKE", target = "Lowner;name(desc)")} 才有具体调用目标，
 * owner 与描述符要同时对上；{@code HEAD} 只答位置，不按「第一条指令」去猜某条调用；
 * 其余种类在这个面上没有可答的位置，一律带码拒绝而不是默认放行。
 */
public final class InjectionPointLanding {

    public static final String TARGET_UNREADABLE = "INJECTION_POINT_AT_TARGET_UNREADABLE";
    public static final String KIND_UNSUPPORTED = "INJECTION_POINT_AT_KIND_UNSUPPORTED";
    public static final String NOT_LANDED = "INJECTION_POINT_NOT_AN_INSERTED_CALL";

    /**
     * 一条 Mixin 落点请求。
     *
     * @param atKind   注入点种类
     * @param atTarget {@code @At(target = "...")} 原文（只有带目标的种类需要）
     * @param ordinal  {@code @At(ordinal = ...)}；未声明为空表示全部匹配
     */
    public record Request(AtKind atKind, Optional<String> atTarget, OptionalInt ordinal) {
        public Request {
            Objects.requireNonNull(atKind, "landing.atKind");
            Objects.requireNonNull(atTarget, "landing.atTarget");
            Objects.requireNonNull(ordinal, "landing.ordinal");
        }
    }

    public sealed interface Result {
        record Lands(List<InjectionPointSurface.Row> rows) implements Result {
            public Lands {
                if (rows == null || rows.isEmpty()) {
                    throw new IllegalArgumentException("Lands 不能为空：没落到就是 Refused");
                }
                rows = List.copyOf(rows);
            }
        }
        record Refused(String code, String detail) implements Result {}
    }

    private InjectionPointLanding() {}

    public static Result check(InjectionPointSurface surface,
                               InjectionPointSurface.Loader loader,
                               String mcVersion,
                               String targetClass,
                               String targetMethod,
                               String targetDescriptor,
                               Request request) {
        Objects.requireNonNull(surface, "landing.surface");
        Objects.requireNonNull(loader, "landing.loader");
        Objects.requireNonNull(request, "landing.request");
        if (!surface.hasVersion(loader, mcVersion)) {
            return new Result.Refused(InjectionPointSurface.VERSION_NOT_INDEXED,
                    loader.id() + " " + mcVersion + " 没有注入点面索引");
        }
        List<InjectionPointSurface.Row> rows =
                surface.pointsFor(loader, mcVersion, targetClass, targetMethod, targetDescriptor);
        if (rows.isEmpty()) {
            return new Result.Refused(InjectionPointSurface.NOT_FOUND,
                    "这一版里 " + targetClass + "#" + targetMethod + targetDescriptor + " 没有补丁插入的调用");
        }
        if (request.atKind() == AtKind.HEAD) {
            List<InjectionPointSurface.Row> heads = new ArrayList<>();
            for (InjectionPointSurface.Row row : rows) {
                if ("HEAD".equals(row.position())) {
                    heads.add(row);
                }
            }
            if (heads.isEmpty()) {
                return new Result.Refused(NOT_LANDED,
                        targetClass + "#" + targetMethod + " 没有记在 HEAD 位置的插入点（现有插入点为方法体中间）");
            }
            return new Result.Lands(heads);
        }
        if (request.atKind() == AtKind.INVOKE
                || request.atKind() == AtKind.INVOKE_ASSIGN
                || request.atKind() == AtKind.INVOKE_STRING) {
            if (request.atTarget().isEmpty()) {
                return new Result.Refused(TARGET_UNREADABLE,
                        request.atKind() + " 没有给出 target，无法判定落到哪条插入调用");
            }
            Optional<AtTarget> parsed = AtTarget.parse(request.atTarget().get());
            if (parsed.isEmpty()) {
                return new Result.Refused(TARGET_UNREADABLE,
                        "读取不了 @At.target 原文：" + request.atTarget().get());
            }
            AtTarget target = parsed.get();
            List<InjectionPointSurface.Row> matched = new ArrayList<>();
            for (InjectionPointSurface.Row row : rows) {
                if (!row.insertedOwnerCanonical().equals(target.owner())
                        || !row.insertedNameCanonical().equals(target.name())) {
                    continue;
                }
                if (row.insertedDescriptorCanonical().equals(target.descriptor())
                        || row.insertedDescriptor().equals(target.descriptor())) {
                    matched.add(row);
                }
            }
            if (matched.isEmpty()) {
                return new Result.Refused(NOT_LANDED,
                        targetClass + "#" + targetMethod + " 没有叫 " + target.describe() + " 的插入调用");
            }
            if (request.ordinal().isPresent()) {
                int wanted = request.ordinal().getAsInt();
                if (wanted < 0 || wanted >= matched.size()) {
                    return new Result.Refused(NOT_LANDED,
                            "ordinal=" + wanted + " 超出插入调用匹配数 " + matched.size());
                }
                return new Result.Lands(List.of(matched.get(wanted)));
            }
            return new Result.Lands(matched);
        }
        return new Result.Refused(KIND_UNSUPPORTED,
                request.atKind() + " 在这个注入点面上没有可判定的位置类型");
    }
}
