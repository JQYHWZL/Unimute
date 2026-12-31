package dev.unimute.inject.extras;

import java.util.ArrayList;
import java.util.List;
import java.util.function.Consumer;
import org.objectweb.asm.AnnotationVisitor;
import org.objectweb.asm.ClassWriter;
import org.objectweb.asm.Label;
import org.objectweb.asm.MethodVisitor;
import org.objectweb.asm.Opcodes;
import org.objectweb.asm.Type;

/**
 * 用 ASM 直接合成 MixinExtras 夹具：Mixin 类（注解 + 处理器）、宿主类、以及 {@code Operation} 运行期垫片。
 *
 * <p>不引真实注解 jar：解析读的是注解描述符，写出这些描述符就够了。宿主与处理器都带<b>真的方法体</b>，
 * 用例才能把改写后的字节定义出来、调一次、看结果——「台账写 APPLIED」与「字节码真的改了」必须同时成立。
 */
final class ExtrasFixture {

    static final String MIXIN = "Lorg/spongepowered/asm/mixin/Mixin;";
    static final String AT = "Lorg/spongepowered/asm/mixin/injection/At;";
    static final String SLICE = "Lorg/spongepowered/asm/mixin/injection/Slice;";
    static final String CONSTANT = "Lorg/spongepowered/asm/mixin/injection/Constant;";

    static final String MODIFY_EXPRESSION_VALUE =
            "Lcom/llamalad7/mixinextras/injector/ModifyExpressionValue;";
    static final String MODIFY_RETURN_VALUE = "Lcom/llamalad7/mixinextras/injector/ModifyReturnValue;";
    static final String WRAP_OPERATION = "Lcom/llamalad7/mixinextras/injector/wrapoperation/WrapOperation;";
    static final String WRAP_WITH_CONDITION = "Lcom/llamalad7/mixinextras/injector/WrapWithCondition;";
    static final String WRAP_METHOD = "Lcom/llamalad7/mixinextras/injector/wrapmethod/WrapMethod;";
    static final String MODIFY_RECEIVER = "Lcom/llamalad7/mixinextras/injector/ModifyReceiver;";
    static final String MODIFY_ARGS = "Lorg/spongepowered/asm/mixin/injection/ModifyArgs;";
    static final String WRAP_WITH_CONDITION_V2 = "Lcom/llamalad7/mixinextras/injector/v2/WrapWithCondition;";

    static final String OPERATION = ExtrasKind.OPERATION_INTERNAL;
    static final String OPERATION_RUNTIME = ExtrasKind.OPERATION_RUNTIME_INTERNAL;

    private ExtrasFixture() {
    }

    // ------------------------------------------------------------------ Mixin

    static Mixin mixin(String className) {
        return new Mixin(className);
    }

    /** Mixin 类构造器：{@code @Mixin} 目标 + 若干带注解且有方法体的处理器。 */
    static final class Mixin {

        private final String className;
        private final List<String> targets = new ArrayList<>();
        private final List<Handler> handlers = new ArrayList<>();
        private boolean declaresMixin = true;

        private Mixin(String className) {
            this.className = className;
        }

        Mixin withoutMixin() {
            declaresMixin = false;
            return this;
        }

        Mixin target(String internalName) {
            targets.add(internalName);
            return this;
        }

        Mixin handler(String name, String descriptor, String annotation, Consumer<AnnotationDraft> annotationBody,
                Consumer<MethodVisitor> code) {
            handlers.add(new Handler(name, descriptor, annotation, annotationBody, code));
            return this;
        }

        byte[] build() {
            ClassWriter writer = new ClassWriter(ClassWriter.COMPUTE_FRAMES);
            writer.visit(Opcodes.V21, Opcodes.ACC_PUBLIC, className.replace('.', '/'), null, "java/lang/Object",
                    null);
            if (declaresMixin) {
                AnnotationVisitor mixin = writer.visitAnnotation(MIXIN, true);
                AnnotationVisitor value = mixin.visitArray("value");
                for (String target : targets) {
                    value.visit(null, Type.getObjectType(target));
                }
                value.visitEnd();
                mixin.visitEnd();
            }
            for (Handler handler : handlers) {
                MethodVisitor body = writer.visitMethod(Opcodes.ACC_PUBLIC | Opcodes.ACC_STATIC, handler.name,
                        handler.descriptor, null, null);
                AnnotationVisitor annotation = body.visitAnnotation(handler.annotation, true);
                AnnotationDraft draft = new AnnotationDraft(annotation);
                handler.annotationBody.accept(draft);
                draft.close();
                body.visitCode();
                handler.code.accept(body);
                body.visitMaxs(0, 0);
                body.visitEnd();
            }
            writer.visitEnd();
            return writer.toByteArray();
        }
    }

