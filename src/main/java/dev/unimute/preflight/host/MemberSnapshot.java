package dev.unimute.preflight.host;

import java.util.Collections;
import java.util.Map;
import java.util.Objects;
import java.util.Set;
import java.util.TreeMap;
import java.util.TreeSet;
import java.util.function.Predicate;

/**
 * 一份**成员快照**：类（内部名，{@code a/b/C}）→ 该类声明的成员文本（方法 {@code name(desc)}、字段 {@code name:desc}）。
 *
 * <p>三来源差集把三份快照放在一起比（原版客户端 jar / 加载器的垫片面 / 补丁面），所以两份索引都要先降到
 * 同一个形态：**类名与成员文本都是内部名 + 描述符**。降到别的形态（点号类名、裸成员名）不会当场报错，
 * 而是让每一条查询都返回「没有」——那种「查不到」与「本来就没有」长得一模一样，正是这张表要消灭的东西。
 *
 * <p>成员键与 {@link HostClassIndex.ClassFacts} 同形，不另立一套拼法：同一个成员在两处两个拼法，
 * 拼错的表现是「原版明明有它却查不到」，而查错的地方永远比写错的地方难找。
 */
public record MemberSnapshot(String label, Map<String, Set<String>> declarations) {

    public MemberSnapshot {
        if (label == null || label.isBlank()) {
            throw new IllegalArgumentException("成员快照的标签不得为空（报表要能指出这份快照来自哪儿）");
        }
        Objects.requireNonNull(declarations, "declarations");

        Map<String, Set<String>> copy = new TreeMap<>();
        for (Map.Entry<String, Set<String>> entry : declarations.entrySet()) {
            copy.put(normalizeClass(entry.getKey()), Collections.unmodifiableSet(new TreeSet<>(entry.getValue())));
        }
        declarations = Collections.unmodifiableMap(copy);
    }

    /** 从宿主索引建快照：收全部类。类名统一成内部名（{@code a/b/C}）。 */
    public static MemberSnapshot of(String label, HostClassIndex index) {
        return of(label, index, className -> true);
    }

    /**
     * 从宿主索引建快照，只要 {@code include} 认的类。
     *
     * <p>垫片面必须按前缀筛：加载器编译出来的 classes 目录里还有 {@code dev/unimute/**}（宿主自己的实现），
     * 那些不是垫片，把它们算成「垫片加」会让这张表比实际大一大截。
     */
    public static MemberSnapshot of(String label, HostClassIndex index, Predicate<String> include) {
        Map<String, Set<String>> declarations = new TreeMap<>();
        for (Map.Entry<String, HostClassIndex.ClassFacts> entry : index.snapshot().entrySet()) {
            String className = normalizeClass(entry.getKey());
            if (!include.test(className)) {
                continue;
            }
            Set<String> members = new TreeSet<>();
            members.addAll(entry.getValue().methods());
            members.addAll(entry.getValue().fields());
            declarations.put(className, members);
        }
        return new MemberSnapshot(label, declarations);
    }

    /** 这份快照覆盖到那个类吗（见过这个类，才谈得上「它的成员表里有没有这一条」）。 */
    public boolean covers(String className) {
        return declarations.containsKey(normalizeClass(className));
    }

    /** 这个类声明的成员文本（升序）；类不在快照里时为空集，判断「在不在」请用 {@link #covers}。 */
    public Set<String> membersOf(String className) {
        return declarations.getOrDefault(normalizeClass(className), Set.of());
    }

    /** 这个类声明了这个成员吗（成员文本形态见类注释）。 */
    public boolean declares(String className, String memberText) {
        return membersOf(className).contains(memberText);
    }

    /** 快照里的类数（报表的分母之一）。 */
    public int classCount() {
        return declarations.size();
    }

    /** 快照里的成员数（同一成员在多个类各算一次：它是「类 × 成员」的坐标数）。 */
    public int memberCount() {
        int total = 0;
        for (Set<String> members : declarations.values()) {
            total += members.size();
        }
        return total;
    }

    /** 点号与斜杠两种写法统一成内部名（{@code a/b/C}）：两套写法在同一张表里就是两个键。 */
    static String normalizeClass(String className) {
        return className.replace('.', '/');
    }
}
