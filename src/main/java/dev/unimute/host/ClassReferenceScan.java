package dev.unimute.host;

import java.util.ArrayList;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Map;
import java.util.Objects;
import java.util.Set;
import java.util.TreeMap;
import org.objectweb.asm.ClassReader;
import org.objectweb.asm.ClassVisitor;
import org.objectweb.asm.ConstantDynamic;
import org.objectweb.asm.FieldVisitor;
import org.objectweb.asm.Handle;
import org.objectweb.asm.MethodVisitor;
import org.objectweb.asm.Opcodes;
import org.objectweb.asm.Type;
import org.objectweb.asm.signature.SignatureReader;
import org.objectweb.asm.signature.SignatureVisitor;

/**
 * 「这些字节引用了哪些类型」的**抽取面**：只收事实，不做判定。
 *
 * <p>为什么单独一层、而不是在扫描里现算：CREW 24 要的是「装载完成后全量扫一遍，缺类立刻列清单」，
 * 而「引用了谁」与「这个名字解析得到吗」是两件事——前者只看字节，后者要问名字查询面
 * （{@code NameQuery}）。分开之后，抽取这一半可以在没有映射表时照样跑，出货清单的
 * <b>引用总数</b>永远是真实的分母，不会因为缺表变成 0。
 *
 * <p><b>只收类型引用，不收字符串常量。</b>类名出现在字符串里算不算消费取决于它后面喂给谁
 * （{@code Class.forName} 算、日志不算），那是判定的活；这里把它留在外面，免得造出一堆假引用。
 *
 * <p><b>顺序稳定。</b>{@link #collect(Map)} 按引用者、再按目标、再按位置排序并去重，
 * 同一份输入两次跑出来逐字相同——报表要能对得上两次读数。
 */
public final class ClassReferenceScan {

    private ClassReferenceScan() {}

    /**
     * 一条类型引用。
     *
     * @param referrer 引用者内部名（哪个类的字节里出现的）
     * @param target   被引用的类型内部名（数组已剥到元素类型；基本类型不进这个清单）
     * @param where    位置标签，例：{@code super}、{@code field:desc}、{@code method:desc}、
     *                 {@code insn:NEW}、{@code ldc:type}、{@code indy:bsm}
     */
    public record Reference(String referrer, String target, String where) {
        public Reference {
            referrer = Objects.requireNonNull(referrer, "reference.referrer");
            target = Objects.requireNonNull(target, "reference.target");
            where = Objects.requireNonNull(where, "reference.where");
        }
    }

    /** 一个类的字节里出现的全部类型引用（顺序即扫描顺序，未去重）。 */
    public static List<Reference> of(String internalName, byte[] bytes) {
        Objects.requireNonNull(internalName, "scan.internalName");
        Objects.requireNonNull(bytes, "scan.bytes");
        Collector collector = new Collector(internalName);
        new ClassReader(bytes).accept(collector, ClassReader.SKIP_FRAMES);
        return List.copyOf(collector.references);
    }

    /**
     * 一批类（内部名 → 字节）的全部引用，**稳定排序 + 去重**。
     *
     * @return 按 {@code referrer}、{@code target}、{@code where} 三级排序的清单
     */
    public static List<Reference> collect(Map<String, byte[]> classes) {
        Objects.requireNonNull(classes, "scan.classes");
        Set<Reference> unique = new LinkedHashSet<>();
        for (Map.Entry<String, byte[]> entry : new TreeMap<>(classes).entrySet()) {
            unique.addAll(of(entry.getKey(), entry.getValue()));
        }
        List<Reference> sorted = new ArrayList<>(unique);
        sorted.sort(java.util.Comparator.comparing(Reference::referrer)
                .thenComparing(Reference::target)
                .thenComparing(Reference::where));
        return List.copyOf(sorted);
    }

