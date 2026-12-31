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

    /**
     * 生产接线（类表视图）：宿主/模组类字节直接建清单——与 {@code InjectionEngine#inventoryOf} 同一来源
     * （{@link HostMembers} 的 {@code visibleMembers} / {@code ownMembers}），不另起一套成员判据。
     *
     * <p>Extras 族（MixinExtras 七族）的裸名选择器唯一解析用这一条：ExtrasStage 手上是类字节表
     * （宿主 + 模组 + 本轮已改写），拿它建出的清单与注入点族解析核对用的那份逐字一致——
     * 两条解析路径对「宿主有没有这个成员」必须给出同一个答案，各建一份就是漂移的温床。
     *
     * <p>只收 class 文件（魔数 {@code CA FE BA BE}，与引擎同一道筛）：类表里可能混着非 class 的条目，
     * {@link HostMembers#of} 读到它们会抛。清单本身为空（类表里没有 class）不报错——调用方对
     * 「清单里没有这个类」有专门的拒绝码，空清单在那里按 {@code TARGET_CLASS_ABSENT} 落。
     */
    public static TargetMethodInventory ofClassTable(Map<String, byte[]> classTable) {
        Map<String, byte[]> classes = new TreeMap<>();
        for (Map.Entry<String, byte[]> entry : classTable.entrySet()) {
            if (isClassFile(entry.getValue())) {
                classes.put(entry.getKey().replace('.', '/'), entry.getValue());
            }
        }
        HostMembers members = HostMembers.of(classes);
        Map<String, Set<String>> visible = new TreeMap<>();
        Map<String, Set<String>> own = new TreeMap<>();
        for (String name : classes.keySet()) {
            visible.put(name, members.visibleMembers(name));
            // 构造器与静态初始化器不继承：{@code "<init>"} 这类名字的唯一性判定只认自己声明的那一份。
            own.put(name, members.ownMembers(name));
        }
        return of(visible, own);
    }

    /** class 文件魔数（与 {@code InjectionEngine#isClassFile} 同一判据；那份是 private，此处保持同一口径）。 */
    private static boolean isClassFile(byte[] bytes) {
        return bytes != null && bytes.length >= 4
                && (bytes[0] & 0xFF) == 0xCA
                && (bytes[1] & 0xFF) == 0xFE
                && (bytes[2] & 0xFF) == 0xBA
                && (bytes[3] & 0xFF) == 0xBE;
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
