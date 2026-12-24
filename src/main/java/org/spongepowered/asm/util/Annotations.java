package org.spongepowered.asm.util;

import java.lang.annotation.Annotation;
import java.util.ArrayList;
import java.util.Collections;
import java.util.List;
import java.util.ListIterator;
import java.util.Objects;
import org.objectweb.asm.Type;
import org.objectweb.asm.tree.AnnotationNode;
import org.objectweb.asm.tree.ClassNode;
import org.objectweb.asm.tree.FieldNode;
import org.objectweb.asm.tree.MethodNode;

/**
 *
 * upstream: Mixin 0.8.5 org.spongepowered.asm.util.Annotations —— 本类的返回 null / 兜底返回一律按上游语义，不是我们的降级。
 * 这一行必须**顶格**（只允许前面有 `*` 和空格）：静态检查的垫片范围豁免只认它，写成 `<p><b>upstream:` 一类嵌在正文里的形态不算凭据。
 * 这里的 {@code null} 是上游语义（「注解不在」「值不是常量」），模组字节码按它分支，**不得**改成 {@code Optional}——
 * 那会让模组看见与上游不同的语义，而豁免只管「照上游写」，不管「我们换个写法把它藏掉」。
 * 机械移植自 Mixin 0.8.5 的 {@code org.spongepowered.asm.util.Annotations}：从 ASM 的
 * {@link AnnotationNode} 里按名字取值的读侧工具（语料 32 个制品、196 处引用）。
 *
 * <p>为什么注入器作者离不开它：注入器解析 {@code @At}、{@code @Inject} 时手里只有 ASM 的注解节点，
 * 取一个 `value` 要自己走一遍「名字/值成对」的 list。上游把这层封装成
 * {@code getValue}/{@code getVisible}/{@code getInvisible}，模组照它写自己的解析。
 *
 * <p><b>已实现（与上游逐方法同义）</b>：{@code getValue} 的五个重载（含枚举取值的两个）、
 * {@code getVisible}/{@code getInvisible} 的类/方法/字段重载、{@code setValue}。
 * <b>未声明</b>：{@code getAnnotationValue}/{@code getDescriptor}/{@code handle*}/{@code write*} 一族
 * ——它们要 {@code IAnnotationHandle}（我们没作答的类型），模组调它们在链接期拿 {@code NoSuchMethodError}。
 * upstream: Mixin 0.8.5（1.20.1 世代）{@code org.spongepowered.asm.util.Annotations}。
 * 本类成员<b>不是我们的设计</b>：{@code null} 表示「这个注解不在」「这个值不是常量」这类上游语义，
 * 模组字节码按它分支。所以这些返回 {@code null} 的写法<b>不得</b>改成 {@code Optional}——
 * 那会让模组看见与上游不同的语义，而闸门对这类形态的豁免正是以这条为准。
 */
public final class Annotations {

    private Annotations() {
    }

    /** 上游: {@code visibleAnnotations} 里按注解类型找。 */
    public static AnnotationNode getVisible(MethodNode method, Class<? extends Annotation> annotationClass) {
        return get(method.visibleAnnotations, Type.getDescriptor(annotationClass));
    }

    /** 上游: {@code invisibleAnnotations} 里按注解类型找。 */
    public static AnnotationNode getInvisible(MethodNode method, Class<? extends Annotation> annotationClass) {
        return get(method.invisibleAnnotations, Type.getDescriptor(annotationClass));
    }

    /** 上游: 字段上的可见注解。 */
    public static AnnotationNode getVisible(FieldNode field, Class<? extends Annotation> annotationClass) {
        return get(field.visibleAnnotations, Type.getDescriptor(annotationClass));
    }

    /** 上游: 字段上的不可见注解。 */
    public static AnnotationNode getInvisible(FieldNode field, Class<? extends Annotation> annotationClass) {
        return get(field.invisibleAnnotations, Type.getDescriptor(annotationClass));
    }

    /** 上游: 类上的可见注解。 */
    public static AnnotationNode getVisible(ClassNode classNode, Class<? extends Annotation> annotationClass) {
        return get(classNode.visibleAnnotations, Type.getDescriptor(annotationClass));
    }

    /** 上游: 类上的不可见注解。 */
    public static AnnotationNode getInvisible(ClassNode classNode, Class<? extends Annotation> annotationClass) {
        return get(classNode.invisibleAnnotations, Type.getDescriptor(annotationClass));
    }

