package org.spongepowered.asm.mixin.injection.struct;

import java.util.HashMap;
import org.objectweb.asm.tree.AnnotationNode;
import org.objectweb.asm.tree.MethodNode;

/**
 * 上游 Mixin 0.8.5 的 {@code org.spongepowered.asm.mixin.injection.struct.InjectorGroupInfo}：
 * 一个 {@code @Group} 的形状（名字 + 至少/至多命中数）。
 *
 * <h2>对齐情况（{@code javap} 原文，0.8.5，我们声明的那一段）</h2>
 *
 * <pre>
 * public class InjectorGroupInfo {
 *   public InjectorGroupInfo(java.lang.String);
 *   public java.lang.String getName(); public int getMinRequired(); public int getMaxAllowed();
 *   public boolean isDefault(); public java.lang.String toString();
 *   public static final class Map extends java.util.HashMap&lt;String, InjectorGroupInfo&gt; {
 *     public InjectorGroupInfo forName(java.lang.String);
 *   }
 * }
 * </pre>
 *
 * <p><b>实现了</b>：名字/上下限/isDefault 三个访问器、{@link Map#forName}（同名的组拿回同一个实例，
 * 这与上游一致：组是按名字聚合的）。
 *
 * <p><b>没实现</b>：{@code inject()}（那一条组内计数判定的落地）与 {@code Map#validateAll()} /
 * {@code parseGroup(...)} 的注解读取——它们要注入上下文；不声明即
 * {@code NoSuchMethodError}，不会让「组内一条都没命中」静默通过。
 */
public class InjectorGroupInfo {

    private final String name;

    private final boolean defaultGroup;

    private int minRequired = -1;

    private int maxAllowed = -1;

    public InjectorGroupInfo(String name) {
        this(name, false);
    }

    InjectorGroupInfo(String name, boolean defaultGroup) {
        this.name = name == null ? "" : name;
        this.defaultGroup = defaultGroup;
    }

    public String getName() {
        return name;
    }

    public int getMinRequired() {
        return minRequired;
    }

    public int getMaxAllowed() {
        return maxAllowed;
    }

    public boolean isDefault() {
        return defaultGroup;
    }

    /** 上游语义：把 {@code @Group} 上的上下限记进来（{@code -1} 表示这一端不限）。 */
    public void setLimits(int min, int max) {
        this.minRequired = min;
        this.maxAllowed = max;
    }

    @Override
    public String toString() {
        return "InjectorGroupInfo[" + name + " " + minRequired + "–" + maxAllowed + "]";
    }

    /** 名字 → 组。上游同样的聚合语义：问同一个名字拿回同一个组。 */
    public static final class Map extends HashMap<String, InjectorGroupInfo> {

        private static final long serialVersionUID = 1L;

        public InjectorGroupInfo forName(String name) {
            return computeIfAbsent(name == null ? "" : name, InjectorGroupInfo::new);
        }

        /** 上游会读 {@code @Group} 的元素；我们只取名字与上下限，注解读取本身在注入层。 */
        public InjectorGroupInfo parseGroup(MethodNode method, String defaultName) {
            return forName(defaultName);
        }

        /** 同上：注解形态的入口，名字缺省时用 {@code defaultName}。 */
        public InjectorGroupInfo parseGroup(AnnotationNode annotation, String defaultName) {
            return forName(defaultName);
        }
    }
}