    /** 内部名归一：数组剥到元素、基本类型与 {@code null} 丢掉。 */
    static String internalNameOf(Type type) {
        Type element = type;
        while (element.getSort() == Type.ARRAY) {
            element = element.getElementType();
        }
        if (element.getSort() != Type.OBJECT) {
            return null;
        }
        return element.getInternalName();
    }

    private static final class Collector extends ClassVisitor {

        private final String referrer;

        private final List<Reference> references = new ArrayList<>();

        Collector(String referrer) {
            super(Opcodes.ASM9);
            this.referrer = referrer;
        }

        private void add(String target, String where) {
            if (target != null && !target.isEmpty()) {
                references.add(new Reference(referrer, target, where));
            }
        }

        private void addType(Type type, String where) {
            add(internalNameOf(type), where);
        }

        private void addDescriptor(String descriptor, String where) {
            java.util.Optional.ofNullable(descriptor)
                    .filter(text -> !text.isEmpty())
                    .ifPresent(text -> {
                        addType(Type.getType(text), where + ":return");
                        for (Type argument : Type.getArgumentTypes(text)) {
                            addType(argument, where + ":param");
                        }
                    });
        }

        /**
         * 字段描述符与方法描述符共用这一个入口：**按 sort 分派**，不按调用方的意图分派。
         *
         * <p>取方法描述符却只走 {@code Type.getType(...)} 的那一半，会把一个方法引用整个丢掉
         * （`(Lfoo/Bar;)V` 的 sort 是 METHOD，不是 OBJECT）——那正是「清单里少了半张表还很干净」的形态。
         */
        private void addFieldDescriptor(String descriptor, String where) {
            Type type = java.util.Optional.ofNullable(descriptor)
                    .filter(text -> !text.isEmpty())
                    .map(Type::getType)
                    .orElseThrow(() -> new IllegalStateException(
                            "字段/方法描述符是空值：调用方必须按「有没有」分派（" + where + "），空值到这里说明上游判据漏了一档"));
            java.util.Optional.of(type)
                    .filter(found -> found.getSort() == Type.METHOD)
                    .ifPresentOrElse(found -> {
                        addType(found.getReturnType(), where + ":return");
                        for (Type argument : found.getArgumentTypes()) {
                            addType(argument, where + ":param");
                        }
                    }, () -> addType(type, where));
        }

        private void addSignature(String signature, String where) {
            java.util.Optional.ofNullable(signature)
                    .filter(text -> !text.isEmpty())
                    .ifPresent(text -> new SignatureReader(text).accept(new SignatureVisitor(Opcodes.ASM9) {
                        @Override
                        public void visitClassType(String name) {
                            add(name, where);
                        }

                        @Override
                        public void visitInnerClassType(String name) {
                            add(name, where);
                        }
                    }));
        }

        private void addAnnotation(String descriptor) {
            addFieldDescriptor(descriptor, "annotation");
        }

        @Override
        public void visit(int version, int access, String name, String signature, String superName,
                String[] interfaces) {
            add(superName, "super");
            if (interfaces != null) {
                for (String implemented : interfaces) {
                    add(implemented, "interface");
                }
            }
            addSignature(signature, "signature");
        }

        @Override
        public FieldVisitor visitField(int access, String name, String descriptor, String signature, Object value) {
            addFieldDescriptor(descriptor, "field:" + name);
            addSignature(signature, "field-signature:" + name);
            return null;
        }

        @Override
        public MethodVisitor visitMethod(int access, String name, String descriptor, String signature,
                String[] exceptions) {
            addDescriptor(descriptor, "method:" + name);
            addSignature(signature, "method-signature:" + name);
            if (exceptions != null) {
                for (String thrown : exceptions) {
                    add(thrown, "throws:" + name);
                }
            }
            return new MethodCollector(this::add, this::addFieldDescriptor, this::addAnnotation);
        }

        @Override
        public org.objectweb.asm.AnnotationVisitor visitAnnotation(String descriptor, boolean visible) {
            addAnnotation(descriptor);
            return null;
        }