    public static AnnotationNode get(List<AnnotationNode> annotations, String descriptor) {
        if (annotations == null) {
            return null;
        }
        for (AnnotationNode annotation : annotations) {
            if (descriptor.equals(annotation.desc)) {
                return annotation;
            }
        }
        return null;
    }

    /** 上游: 取 {@code value} 那一项。 */
    public static <T> T getValue(AnnotationNode annotation) {
        return getValue(annotation, "value");
    }

    /** 上游: 取 {@code key} 的值，缺席时给默认值。 */
    public static <T> T getValue(AnnotationNode annotation, String key, T defaultValue) {
        T value = getValue(annotation, key);
        return value != null ? value : defaultValue;
    }

    /** 上游: 取 {@code key} 的值，缺席时取该注解声明里的默认值（反射 {@code getDefaultValue}）。 */
    public static <T> T getValue(AnnotationNode annotation, String key, Class<?> annotationClass) {
        Objects.requireNonNull(annotationClass, "annotationClass cannot be null");
        T value = getValue(annotation, key);
        if (value != null) {
            return value;
        }
        try {
            @SuppressWarnings("unchecked")
            T fallback = (T) annotationClass.getDeclaredMethod(key).getDefaultValue();
            return fallback;
        } catch (NoSuchMethodException absent) {
            return null;
        }
    }

    /** 上游: 取 {@code key} 的原始值（ASM 的「名字/值」成对列表里找）。 */
    public static <T> T getValue(AnnotationNode annotation, String key) {
        boolean next = false;
        if (annotation == null || annotation.values == null) {
            return null;
        }
        for (Object obj : annotation.values) {
            if (next) {
                @SuppressWarnings("unchecked")
                T value = (T) obj;
                return value;
            }
            if (key.equals(obj)) {
                next = true;
            }
        }
        return null;
    }

    /** 上游: 枚举取值（ASM 里是 {@code [名称, 描述符]} 或它的列表）。 */
    public static <T extends Enum<T>> T getValue(AnnotationNode annotation, String key, Class<T> enumClass, T defaultValue) {
        String[] value = getValue(annotation, key);
        return value == null ? defaultValue : toEnumValue(enumClass, value);
    }

    /** 上游: 列表取值（单值时包成列表，缺席给空列表）。 */
    public static <T> List<T> getValue(AnnotationNode annotation, String key, boolean notNull) {
        Object value = Annotations.<Object>getValue(annotation, key);
        if (value instanceof List) {
            @SuppressWarnings("unchecked")
            List<T> list = (List<T>) value;
            return list;
        }
        if (value != null) {
            List<T> list = new ArrayList<>();
            @SuppressWarnings("unchecked")
            T single = (T) value;
            list.add(single);
            return list;
        }
        return Collections.emptyList();
    }

    /** 上游: 枚举列表取值。 */
    public static <T extends Enum<T>> List<T> getValue(
            AnnotationNode annotation, String key, boolean notNull, Class<T> enumClass) {
        Object value = Annotations.<Object>getValue(annotation, key);
        if (value instanceof List) {
            List<T> list = new ArrayList<>();
            for (ListIterator<Object> iter = ((List<Object>) value).listIterator(); iter.hasNext();) {
                @SuppressWarnings("unchecked")
                String[] name = (String[]) iter.next();
                list.add(toEnumValue(enumClass, name));
            }
            return list;
        }
        if (value instanceof String[]) {
            return List.of(toEnumValue(enumClass, (String[]) value));
        }
        return Collections.emptyList();
    }

    /** 上游: 写回一个值（名字不存在就追加一对）。 */
    public static void setValue(AnnotationNode annotation, String key, Object value) {
        if (annotation.values == null) {
            annotation.values = new ArrayList<>();
        }
        for (int index = 0; index < annotation.values.size(); index += 2) {
            if (key.equals(annotation.values.get(index))) {
                annotation.values.set(index + 1, value);
                return;
            }
        }
        annotation.values.add(key);
        annotation.values.add(value);
    }

