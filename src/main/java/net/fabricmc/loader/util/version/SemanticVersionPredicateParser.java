package net.fabricmc.loader.util.version;

import java.util.function.Predicate;
import net.fabricmc.loader.api.VersionParsingException;
import net.fabricmc.loader.api.metadata.version.VersionPredicate;

/**
 * 上游 {@code fabric-loader 0.15.11} 的 {@code net.fabricmc.loader.util.version.SemanticVersionPredicateParser}：
 * 一条版本谓词字符串 → 一个 {@code Predicate<SemanticVersionImpl>}。
 *
 * <p>依据：{@code fabric-loader-0.15.11.jar} 的 {@code javap -p -c}——公开无参构造器 + 静态
 * {@code create(String)}：先 {@code VersionPredicate.parse(predicateStr)}，再把
 * {@code predicate::test} 作为返回值。谓词语法解析由 {@link VersionPredicate#parse(String)} 作答
 * （同一条链，不在此另写一份）。
 */
public final class SemanticVersionPredicateParser {

    public SemanticVersionPredicateParser() {
    }

    public static Predicate<SemanticVersionImpl> create(String predicateStr) throws VersionParsingException {
        VersionPredicate predicate = VersionPredicate.parse(predicateStr);
        return predicate::test;
    }
}
