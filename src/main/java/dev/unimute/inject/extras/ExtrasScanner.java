package dev.unimute.inject.extras;

import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.function.Consumer;
import org.objectweb.asm.AnnotationVisitor;
import org.objectweb.asm.ClassReader;
import org.objectweb.asm.ClassVisitor;
import org.objectweb.asm.MethodVisitor;
import org.objectweb.asm.Opcodes;
import org.objectweb.asm.Type;

/**
 * 读一个 Mixin 类字节码里加载器需要的那几格：{@code @Mixin} 的目标类，以及每个方法上挂的注解元素。
 *
 * <p>为什么自己读而不是复用 {@code inject/MixinScanner}：那个类是包内可见的，而 {@code inject/**}
 * 的既有文件在另一条线上正在改（按槽定位的 {@code @ModifyVariable}）。本包按归属只新建文件，
 * 所以扫描这一层自成一份，值形态与 {@code MixinScanner} 对齐（{@code String}/{@code Integer}/
 * {@code Boolean}/{@code List}/{@code Map} 五种），不给任何元素补默认值——注解的缺省值在字节码里
 * 根本不存在，把上游的 {@code default} 当「读到了」会凭空造出一个作者没写的断言。
 */
final class ExtrasScanner {

    private static final String MIXIN = "Lorg/spongepowered/asm/mixin/Mixin;";
    private static final String DEBUG = "Lorg/spongepowered/asm/mixin/Debug;";

    private ExtrasScanner() {
    }

    /** 一个方法上的注解：描述符 + 元素表。 */
    record Annotated(String descriptor, Map<String, Object> elements) {

        Annotated {
            elements = Map.copyOf(elements);
        }
    }

    /** 一个方法声明。 */
    record Handler(String name, String descriptor, int access, List<Annotated> annotations) {

        Handler {
            annotations = List.copyOf(annotations);
        }
    }

    /** 一次扫描的结果。 */
    record Scan(String className, boolean declaresMixin, List<String> targetClasses, List<Handler> handlers,
            boolean debugs) {

        Scan {
            targetClasses = List.copyOf(targetClasses);
            handlers = List.copyOf(handlers);
        }
    }

    /**
     * 扫描类字节码。
     *
     * @throws RuntimeException 字节码不可解析（调用方落成 {@code UNREADABLE_CLASS}）
     */
    static Scan scan(byte[] classBytes) {
        Collector collector = new Collector();
        new ClassReader(classBytes).accept(collector, ClassReader.SKIP_CODE | ClassReader.SKIP_DEBUG
                | ClassReader.SKIP_FRAMES);
        return collector.toScan();
    }

    private static final class Collector extends ClassVisitor {

        private String className = "";
        private boolean declaresMixin;
        private boolean debugs;
        private final List<String> targets = new ArrayList<>();
        private final List<Handler> handlers = new ArrayList<>();

        Collector() {
            super(Opcodes.ASM9);
        }

        @Override
        public void visit(int version, int access, String name, String signature, String superName,
                String[] interfaces) {
            this.className = name.replace('/', '.');
        }

        @Override
        public AnnotationVisitor visitAnnotation(String descriptor, boolean visible) {
            if (MIXIN.equals(descriptor)) {
                declaresMixin = true;
                return new Mapper(elements -> {
                    collectTypeList(elements.get("value"));
                    collectNames(elements.get("targets"));
                });
            }
            if (DEBUG.equals(descriptor)) {
                debugs = true;
            }
            return null;
        }

        private void collectTypeList(Object value) {
            if (value instanceof List<?> list) {
                for (Object element : list) {
                    if (element instanceof String internal && !internal.isBlank()) {
                        targets.add(internal.replace('/', '.'));
                    }
                }
            }
        }

        private void collectNames(Object value) {
            if (value instanceof List<?> list) {
                for (Object element : list) {
                    if (element instanceof String text && !text.isBlank()) {
                        targets.add(text.trim());
                    }
                }
            }
        }

        @Override
        public MethodVisitor visitMethod(int access, String name, String descriptor, String signature,
                String[] exceptions) {
            List<Annotated> annotations = new ArrayList<>();
            return new MethodVisitor(Opcodes.ASM9) {
                @Override
                public AnnotationVisitor visitAnnotation(String annotationDescriptor, boolean visible) {
                    return new Mapper(elements -> annotations.add(new Annotated(annotationDescriptor, elements)));
                }

                @Override
                public void visitEnd() {
                    handlers.add(new Handler(name, descriptor, access, annotations));
                }
            };
        }

        Scan toScan() {
            return new Scan(className, declaresMixin, targets, handlers, debugs);
        }
    }

    /**
     * 一条注解 → 一张元素表。
     *
     * <p>值形态固定五种：{@code String}（enum 名也落成字符串）、{@code Integer}、{@code Boolean}、
     * {@code List<Object>}（数组）、{@code Map<String, Object>}（嵌套注解）。别的形状不猜。
     */
    private static final class Mapper extends AnnotationVisitor {

        private final Consumer<Map<String, Object>> sink;
        private final Map<String, Object> elements = new LinkedHashMap<>();

        Mapper(Consumer<Map<String, Object>> sink) {
            super(Opcodes.ASM9);
            this.sink = sink;
        }

        @Override
        public void visit(String name, Object value) {
            put(name, scalar(value));
        }

        @Override
        public void visitEnum(String name, String descriptor, String value) {
            put(name, value);
        }

        @Override
        public AnnotationVisitor visitAnnotation(String name, String descriptor) {
            return new Mapper(nested -> put(name, nested));
        }

        @Override
        public AnnotationVisitor visitArray(String name) {
            List<Object> values = new ArrayList<>();
            return new ArrayFiller(values, () -> put(name, List.copyOf(values)));
        }

        @Override
        public void visitEnd() {
            sink.accept(Map.copyOf(elements));
        }

        private void put(String name, Object value) {
            if (name != null) {
                elements.put(name, value);
            }
        }

        static Object scalar(Object value) {
            if (value instanceof Type type) {
                return type.getInternalName();
            }
            return value;
        }
    }

    /** 数组元素收集器：与 {@link Mapper} 同口径，只是往 {@code List} 里放。 */
    private static final class ArrayFiller extends AnnotationVisitor {

        private final List<Object> values;
        private final Runnable done;

        ArrayFiller(List<Object> values, Runnable done) {
            super(Opcodes.ASM9);
            this.values = values;
            this.done = done;
        }

        @Override
        public void visit(String name, Object value) {
            values.add(Mapper.scalar(value));
        }

        @Override
        public void visitEnum(String name, String descriptor, String value) {
            values.add(value);
        }

        @Override
        public AnnotationVisitor visitAnnotation(String name, String descriptor) {
            return new Mapper(nested -> values.add(nested));
        }

        @Override
        public AnnotationVisitor visitArray(String name) {
            List<Object> nestedValues = new ArrayList<>();
            return new ArrayFiller(nestedValues, () -> values.add(List.copyOf(nestedValues)));
        }

        @Override
        public void visitEnd() {
            done.run();
        }
    }
}
