package dev.unimute.check;

import com.sun.source.tree.ClassTree;
import com.sun.source.tree.CompilationUnitTree;
import com.sun.source.tree.Tree;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.TreeMap;
import java.util.TreeSet;
import javax.lang.model.element.Modifier;

/**
 * 跨包同名类的目录：<b>简单名 → 哪些包里有同名的 public 类型</b>。
 *
 * <p>存在的理由（SC010）：`import` 会被**同包同名类**遮蔽，而 javac 的报错只说
 * `location: class X`——看不出「你用的其实是另一个 X」。要判这件事，必须先知道「这个名字在别的包里
 * 是不是也有一个 public 类型」，而这个信息只有把**全部被检查的编译单元**放在一起才拼得出来。
 *
 * <p>只收 public：非 public 类型跨包根本引用不到，把它们算进来会让规则对合法的同名私有类报红。
 */
final class PublicTypeIndex {

    /** 简单名 → 声明了同名 public 类型的包名集合。 */
    private final Map<String, Set<String>> packagesBySimpleName;

    /** 简单名 → 声明了同名类型（**不限可见性**）的包名集合：同包私有的同名类同样会遮蔽，也必须算「本包有」。 */
    private final Map<String, Set<String>> anyPackagesBySimpleName;

    /** 简单名 → 全名列表（给报错里的「声明处」用；多条说明同名跨包不止一处）。 */
    private final Map<String, List<String>> declarationsBySimpleName;

    private PublicTypeIndex(
            Map<String, Set<String>> packagesBySimpleName, Map<String, Set<String>> anyPackagesBySimpleName,
            Map<String, List<String>> declarationsBySimpleName) {
        this.packagesBySimpleName = packagesBySimpleName;
        this.anyPackagesBySimpleName = anyPackagesBySimpleName;
        this.declarationsBySimpleName = declarationsBySimpleName;
    }

    static PublicTypeIndex empty() {
        return new PublicTypeIndex(Map.of(), Map.of(), Map.of());
    }

    static PublicTypeIndex of(List<CompilationUnitTree> units) {
        Map<String, Set<String>> packages = new TreeMap<>();
        Map<String, Set<String>> anyPackages = new TreeMap<>();
        Map<String, List<String>> declared = new LinkedHashMap<>();
        for (CompilationUnitTree unit : units) {
            String packageName = unit.getPackageName() == null ? "" : unit.getPackageName().toString();
            for (Tree type : unit.getTypeDecls()) {
                if (type instanceof ClassTree any && !any.getSimpleName().isEmpty()) {
                    anyPackages.computeIfAbsent(any.getSimpleName().toString(), key -> new TreeSet<>()).add(packageName);
                }
                if (type instanceof ClassTree clazz && clazz.getModifiers().getFlags().contains(Modifier.PUBLIC)) {
                    String simpleName = clazz.getSimpleName().toString();
                    if (simpleName.isEmpty()) {
                        continue;
                    }
                    packages.computeIfAbsent(simpleName, key -> new TreeSet<>()).add(packageName);
                    String fqn = packageName.isEmpty() ? simpleName : packageName + "." + simpleName;
                    declared.computeIfAbsent(simpleName, key -> new java.util.ArrayList<>()).add(fqn);
                }
            }
        }
        return new PublicTypeIndex(packages, anyPackages, declared);
    }

    /** 这个名字在别的包里有没有 public 类型；返回那些包名（不含 {@code currentPackage}）。 */
    Set<String> packagesOtherThan(String simpleName, String currentPackage) {
        Set<String> packages = packagesBySimpleName.get(simpleName);
        if (packages == null) {
            return Set.of();
        }
        Set<String> others = new TreeSet<>(packages);
        others.remove(currentPackage);
        return others;
    }

    /** 这个名字在给定包里有没有类型（**不限可见性**：同包私有类同样遮蔽，裸名指的就是它自己）。 */
    boolean declaredIn(String simpleName, String packageName) {
        Set<String> packages = anyPackagesBySimpleName.get(simpleName);
        return packages != null && packages.contains(packageName);
    }

    /** 空索引：单文件的旧入口（没有跨单元视野）不判这条规则，避免「看不见别的包」被当成「没有别的包」。 */
    boolean isEmpty() {
        return packagesBySimpleName.isEmpty();
    }

    /** 报错里的「声明处」：别的包中那些同名的全名。 */
    List<String> declarationsOutside(String simpleName, String currentPackage) {
        List<String> declared = declarationsBySimpleName.getOrDefault(simpleName, List.of());
        java.util.List<String> outside = new java.util.ArrayList<>();
        for (String fqn : declared) {
            int dot = fqn.lastIndexOf('.');
            String packageName = dot < 0 ? "" : fqn.substring(0, dot);
            if (!packageName.equals(currentPackage)) {
                outside.add(fqn);
            }
        }
        return outside;
    }
}