    /** 写一条 MixinExtras 注解的元素。 */
    static final class AnnotationDraft {

        private final AnnotationVisitor annotation;

        AnnotationDraft(AnnotationVisitor annotation) {
            this.annotation = annotation;
        }

        AnnotationDraft strings(String name, String... values) {
            AnnotationVisitor array = annotation.visitArray(name);
            for (String value : values) {
                array.visit(null, value);
            }
            array.visitEnd();
            return this;
        }

        AnnotationDraft integer(String name, int value) {
            annotation.visit(name, value);
            return this;
        }

        AnnotationDraft bool(String name, boolean value) {
            annotation.visit(name, value);
            return this;
        }

        /** 一条 {@code @At}；{@code target} 为空时不写 target，{@code ordinal} 为 null 时不写 ordinal。 */
        AnnotationDraft at(String kind, String target, Integer ordinal, String shift, Integer by) {
            AnnotationVisitor array = annotation.visitArray("at");
            AnnotationVisitor at = array.visitAnnotation(null, AT);
            at.visit("value", kind);
            if (target != null) {
                at.visit("target", target);
            }
            if (ordinal != null) {
                at.visit("ordinal", ordinal);
            }
            if (shift != null) {
                at.visit("shift", shift);
            }
            if (by != null) {
                at.visit("by", by);
            }
            at.visitEnd();
            array.visitEnd();
            return this;
        }

        AnnotationDraft at(String kind, String target) {
            return at(kind, target, null, null, null);
        }

        /**
         * 一条 {@code constant = @Constant(…)}：上游只有 {@code @WrapOperation} 声明这个元素
         * （{@code WrapOperation.class} 里 {@code constant()} 返回 {@code [L...injection/Constant;}）。
         * 判别式按 {@code name=value} 逐个写；{@code classValue} 传内部名。
         */
        AnnotationDraft constant(String... pairs) {
            AnnotationVisitor array = annotation.visitArray("constant");
            AnnotationVisitor constant = array.visitAnnotation(null, CONSTANT);
            for (String pair : pairs) {
                int equals = pair.indexOf('=');
                String name = pair.substring(0, equals);
                String value = pair.substring(equals + 1);
                Object typed = switch (name) {
                    case "intValue", "ordinal" -> Integer.valueOf(value);
                    case "longValue" -> Long.valueOf(value);
                    case "floatValue" -> Float.valueOf(value);
                    case "doubleValue" -> Double.valueOf(value);
                    case "nullValue", "log" -> Boolean.valueOf(value);
                    default -> value;
                };
                constant.visit(name, typed);
            }
            constant.visitEnd();
            array.visitEnd();
            return this;
        }

        /** 一条 {@code @At("CONSTANT")}，带常量判别式；语料里 9 条声明用了这个注入点。 */
        AnnotationDraft atConstant(String... args) {
            AnnotationVisitor array = annotation.visitArray("at");
            AnnotationVisitor at = array.visitAnnotation(null, AT);
            at.visit("value", "CONSTANT");
            if (args.length > 0) {
                AnnotationVisitor values = at.visitArray("args");
                for (String arg : args) {
                    values.visit(null, arg);
                }
                values.visitEnd();
            }
            at.visitEnd();
            array.visitEnd();
            return this;
        }

