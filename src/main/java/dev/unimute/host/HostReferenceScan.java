package dev.unimute.host;

import dev.unimute.preflight.host.NameQuery;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Map;
import java.util.Objects;
import java.util.Set;

/**
 * 「不许缺类」的判决面：把 {@link ClassReferenceScan} 抽出来的引用，逐个在**运行期可见的类空间**里核对。
 *
 * <p>为什么要在装载完成后立刻跑，而不是等 {@code NoClassDefFoundError}：缺类的第一现场是模组的
 * 第一次链接，而那条栈指向模组——玩家看到的是「这个模组坏了」，真相是我们的垫片面没盖住。
 * 所以清单必须在**崩之前**就列出来，并且带引用者与引用处。
 *
 * <p><b>三个数一起给</b>（CREW 24 的验收口径）：{@code 引用类总数 / 解析成功 / 未解析}。
 * 分母取自字节扫描，不经名字查询——**表不可用时它也不会变成 0**，那是「查不到 ≠ 不存在」在报表上的形态。
 *
 * <p><b>名字查询的三态照原样分流</b>：{@code Resolved} → 解析成功；{@code NotDeclared} → 未解析
 * （带表侧原文线索，用来分「这张表小」与「这个名字确实缺」）；{@code Unavailable} → 单列一栏，
 * 并让整份报告 {@code clean()==false}——它既不是通过，也不许被算成「0 个未解析」。
 *
 * <p><b>自洽先于计数</b>：{@link NameQuery#tablesSelfConsistent()} 不通过时，后续每条查询都会穿过
 * 同一套对不上的表，那样的逐条结论看起来完全正常却整片错位，所以只保留总数与不可用原因。
 */
public final class HostReferenceScan {

    private HostReferenceScan() {}

    /**
     * 一条未解析引用：谁引用了谁、在哪一处。
     *
     * @param detail 名字查询给出的表侧线索（{@code NotDeclared} 的原文）；解析不到与表里没有是两件事
     */
    public record Unresolved(String referrer, String target, String where, String detail) {}

    /**
     * 一次扫描的结论。
     *
     * @param total      引用到的**不同类**数（分母，来自字节扫描）
     * @param resolved   在运行期类空间里找得到的数量
     * @param unresolved 未解析清单（稳定排序）
     * @param unavailable 名字查询不可用的原因（码 + 细节，去重）；非空即整份报告不算干净
     */
    public record Report(int total, int resolved, List<Unresolved> unresolved, List<String> unavailable) {

        public Report {
            unresolved = List.copyOf(unresolved);
            unavailable = List.copyOf(unavailable);
        }

        /** 只有「一条未解析且没有不可用」才算干净；表不可用不许读成「没缺类」。 */
        public boolean clean() {
            return unresolved.isEmpty() && unavailable.isEmpty();
        }

        /**
         * 出货摘要行：三行计数 + 前 {@code firstN} 条明细。
         *
         * @param firstN 明细上限（CREW 24 的验收口径是前 10 条）；传 0 只出计数
         */
        public List<String> summaryLines(int firstN) {
            List<String> lines = new ArrayList<>();
            lines.add("references total=" + total + " resolved=" + resolved
                    + " unresolved=" + unresolved.size() + " unavailable=" + unavailable.size());
            for (String reason : unavailable) {
                lines.add("references unavailable " + reason);
            }
            int shown = Math.min(Math.max(firstN, 0), unresolved.size());
            for (int index = 0; index < shown; index++) {
                Unresolved miss = unresolved.get(index);
                lines.add("references unresolved " + (index + 1) + "/" + unresolved.size()
                        + " target=" + miss.target() + " referrer=" + miss.referrer()
                        + " where=" + miss.where()
                        + (miss.detail().isEmpty() ? "" : " detail=" + miss.detail()));
            }
            if (unresolved.size() > shown) {
                lines.add("references unresolved more=" + (unresolved.size() - shown)
                        + "（清单未截断：完整清单在报告对象里）");
            }
            return lines;
        }
    }

    /**
     * 跑一遍：引用抽取 → 类空间核对 → 名字查询兜底。
     *
     * @param runtimeClasses 运行期可见的类（内部名 → 字节）：模组类、垫片、宿主、注入产物都算
     * @param query          名字查询面；它自己回答「表在不在」
     * @param fromNamespace  引用里名字所在的一侧（模组字节通常写官方名）
     * @param toNamespace    需要翻到的另一侧（宿主只定义 intermediary 名时就是它）
     */
    public static Report run(Map<String, byte[]> runtimeClasses, NameQuery query,
            String fromNamespace, String toNamespace) {
        Objects.requireNonNull(runtimeClasses, "scan.runtimeClasses");
        Objects.requireNonNull(query, "scan.query");
        List<ClassReferenceScan.Reference> references = ClassReferenceScan.collect(runtimeClasses);

        Set<String> targets = new LinkedHashSet<>();
        Map<String, ClassReferenceScan.Reference> firstSeen = new LinkedHashMap<>();
        for (ClassReferenceScan.Reference reference : references) {
            targets.add(reference.target());
            firstSeen.putIfAbsent(reference.target(), reference);
        }

        List<String> unavailable = new ArrayList<>();
        NameQuery.Answer consistency = query.tablesSelfConsistent();
        if (consistency instanceof NameQuery.Answer.Unavailable notConsistent) {
            unavailable.add(notConsistent.code() + ": " + notConsistent.detail());
            // 自洽不通过时不做逐条判定：那会穿过同一套错位的表，结论看起来正常却整片错。
            return new Report(targets.size(), 0, List.of(), unavailable);
        }

        int resolvedCount = 0;
        List<Unresolved> unresolved = new ArrayList<>();
        Set<String> unavailableSeen = new LinkedHashSet<>();
        for (String target : targets) {
            if (runtimeClasses.containsKey(target)) {
                resolvedCount++;
                continue;
            }
            ClassReferenceScan.Reference reference = firstSeen.get(target);
            NameQuery.Answer answer = query.classIn(fromNamespace, toNamespace, target);
            if (answer instanceof NameQuery.Answer.Resolved resolved) {
                if (runtimeClasses.containsKey(resolved.name())) {
                    resolvedCount++;
                } else {
                    unresolved.add(new Unresolved(reference.referrer(), target, reference.where(),
                            "映射到 " + resolved.namespace() + ":" + resolved.name() + "，但它也不在运行期类空间里"));
                }
            } else if (answer instanceof NameQuery.Answer.NotDeclared notDeclared) {
                unresolved.add(new Unresolved(reference.referrer(), target, reference.where(),
                        notDeclared.detail()));
            } else if (answer instanceof NameQuery.Answer.Unavailable missing
                    && unavailableSeen.add(missing.code() + ": " + missing.detail())) {
                unavailable.add(missing.code() + ": " + missing.detail());
            }
        }
        return new Report(targets.size(), resolvedCount, unresolved, unavailable);
    }
}
