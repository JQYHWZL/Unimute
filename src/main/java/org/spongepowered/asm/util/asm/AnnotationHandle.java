package org.spongepowered.asm.util.asm;

import java.util.ArrayList;
import java.util.List;
import org.objectweb.asm.Type;
import org.objectweb.asm.tree.AnnotationNode;

/**
 * 机械移植自 Mixin 0.8.5 的 {@code org.spongepowered.asm.util.asm.AnnotationHandle}：
 * {@link IAnnotationHandle} 在 ASM {@link AnnotationNode} 上的实现。
 *
 * <p>上游这个类就在 {@code util/asm} 包里、由 {@code AnnotatedMethodInfo#getAnnotation()} 造出来。
 * 我们此前只答了接口、没有实现方，于是 {@code getAnnotation()} 一类的调用无处落地；本类把那一格补上。
 *
 * <p><b>取值语义照 ASM 的存储形态</b>：{@code AnnotationNode#values} 是 {@code [键, 值, 键, 值, …]}，
 * 值可能是 {@code Type}、{@code AnnotationNode}、{@code List}（数组）或普通常量。取值时按这三种形态分辨，
 * 不按「猜类型再强转」——强转失败会抛 {@code ClassCastException}，而模组只会看到一次与我们无关的崩溃。
 *
 * <p><b>没实现</b>：上游的 {@code getValue(String)}／{@code getBoolean/getInt/…} 一族带名字的取值，
 * 与本仓 {@link IAnnotationHandle} 的口径一致（那个接口没声明它们）。要一个不认识的键时给 {@code null}，
 * 那是「这个注解没这一项」，不是我们编的默认值。
 */
public final class AnnotationHandle implements IAnnotationHandle {

    private final AnnotationNode annotation;

    private AnnotationHandle(AnnotationNode annotation) {
        this.annotation = annotation;
    }

    /** 造一个句柄；{@code null} 表示「这条注解不存在」，句柄本身仍然成立（{@link #exists()} 为假）。 */
    public static IAnnotationHandle of(AnnotationNode annotation) {
        return new AnnotationHandle(annotation);
    }

    @Override
    public boolean exists() {
        return this.annotation != null;
    }

    @Override
    public String getDesc() {
        return this.annotation == null ? null : this.annotation.desc;
    }

    /** 上游: 注解自身的取值（无键形态）——就是那条注解节点；没有注解时 {@code null}。 */
    @Override
    public Object getValue() {
        return this.annotation;
    }

    @Override
    public Type getTypeValue(String key) {
        Object value = raw(key);
        return value instanceof Type type ? type : null;
    }

    @Override
    public IAnnotationHandle getAnnotation(String key) {
        Object value = raw(key);
        return value instanceof AnnotationNode node ? new AnnotationHandle(node) : null;
    }

    @Override
    public List<IAnnotationHandle> getAnnotationList(String key) {
        List<IAnnotationHandle> handles = new ArrayList<>();
        for (Object element : elements(key)) {
            if (element instanceof AnnotationNode node) {
                handles.add(new AnnotationHandle(node));
            }
        }
        return handles;
    }

    @Override
    public List<Type> getTypeList(String key) {
        List<Type> types = new ArrayList<>();
        for (Object element : elements(key)) {
            if (element instanceof Type type) {
                types.add(type);
            }
        }
        return types;
    }

    /** 键对应的原始值；没有这一项、或不是注解时 {@code null}。 */
    private Object raw(String key) {
        List<Object> values = values();
        if (values.isEmpty()) {
            return null;
        }
        for (int index = 0; index + 1 < values.size(); index += 2) {
            if (!key.equals(values.get(index))) {
                continue;
            }
            Object value = values.get(index + 1);
            return value instanceof List<?> list ? null : value;
        }
        return null;
    }

    /** 数组形态的元素；不是数组时给空表（「这一项没有元素」与「我们没读」在这里是同一个事实）。 */
    private List<?> elements(String key) {
        List<Object> values = values();
        for (int index = 0; index + 1 < values.size(); index += 2) {
            if (key.equals(values.get(index)) && values.get(index + 1) instanceof List<?> list) {
                return list;
            }
        }
        return List.of();
    }

    /** 注解的 {@code [键, 值, …]} 表；没有注解（或注解没有取值）时是空表。 */
    private List<Object> values() {
        return this.annotation == null || this.annotation.values == null ? List.of() : this.annotation.values;
    }
    /** 键对应的原始值（含数组形态）；不存在时 {@code null}。 */
    private Object lookup(String key) {
        List<Object> values = values();
        for (int index = 0; index + 1 < values.size(); index += 2) {
            if (key.equals(values.get(index))) {
                return values.get(index + 1);
            }
        }
        return null;
    }

    @Override
    @SuppressWarnings("unchecked")
    public <T> T getValue(String key, T defaultValue) {
        Object value = lookup(key);
        return value != null ? (T) value : defaultValue;
    }

    @Override
    @SuppressWarnings("unchecked")
    public <T> T getValue(String key) {
        return (T) lookup(key);
    }

    @Override
    @SuppressWarnings("unchecked")
    public <T> List<T> getList(String key) {
        Object value = lookup(key);
        if (value instanceof List<?> list) {
            return (List<T>) list;
        }
        List<T> single = new ArrayList<>();
        if (value != null) {
            single.add((T) value);
        }
        return single;
    }

    @Override
    public <T> List<T> getList() {
        return getList("value");
    }

    @Override
    public boolean getBoolean(String key, boolean defaultValue) {
        Object value = lookup(key);
        return value instanceof Boolean flag ? flag : defaultValue;
    }
}
