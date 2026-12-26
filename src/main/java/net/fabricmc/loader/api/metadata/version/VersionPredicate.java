package net.fabricmc.loader.api.metadata.version;

import java.util.Collection;
import net.fabricmc.loader.api.Version;
import net.fabricmc.loader.api.VersionParsingException;

/**
 * 上游 {@code fabric-loader 0.15.11} 的 {@code VersionPredicate}：一条版本约束（{@code >=1.20 " <1.21"} 这类）。
 * upstream: fabric-loader 0.15.11 net/fabricmc/loader/api/metadata/version/VersionPredicate.java
 *
 * <p>上游签名依据：{@code fabric-loader-0.15.11.jar}（sha256
 * {@code f58fca271b5b48dd4f8faad792b09002439e8444d50af670b8493de3b2d85f08}，与同包
 * {@code VersionComparisonOperator} 同源）javap 声明：{@code getTerms()} 返回
 * {@code Collection<? extends PredicateTerm>}；{@code PredicateTerm#getOperator()} 返回
 * {@code VersionComparisonOperator}（不是 String），{@code getReferenceVersion()} 返回 {@code Version}（不叫 getVersion）。
 * 此前写成 {@code String getOperator()} / {@code getVersion()} 与 0.15.11 字节码描述符不一致：
 * 模组按上游编译后通过接口调用 {@code getOperator()}，JVM 在接口闭包解析符号引用失败会直接抛
 * {@code NoSuchMethodError}（类加载期不报错）。现已按上游 0.15.11 精确对齐。
 *
 * <p>只提供形状：宿主的依赖求值走 {@code dev.unimute.depend} 那条自己实现的区间求值器，
 * 没有把它投影成上游形状的谓词对象。因此 {@link #parse(String)} 抛
 * {@link UnsupportedOperationException}——**不做半吊子解析**：解析出半个区间会让模组的版本判断
 * 按错数据分支，比直接抛更难查。
 *
 * <p>上游声明 {@code extends java.util.function.Predicate<Version>}（{@code javap}: 直接接口只有
 * {@code java/util/function/Predicate}）：一条版本约束天然就是「这个版本满不满足」的判定器。
 * 少这一条，模组把它当 {@code Predicate} 传进 {@code filter}/{@code anyMatch} 会在判型处落空。
 * {@code test} 由实现方给，本接口不伪造一个恒真/恒假的默认实现。
 */
public interface VersionPredicate extends java.util.function.Predicate<Version> {

    Collection<? extends PredicateTerm> getTerms();

    VersionInterval getInterval();

    static VersionPredicate parse(String predicate) throws VersionParsingException {
        throw new UnsupportedOperationException(dev.unimute.host.HostFailure.SHIM_MEMBER_UNIMPLEMENTED + " " +
                "版本谓词还没有投影成上游形状（契约: " + predicate + "），宿主用自己的区间求值器");
    }

    static Collection<VersionPredicate> parse(Collection<String> predicates) throws VersionParsingException {
        throw new UnsupportedOperationException(dev.unimute.host.HostFailure.SHIM_MEMBER_UNIMPLEMENTED + " " +
                "版本谓词还没有投影成上游形状（" + predicates.size() + " 条），宿主用自己的区间求值器");
    }

    /** 谓词里的一项（{@code >}、{@code <=}、{@code ~} 之类）与它的操作数。 */
    interface PredicateTerm {

        VersionComparisonOperator getOperator();

        Version getReferenceVersion();
    }
}