        @Override
        public void visitInnerClass(String name, String outerName, String innerName, int access) {
            add(name, "inner-class");
            add(outerName, "inner-class-outer");
        }
    }

    /** 方法体里的引用：只有指令与注解，签名已在 {@link Collector#visitMethod} 那一层收过。 */
    private static final class MethodCollector extends MethodVisitor {

        private final java.util.function.BiConsumer<String, String> addTarget;

        private final java.util.function.BiConsumer<String, String> addFieldDescriptor;

        private final java.util.function.Consumer<String> addAnnotation;

        MethodCollector(java.util.function.BiConsumer<String, String> addTarget,
                java.util.function.BiConsumer<String, String> addFieldDescriptor,
                java.util.function.Consumer<String> addAnnotation) {
            super(Opcodes.ASM9);
            this.addTarget = addTarget;
            this.addFieldDescriptor = addFieldDescriptor;
            this.addAnnotation = addAnnotation;
        }

        @Override
        public void visitTypeInsn(int opcode, String type) {
            addTarget.accept(type, "insn:" + opcodeName(opcode));
        }

        @Override
        public void visitFieldInsn(int opcode, String owner, String name, String descriptor) {
            addTarget.accept(owner, "field-insn-owner");
            addFieldDescriptor.accept(descriptor, "field-insn:" + name);
        }

        @Override
        public void visitMethodInsn(int opcode, String owner, String name, String descriptor, boolean isInterface) {
            addTarget.accept(owner, "method-insn-owner");
            addFieldDescriptor.accept(descriptor, "method-insn:" + name);
        }

        @Override
        public void visitInvokeDynamicInsn(String name, String descriptor, Handle bootstrapMethodHandle,
                Object... bootstrapMethodArguments) {
            addFieldDescriptor.accept(descriptor, "indy:" + name);
            addHandle(bootstrapMethodHandle, "indy:bsm");
            for (Object argument : bootstrapMethodArguments) {
                addConstant(argument, "indy:arg");
            }
        }

        @Override
        public void visitLdcInsn(Object value) {
            addConstant(value, "ldc");
        }

        @Override
        public void visitMultiANewArrayInsn(String descriptor, int numDimensions) {
            addFieldDescriptor.accept(descriptor, "multianewarray");
        }

        @Override
        public void visitTryCatchBlock(org.objectweb.asm.Label start, org.objectweb.asm.Label end,
                org.objectweb.asm.Label handler, String type) {
            addTarget.accept(type, "catch");
        }

        @Override
        public org.objectweb.asm.AnnotationVisitor visitAnnotation(String descriptor, boolean visible) {
            addAnnotation.accept(descriptor);
            return null;
        }

        private void addHandle(Handle handle, String where) {
            java.util.Optional.ofNullable(handle).ifPresent(present -> {
                addTarget.accept(present.getOwner(), where + ":owner");
                addFieldDescriptor.accept(present.getDesc(), where + ":desc");
            });
        }

        private void addConstant(Object value, String where) {
            if (value instanceof Type type) {
                addFieldDescriptor.accept(type.getDescriptor(), where + ":type");
            } else if (value instanceof Handle handle) {
                addHandle(handle, where + ":handle");
            } else if (value instanceof ConstantDynamic dynamic) {
                addFieldDescriptor.accept(dynamic.getDescriptor(), where + ":condy");
                addHandle(dynamic.getBootstrapMethod(), where + ":condy-bsm");
            }
        }

        private static String opcodeName(int opcode) {
            return switch (opcode) {
                case Opcodes.NEW -> "NEW";
                case Opcodes.ANEWARRAY -> "ANEWARRAY";
                case Opcodes.CHECKCAST -> "CHECKCAST";
                case Opcodes.INSTANCEOF -> "INSTANCEOF";
                default -> "type-insn-" + opcode;
            };
        }
    }
}