        /**
         * {@code constant = {@Constant(…), @Constant(…)}}：上游 {@code constant()} 是数组，
         * {@code parseInjectionPoints} 为每一份各建一个注入点。每一行按 {@code name=value} 写。
         */
        AnnotationDraft constants(String[]... entries) {
            AnnotationVisitor array = annotation.visitArray("constant");
            for (String[] pairs : entries) {
                AnnotationVisitor constant = array.visitAnnotation(null, CONSTANT);
                for (String pair : pairs) {
                    int equals = pair.indexOf('=');
                    String name = pair.substring(0, equals);
                    String value = pair.substring(equals + 1);
                    Object typed = switch (name) {
                        case "intValue", "ordinal" -> Integer.valueOf(value);
                        case "longValue" -> Long.valueOf(value);
                        case "floatValue" -> Float.valueOf(value);
                        case "doubleValue" -> Double.valueOf(value);
                        case "nullValue", "log" -> Boolean.valueOf(value);
                        default -> value;
                    };
                    constant.visit(name, typed);
                }
                constant.visitEnd();
            }
            array.visitEnd();
            return this;
        }

        /** 一条带 {@code opcode} 的 {@code @At}：语料里 12 条声明用它收窄同族注入点。 */
        AnnotationDraft atWithOpcode(String kind, String target, int opcode) {
            AnnotationVisitor array = annotation.visitArray("at");
            AnnotationVisitor at = array.visitAnnotation(null, AT);
            at.visit("value", kind);
            at.visit("target", target);
            at.visit("opcode", opcode);
            at.visitEnd();
            array.visitEnd();
            return this;
        }

        /** 一条带 {@code remap} 的 {@code @At}：语料里 11 条声明写了它。 */
        AnnotationDraft atWithRemap(String kind, String target, boolean remap) {
            AnnotationVisitor array = annotation.visitArray("at");
            AnnotationVisitor at = array.visitAnnotation(null, AT);
            at.visit("value", kind);
            at.visit("target", target);
            at.visit("remap", remap);
            at.visitEnd();
            array.visitEnd();
            return this;
        }

        /** 一条 {@code @Slice}（用来验「带了 slice 我们怎么处置」）。 */
        AnnotationDraft slice() {
            AnnotationVisitor array = annotation.visitArray("slice");
            AnnotationVisitor slice = array.visitAnnotation(null, SLICE);
            slice.visitEnd();
            array.visitEnd();
            return this;
        }

        /** 未解释的元素，用来验 {@code ELEMENT_UNSUPPORTED}。 */
        AnnotationDraft raw(String name, Object value) {
            annotation.visit(name, value);
            return this;
        }

        void close() {
            annotation.visitEnd();
        }
    }

    private record Handler(String name, String descriptor, String annotation,
            Consumer<AnnotationDraft> annotationBody, Consumer<MethodVisitor> code) {
    }

    // ------------------------------------------------------------------ 宿主

    /** 宿主类构造器。 */
    static final class Host {

        private final String internalName;
        private final List<Method> methods = new ArrayList<>();
        private final List<String[]> fields = new ArrayList<>();
        private String superName = "java/lang/Object";

        Host(String internalName) {
            this.internalName = internalName;
        }

        /** 让这个宿主继承一个父类（内部名）：裸名解析走继承链的用例用。 */
        Host extending(String superInternalName) {
            this.superName = superInternalName;
            return this;
        }

        /** 白障一个 public static 字段（可观察副作用用）。 */
        Host staticField(String name, String descriptor) {
            fields.add(new String[] {name, descriptor, "static"});
            return this;
        }

        /** 白障一个 public 实例字段（接收者状态用）。 */
        Host instanceField(String name, String descriptor) {
            fields.add(new String[] {name, descriptor, "instance"});
            return this;
        }

        Host method(String name, String descriptor, int access, Consumer<MethodVisitor> code) {
            methods.add(new Method(name, descriptor, access, code));
            return this;
        }

        byte[] build() {
            ClassWriter writer = new ClassWriter(ClassWriter.COMPUTE_FRAMES);
            writer.visit(Opcodes.V21, Opcodes.ACC_PUBLIC, internalName, null, superName, null);
            for (String[] field : fields) {
                int access = Opcodes.ACC_PUBLIC
                        | ("static".equals(field[2]) ? Opcodes.ACC_STATIC : 0);
                writer.visitField(access, field[0], field[1], null, null).visitEnd();
            }
            for (Method method : methods) {
                MethodVisitor body = writer.visitMethod(method.access, method.name, method.descriptor, null, null);
                body.visitCode();
                method.code.accept(body);
                body.visitMaxs(0, 0);
                body.visitEnd();
            }
            writer.visitEnd();
            return writer.toByteArray();
        }

