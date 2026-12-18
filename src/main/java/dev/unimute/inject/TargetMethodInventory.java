package dev.unimute.inject;

import dev.unimute.preflight.host.HostClassIndex;
import java.util.Collections;
import java.util.Map;
import java.util.Optional;
import java.util.Set;
import java.util.TreeMap;
import java.util.TreeSet;

/**
 * 宿主侧"这个类声明了哪些方法"的只读清单，供计划解析核对目标成员是否存在。
 *
 * <p>刻意只有方法表：解析期需要的是「这个类有没有这个方法」。{@code @Accessor} 的目标是字段、
 * {@code @Invoker} 的目标还要求描述符逐字一致，两者的核对都放在改写期
 * （{@link dev.unimute.inject.gen.GeneratedMemberTransform}）——那一刻才拿得到目标类字节，
 * 也才不会把「类存在」当成「字段存在」。
 *
 * <p>返回 {@link Optional} 而不是空集合，是为了把"宿主没有这个类"与"这个类没有这个方法"分成两种拒绝码：
 * 前者的修复动作是补插槽代数或改 {@code @Mixin} 目标，后者是核对选择器。
 */
public interface TargetMethodInventory {

    /** 该类在字节码里声明的方法（{@code name+descriptor}）；空 Optional 表示清单里没有这个类。 */
    Optional<Set<String>> declaredMethods(String targetClass);

    /**
     * 这个类**自己**声明的方法（不含父类/接口）——构造器与静态初始化器不继承，展开它们只认这一份。
     *
     * <p>默认实现退回 {@link #declaredMethods}：只在「清单本身就只有自己那一份」的实现上等价；
     * 生产接线（{@code inventoryOf}）会显式给两份，{@code "<init>"} 的展开走这一条。
     */
    default Optional<Set<String>> ownDeclaredMethods(String targetClass) {
        return declaredMethods(targetClass);
    }

    /** 生产接线：宿主类索引（{@code HostClassIndex}）本身就是这份清单的事实来源。 */
    static TargetMethodInventory ofHostIndex(HostClassIndex index) {
        return index::declaredMethods;
    }

    /** 数据驱动的清单，用于测试与静态表；类名统一规范成点分形式（可见 = 自己，一份两种视图）。 */
    static TargetMethodInventory of(Map<String, Set<String>> declarations) {
        return new Fixed(declarations, declarations);
    }

    /** 两份视图的清单：可见成员（含继承）与自声明成员（构造器/静态初始化器只认这一份）。 */
    static TargetMethodInventory of(Map<String, Set<String>> visible, Map<String, Set<String>> own) {
        return new Fixed(visible, own);
    }

    /** 不可变的固定清单。 */
    final class Fixed implements TargetMethodInventory {

        private final Map<String, Set<String>> declarations;
        private final Map<String, Set<String>> ownDeclarations;

        private Fixed(Map<String, Set<String>> declarations, Map<String, Set<String>> ownDeclarations) {
            this.declarations = normalized(declarations);
            this.ownDeclarations = normalized(ownDeclarations);
        }

        private static Map<String, Set<String>> normalized(Map<String, Set<String>> source) {
            Map<String, Set<String>> copy = new TreeMap<>();
            for (Map.Entry<String, Set<String>> entry : source.entrySet()) {
                copy.put(entry.getKey().replace('/', '.'), new TreeSet<>(entry.getValue()));
            }
            return Collections.unmodifiableMap(copy);
        }

        @Override
        public Optional<Set<String>> ownDeclaredMethods(String targetClass) {
            return Optional.ofNullable(ownDeclarations.get(targetClass.replace('/', '.'))).map(Set::copyOf);
        }

        @Override
        public Optional<Set<String>> declaredMethods(String targetClass) {
            return Optional.ofNullable(declarations.get(targetClass.replace('/', '.')))
                    .map(Set::copyOf);
        }
    }
}
