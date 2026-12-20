package org.spongepowered.asm.mixin.injection.selectors;

import java.util.ArrayList;
import java.util.Collections;
import java.util.Iterator;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Set;
import org.objectweb.asm.tree.ClassNode;

/**
 * 上游 Mixin <b>0.8.7</b> 的 {@code org.spongepowered.asm.mixin.injection.selectors.TargetSelectors}：
 * 一组选择器 + 「在这一批目标里找到它们」的入口。
 *
 * <h2>版本来源（这里必须单独说明）</h2>
 *
 * <p>本类在 **Mixin 0.8.5 里不存在**（`javap` 报找不到），引用它的制品带的是更新的 mixin。
 * 因此本垫片按 **0.8.7** 的 `javap` 原文对齐，而不是拿 0.8.5 的形状硬凑。
 *
 * <h2>对齐情况（{@code javap} 原文，0.8.7，我们声明的那一段）</h2>
 *
 * <pre>
 * public class TargetSelectors implements Iterable&lt;TargetSelectors.SelectedMethod&gt; {
 *   public TargetSelectors(ISelectorContext, ClassNode);
 *   public void parse(Set&lt;ITargetSelector&gt;);
 *   public TargetSelectors addSelector(ITargetSelector);
 *   public int size();
 *   public void clear();
 *   public Iterator&lt;SelectedMethod&gt; iterator();
 *   public void remove(SelectedMethod);
 *   public boolean isPermissivePassEnabled();
 *   public TargetSelectors setPermissivePass(boolean);
 *   public void validate(int, int);
 * }
 * </pre>
 *
 * <p><b>实现了</b>：容器语义（构造、{@code parse}/{@code addSelector}/{@code size}/{@code clear}/
 * {@code iterator}/{@code remove}、permissive 开关）——都是真数据，选中的方法表可读可改。
 *
 * <p><b>没实现</b>：{@code find()} 与 {@code validate(int,int)} 的**匹配**部分。
 * 匹配引擎在我们自己的注入层（{@code dev.unimute.inject} 的解析器），这里：
 * <ul>
 *   <li>{@code find()} 不声明——上游它会真的去遍历目标类匹配选择器；我们声明一个空体会让调用方
 *       以为「找过了、没找到」；</li>
 *   <li>{@code validate(int,int)} 已实现：按上游语义用 min/max 判已选方法的条数，不满足就抛
 *       {@link InvalidSelectorException}（不返回布尔、不静默）。</li>
 * </ul>
 */
public class TargetSelectors implements Iterable<TargetSelectors.SelectedMethod> {

    private final ISelectorContext context;

    private final ClassNode targetClass;

    private final List<ITargetSelector> selectors = new ArrayList<>();

    private final Set<SelectedMethod> selected = new LinkedHashSet<>();

    private boolean permissivePass;

    public TargetSelectors(ISelectorContext context, ClassNode targetClass) {
        this.context = context;
        this.targetClass = targetClass;
    }

    public void parse(Set<ITargetSelector> parsed) {
        selectors.clear();
        selected.clear();
        if (parsed != null) {
            selectors.addAll(parsed);
        }
    }

    public TargetSelectors addSelector(ITargetSelector selector) {
        if (selector == null) {
            throw new IllegalArgumentException("选择器不得为空：上游把 null 当成调用方算错了");
        }
        selectors.add(selector);
        return this;
    }

    public int size() {
        return selectors.size();
    }

    public void clear() {
        selectors.clear();
        selected.clear();
    }

    @Override
    public Iterator<SelectedMethod> iterator() {
        return Collections.unmodifiableSet(selected).iterator();
    }

    public void remove(SelectedMethod method) {
        selected.remove(method);
    }

    public boolean isPermissivePassEnabled() {
        return permissivePass;
    }

    public TargetSelectors setPermissivePass(boolean permissivePass) {
        this.permissivePass = permissivePass;
        return this;
    }

    /** 上游语义：已选条数必须落在 {@code [min, max]}（{@code -1} 表示该端不限），否则抛。 */
    public void validate(int min, int max) {
        int count = selected.size();
        if ((min >= 0 && count < min) || (max >= 0 && count > max)) {
            throw new InvalidSelectorException("选择器命中 " + count + " 条，要求 "
                    + (min >= 0 ? min : 0) + "–" + (max >= 0 ? max : "不限")
                    + "（目标类 " + (targetClass == null ? "?" : targetClass.name) + "）");
        }
    }

    /** 供实现方登记一次「选中」：{@code find()} 缺席时，外部匹配结果从这里进来。 */
    public void select(SelectedMethod method) {
        selected.add(method);
    }

    /** 上游的「选中的方法」：名字 + 描述符 + 是否精确匹配。 */
    public static final class SelectedMethod {

        private final String name;

        private final String descriptor;

        private final boolean exactMatch;

        public SelectedMethod(String name, String descriptor, boolean exactMatch) {
            this.name = name;
            this.descriptor = descriptor;
            this.exactMatch = exactMatch;
        }

        public String getName() {
            return name;
        }

        public String getDescriptor() {
            return descriptor;
        }

        public boolean isExactMatch() {
            return exactMatch;
        }

        @Override
        public boolean equals(Object other) {
            return other instanceof SelectedMethod that
                    && that.exactMatch == exactMatch
                    && that.name.equals(name)
                    && that.descriptor.equals(descriptor);
        }

        @Override
        public int hashCode() {
            return (name.hashCode() * 31 + descriptor.hashCode()) * 31 + (exactMatch ? 1 : 0);
        }

        @Override
        public String toString() {
            return name + descriptor + (exactMatch ? " (exact)" : "");
        }
    }
}