        private record Method(String name, String descriptor, int access, Consumer<MethodVisitor> code) {
        }
    }

    static Host host(String internalName) {
        return new Host(internalName);
    }

    static Host hostWithConstructor(String internalName) {
        return new Host(internalName).method("<init>", "()V", Opcodes.ACC_PUBLIC, body -> {
            body.visitVarInsn(Opcodes.ALOAD, 0);
            body.visitMethodInsn(Opcodes.INVOKESPECIAL, "java/lang/Object", "<init>", "()V", false);
            body.visitInsn(Opcodes.RETURN);
        });
    }

    // ------------------------------------------------------- Operation 垫片

    /** 上游 0.3.22 起的 {@code Operation}：{@code @FunctionalInterface R call(Object... args)}。 */
    static byte[] operationInterface() {
        ClassWriter writer = new ClassWriter(ClassWriter.COMPUTE_FRAMES);
        writer.visit(Opcodes.V21, Opcodes.ACC_PUBLIC | Opcodes.ACC_INTERFACE | Opcodes.ACC_ABSTRACT, OPERATION,
                null, "java/lang/Object", null);
        MethodVisitor call = writer.visitMethod(Opcodes.ACC_PUBLIC | Opcodes.ACC_ABSTRACT, "call",
                "([Ljava/lang/Object;)Ljava/lang/Object;", null, null);
        call.visitEnd();
        writer.visitEnd();
        return writer.toByteArray();
    }

    /** 上游 {@code WrapOperationRuntime#checkArgumentCount}：个数不符时抛。 */
    static byte[] operationRuntime() {
        ClassWriter writer = new ClassWriter(ClassWriter.COMPUTE_FRAMES);
        writer.visit(Opcodes.V21, Opcodes.ACC_PUBLIC, OPERATION_RUNTIME, null, "java/lang/Object", null);
        MethodVisitor check = writer.visitMethod(Opcodes.ACC_PUBLIC | Opcodes.ACC_STATIC, "checkArgumentCount",
                "([Ljava/lang/Object;ILjava/lang/String;)V", null, null);
        check.visitCode();
        Label ok = new Label();
        check.visitVarInsn(Opcodes.ALOAD, 0);
        check.visitInsn(Opcodes.ARRAYLENGTH);
        check.visitVarInsn(Opcodes.ILOAD, 1);
        check.visitJumpInsn(Opcodes.IF_ICMPEQ, ok);
        check.visitTypeInsn(Opcodes.NEW, "java/lang/IllegalArgumentException");
        check.visitInsn(Opcodes.DUP);
        check.visitVarInsn(Opcodes.ALOAD, 2);
        check.visitMethodInsn(Opcodes.INVOKESPECIAL, "java/lang/IllegalArgumentException", "<init>",
                "(Ljava/lang/String;)V", false);
        check.visitInsn(Opcodes.ATHROW);
        check.visitLabel(ok);
        check.visitInsn(Opcodes.RETURN);
        check.visitMaxs(0, 0);
        check.visitEnd();
        writer.visitEnd();
        return writer.toByteArray();
    }

    /**
     * 把一批字节定义成一个类加载器，用于「真的跑一遍」。
     *
     * <p>键格式两种都认：点分二进制名（{@code bench.WrapMethodHost}）与内部名
     * （{@code com/llamalad7/…/Operation}）。以前只认点分名，而两条垫片按内部名放进了同一张表，
     * 于是它们在这里永远查不到——本机因为父加载器恰好有 mixinextras jar 而看不出来，
     * CI 上就是 {@code NoClassDefFoundError}。「本机绿」靠环境兜底掩盖了判据缺陷，这正是它要取消的东西。
     */
    static ClassLoader loaderOf(java.util.Map<String, byte[]> classes) {
        return new ClassLoader(ExtrasFixture.class.getClassLoader()) {
            @Override
            protected Class<?> findClass(String name) throws ClassNotFoundException {
                byte[] bytes = classes.get(name);
                if (bytes == null) {
                    bytes = classes.get(name.replace('.', '/'));
                }
                if (bytes == null) {
                    throw new ClassNotFoundException(name);
                }
                return defineClass(name, bytes, 0, bytes.length);
            }
        };
    }
}
