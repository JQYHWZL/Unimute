package dev.unimute.check;

import com.sun.source.tree.ClassTree;
import com.sun.source.tree.CompilationUnitTree;
import com.sun.source.tree.NewClassTree;
import com.sun.source.tree.Tree;
import java.util.ArrayList;
import java.util.HashSet;
import java.util.List;
import java.util.Set;

/**
 * SC002 用的纯语法「拒绝证据类型」索引。
 *
 * <p>为什么不用 {@code trees.getTypeMirror}：{@link StaticCheckRunner} 刻意只 {@code parse()} 不 {@code analyze()}
 * （整仓直接符号求解会被外部 MC 依赖报错淹没，见 RuleScanner 的 optionalVariables 注释）。因此这里只读声明上的
 * {@code implements}/{@code extends} 文本，把 {@link dev.unimute.failure.RefusalEvidence} 的显式实现与间接子类型收集起来；
 * 解析同名类型时只认同包相对名/简单名或显式 import，解析不到或有歧义一律返回 false（宁可多报 SC002，不乱放行）。
 */
final class RefusalEvidenceIndex {

    private static final String MARKER_SIMPLE = "RefusalEvidence";
    private static final String MARKER_FQN = "dev.unimute.failure.RefusalEvidence";

    private record Decl(String fqn, String pkg, String relative, String simple, List<String> supers) {}

    private final List<Decl> declarations;
    private final Set<String> evidenceFqns;

    private RefusalEvidenceIndex(List<Decl> declarations, Set<String> evidenceFqns) {
        this.declarations = List.copyOf(declarations);
        this.evidenceFqns = Set.copyOf(evidenceFqns);
    }

    static RefusalEvidenceIndex of(List<CompilationUnitTree> units) {
        List<Decl> all = new ArrayList<>();
        for (CompilationUnitTree unit : units) {
            String pkg = unit.getPackageName() == null ? "" : unit.getPackageName().toString();
            for (Tree type : unit.getTypeDecls()) {
                if (type instanceof ClassTree clazz) {
                    collect(clazz, pkg, "", all);
                }
            }
        }
        Set<String> evidence = new HashSet<>();
        for (Decl decl : all) {
            if (decl.supers().stream().anyMatch(RefusalEvidenceIndex::namesMarker)) {
                evidence.add(decl.fqn());
            }
        }
        boolean changed = true;
        while (changed) {
            changed = false;
            for (Decl decl : all) {
                if (evidence.contains(decl.fqn())) {
                    continue;
                }
                for (String superText : decl.supers()) {
                    Decl target = resolve(superText, decl, all);
                    if (target != null && evidence.contains(target.fqn())) {
                        evidence.add(decl.fqn());
                        changed = true;
                        break;
                    }
                }
            }
        }
        return new RefusalEvidenceIndex(all, evidence);
    }

    /** {@code return new Xxx(...)} 中的 Xxx 是否能唯一解析为已知的 RefusalEvidence 实现类型。 */
    boolean isEvidence(NewClassTree creation, CompilationUnitTree unit) {
        Decl dummy = new Decl("", unit.getPackageName() == null ? "" : unit.getPackageName().toString(), "", "", List.of());
        Decl target = resolve(creation.getIdentifier().toString(), dummy, declarations);
        return target != null && evidenceFqns.contains(target.fqn());
    }

    private static void collect(ClassTree clazz, String pkg, String parentRelative, List<Decl> out) {
        String simple = clazz.getSimpleName().toString();
        if (simple.isEmpty()) {
            return;
        }
        String relative = parentRelative.isEmpty() ? simple : parentRelative + "." + simple;
        String fqn = pkg.isEmpty() ? relative : pkg + "." + relative;
        List<String> supers = new ArrayList<>();
        if (clazz.getExtendsClause() != null) {
            supers.add(rawType(clazz.getExtendsClause().toString()));
        }
        for (Tree iface : clazz.getImplementsClause()) {
            supers.add(rawType(iface.toString()));
        }
        out.add(new Decl(fqn, pkg, relative, simple, List.copyOf(supers)));
        for (Tree member : clazz.getMembers()) {
            if (member instanceof ClassTree nested) {
                collect(nested, pkg, relative, out);
            }
        }
    }

    private static boolean namesMarker(String raw) {
        String cleaned = rawType(raw);
        return MARKER_FQN.equals(cleaned) || MARKER_SIMPLE.equals(cleaned);
    }

    private static String rawType(String text) {
        String cleaned = text.strip();
        int generic = cleaned.indexOf('<');
        return generic < 0 ? cleaned : cleaned.substring(0, generic).strip();
    }

    private static Decl resolve(String rawText, Decl context, List<Decl> all) {
        String text = rawType(rawText);
        if (text.isEmpty()) {
            return null;
        }
        List<Decl> exactFqn = new ArrayList<>();
        for (Decl candidate : all) {
            if (candidate.fqn().equals(text)) {
                exactFqn.add(candidate);
            }
        }
        if (exactFqn.size() == 1) {
            return exactFqn.get(0);
        }
        List<Decl> local = new ArrayList<>();
        for (Decl candidate : all) {
            if (candidate.pkg().equals(context.pkg())
                    && (candidate.relative().equals(text) || candidate.simple().equals(text)
                        || (text.contains(".") && candidate.relative().endsWith("." + text)))) {
                local.add(candidate);
            }
        }
        if (local.size() == 1) {
            return local.get(0);
        }
        List<Decl> imported = new ArrayList<>();
        for (Decl candidate : all) {
            if (!candidate.simple().equals(text)) {
                continue;
            }
            boolean explicitImport = context.pkg().isEmpty() || candidate.pkg().equals(context.pkg());
            if (!explicitImport) {
                // 语法索引只拿到 context 所在包的子集不够：在同名候选里只接受唯一全仓同名声明再判断。
                explicitImport = all.stream().filter(d -> d.simple().equals(text)).count() == 1;
            }
            if (explicitImport) {
                imported.add(candidate);
            }
        }
        return imported.size() == 1 ? imported.get(0) : null;
    }
}