    private static <T extends Enum<T>> T toEnumValue(Class<T> enumClass, String[] name) {
        return Enum.valueOf(enumClass, name[0]);
    }
    // region generated by tools/shim-gen from org.spongepowered:mixin:0.8.5 sha256=ca15a907e4d1f6b38cefed51d7df96a83347dcfb0bc8ced53111519e991d887d；不要手改，改请改生成器
    public static org.objectweb.asm.tree.AnnotationNode getParameter(java.util.List[] a0, java.lang.String a1, int a2) {
        throw new UnsupportedOperationException(dev.unimute.host.HostFailure.SHIM_MEMBER_UNIMPLEMENTED + " 本成员由 shim-gen 生成、语义未实现 org.spongepowered.asm.util.Annotations#getParameter([Ljava/util/List;Ljava/lang/String;I)Lorg/objectweb/asm/tree/AnnotationNode;");
    }
    public static java.lang.String getSimpleName(java.lang.Class a0) {
        throw new UnsupportedOperationException(dev.unimute.host.HostFailure.SHIM_MEMBER_UNIMPLEMENTED + " 本成员由 shim-gen 生成、语义未实现 org.spongepowered.asm.util.Annotations#getSimpleName(Ljava/lang/Class;)Ljava/lang/String;");
    }
    public static java.lang.String getSimpleName(org.objectweb.asm.tree.AnnotationNode a0) {
        throw new UnsupportedOperationException(dev.unimute.host.HostFailure.SHIM_MEMBER_UNIMPLEMENTED + " 本成员由 shim-gen 生成、语义未实现 org.spongepowered.asm.util.Annotations#getSimpleName(Lorg/objectweb/asm/tree/AnnotationNode;)Ljava/lang/String;");
    }
    public static org.objectweb.asm.tree.AnnotationNode getSingleInvisible(org.objectweb.asm.tree.MethodNode a0, java.lang.Class[] a1) {
        throw new UnsupportedOperationException(dev.unimute.host.HostFailure.SHIM_MEMBER_UNIMPLEMENTED + " 本成员由 shim-gen 生成、语义未实现 org.spongepowered.asm.util.Annotations#getSingleInvisible(Lorg/objectweb/asm/tree/MethodNode;[Ljava/lang/Class;)Lorg/objectweb/asm/tree/AnnotationNode;");
    }
    public static org.objectweb.asm.tree.AnnotationNode getSingleVisible(org.objectweb.asm.tree.MethodNode a0, java.lang.Class[] a1) {
        throw new UnsupportedOperationException(dev.unimute.host.HostFailure.SHIM_MEMBER_UNIMPLEMENTED + " 本成员由 shim-gen 生成、语义未实现 org.spongepowered.asm.util.Annotations#getSingleVisible(Lorg/objectweb/asm/tree/MethodNode;[Ljava/lang/Class;)Lorg/objectweb/asm/tree/AnnotationNode;");
    }
    public static org.objectweb.asm.tree.AnnotationNode getVisibleParameter(org.objectweb.asm.tree.MethodNode a0, java.lang.Class a1, int a2) {
        throw new UnsupportedOperationException(dev.unimute.host.HostFailure.SHIM_MEMBER_UNIMPLEMENTED + " 本成员由 shim-gen 生成、语义未实现 org.spongepowered.asm.util.Annotations#getVisibleParameter(Lorg/objectweb/asm/tree/MethodNode;Ljava/lang/Class;I)Lorg/objectweb/asm/tree/AnnotationNode;");
    }
    public static void setInvisible(org.objectweb.asm.tree.FieldNode a0, java.lang.Class a1, java.lang.Object[] a2) {
        throw new UnsupportedOperationException(dev.unimute.host.HostFailure.SHIM_MEMBER_UNIMPLEMENTED + " 本成员由 shim-gen 生成、语义未实现 org.spongepowered.asm.util.Annotations#setInvisible(Lorg/objectweb/asm/tree/FieldNode;Ljava/lang/Class;[Ljava/lang/Object;)V");
    }
    public static void setInvisible(org.objectweb.asm.tree.MethodNode a0, java.lang.Class a1, java.lang.Object[] a2) {
        throw new UnsupportedOperationException(dev.unimute.host.HostFailure.SHIM_MEMBER_UNIMPLEMENTED + " 本成员由 shim-gen 生成、语义未实现 org.spongepowered.asm.util.Annotations#setInvisible(Lorg/objectweb/asm/tree/MethodNode;Ljava/lang/Class;[Ljava/lang/Object;)V");
    }
    public static class Handle implements org.spongepowered.asm.util.asm.IAnnotationHandle {
        public boolean exists() {
            throw new UnsupportedOperationException(dev.unimute.host.HostFailure.SHIM_MEMBER_UNIMPLEMENTED + " 本成员由 shim-gen 生成、语义未实现 org.spongepowered.asm.util.Annotations.Handle#exists()Z");
        }
        public org.spongepowered.asm.util.asm.IAnnotationHandle getAnnotation(java.lang.String a0) {
            throw new UnsupportedOperationException(dev.unimute.host.HostFailure.SHIM_MEMBER_UNIMPLEMENTED + " 本成员由 shim-gen 生成、语义未实现 org.spongepowered.asm.util.Annotations.Handle#getAnnotation(Ljava/lang/String;)Lorg/spongepowered/asm/util/asm/IAnnotationHandle;");
        }
        public java.util.List getAnnotationList(java.lang.String a0) {
            throw new UnsupportedOperationException(dev.unimute.host.HostFailure.SHIM_MEMBER_UNIMPLEMENTED + " 本成员由 shim-gen 生成、语义未实现 org.spongepowered.asm.util.Annotations.Handle#getAnnotationList(Ljava/lang/String;)Ljava/util/List;");
        }
        public boolean getBoolean(java.lang.String a0, boolean a1) {
            throw new UnsupportedOperationException(dev.unimute.host.HostFailure.SHIM_MEMBER_UNIMPLEMENTED + " 本成员由 shim-gen 生成、语义未实现 org.spongepowered.asm.util.Annotations.Handle#getBoolean(Ljava/lang/String;Z)Z");
        }
        public java.lang.String getDesc() {
            throw new UnsupportedOperationException(dev.unimute.host.HostFailure.SHIM_MEMBER_UNIMPLEMENTED + " 本成员由 shim-gen 生成、语义未实现 org.spongepowered.asm.util.Annotations.Handle#getDesc()Ljava/lang/String;");
        }
        public java.util.List getList() {
            throw new UnsupportedOperationException(dev.unimute.host.HostFailure.SHIM_MEMBER_UNIMPLEMENTED + " 本成员由 shim-gen 生成、语义未实现 org.spongepowered.asm.util.Annotations.Handle#getList()Ljava/util/List;");
        }
        public java.util.List getList(java.lang.String a0) {
            throw new UnsupportedOperationException(dev.unimute.host.HostFailure.SHIM_MEMBER_UNIMPLEMENTED + " 本成员由 shim-gen 生成、语义未实现 org.spongepowered.asm.util.Annotations.Handle#getList(Ljava/lang/String;)Ljava/util/List;");
        }
        public org.objectweb.asm.tree.AnnotationNode getNode() {
            throw new UnsupportedOperationException(dev.unimute.host.HostFailure.SHIM_MEMBER_UNIMPLEMENTED + " 本成员由 shim-gen 生成、语义未实现 org.spongepowered.asm.util.Annotations.Handle#getNode()Lorg/objectweb/asm/tree/AnnotationNode;");
        }
        public java.util.List getTypeList(java.lang.String a0) {
            throw new UnsupportedOperationException(dev.unimute.host.HostFailure.SHIM_MEMBER_UNIMPLEMENTED + " 本成员由 shim-gen 生成、语义未实现 org.spongepowered.asm.util.Annotations.Handle#getTypeList(Ljava/lang/String;)Ljava/util/List;");
        }
        public org.objectweb.asm.Type getTypeValue(java.lang.String a0) {
            throw new UnsupportedOperationException(dev.unimute.host.HostFailure.SHIM_MEMBER_UNIMPLEMENTED + " 本成员由 shim-gen 生成、语义未实现 org.spongepowered.asm.util.Annotations.Handle#getTypeValue(Ljava/lang/String;)Lorg/objectweb/asm/Type;");
        }
        public java.lang.Object getValue() {
            throw new UnsupportedOperationException(dev.unimute.host.HostFailure.SHIM_MEMBER_UNIMPLEMENTED + " 本成员由 shim-gen 生成、语义未实现 org.spongepowered.asm.util.Annotations.Handle#getValue()Ljava/lang/Object;");
        }
        public java.lang.Object getValue(java.lang.String a0) {
            throw new UnsupportedOperationException(dev.unimute.host.HostFailure.SHIM_MEMBER_UNIMPLEMENTED + " 本成员由 shim-gen 生成、语义未实现 org.spongepowered.asm.util.Annotations.Handle#getValue(Ljava/lang/String;)Ljava/lang/Object;");
        }
        public java.lang.Object getValue(java.lang.String a0, java.lang.Object a1) {
            throw new UnsupportedOperationException(dev.unimute.host.HostFailure.SHIM_MEMBER_UNIMPLEMENTED + " 本成员由 shim-gen 生成、语义未实现 org.spongepowered.asm.util.Annotations.Handle#getValue(Ljava/lang/String;Ljava/lang/Object;)Ljava/lang/Object;");
        }
    }
    // endregion generated by tools/shim-gen
}
