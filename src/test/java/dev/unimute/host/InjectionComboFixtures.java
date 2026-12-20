package dev.unimute.host;

import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.TreeMap;
import org.objectweb.asm.ClassWriter;
import org.objectweb.asm.MethodVisitor;
import org.objectweb.asm.Opcodes;

/**
 * UNIM-260 的 combos.csv（169 行注解原文）→ 能交给真引擎的最小字节码。
 *
 * <p>这一层的责任只有一个：把「注解原文」还原成「一个 mixin 类 + 一个目标类」的字节，
 * 好让 {@code dev.unimute.inject.InjectionEngine} 自己去判结局。任何数字都必须来自引擎的台账——
 * 用一份模型去模拟引擎、再把模拟结果当结论报出来，是这一轮最便宜也最贵的假数。
 *
 * <p>还原范围写死在 {@link #problem(Spec)} 里：只做 @Inject（HEAD/RETURN/TAIL/INVOKE/FIELD）与
 * @Redirect（INVOKE/FIELD）。其余族与其余注入点记 {@code UNREPLAYABLE}，<b>不进任何一栏</b>：
 * 「我们没还原」与「引擎拒绝了」是两件事，混在一起数出来的拒绝率是假的。
 */
final class InjectionComboFixtures {

    /** 一条注入声明。 */
    record Spec(String mixin, String annotation, String selector, String atKind, String atTarget, Integer priority) {
    }

    /** 一行组合。 */
    record Row(int index, String combo, String targetClass, String targetMember, List<Spec> specs) {
    }

    /** 一行还原出来的东西：目标类、两侧 mixin、以及不能还原的理由。 */
    record Case(Row row, String targetInternal, List<String> mixinNames, List<byte[]> mixinBytes,
            String unreplayable) {
    }

    private InjectionComboFixtures() {
    }

    // ------------------------------------------------------------------ CSV

    static List<Row> parse(Path csv) throws IOException {
        List<String> lines = Files.readAllLines(csv, StandardCharsets.UTF_8);
        List<Row> rows = new ArrayList<>();
        for (int index = 1; index < lines.size(); index++) {
            List<String> cells = split(lines.get(index));
            if (cells.size() < 8) {
                continue;
            }
            List<Spec> specs = new ArrayList<>();
            specs.addAll(specsOf(cells.get(3)));
            specs.addAll(specsOf(cells.get(4)));
            rows.add(new Row(index, cells.get(0).trim(), cells.get(1).trim(), cells.get(2).trim(), specs));
        }
        return rows;
    }

    private static List<Spec> specsOf(String cell) {
        List<Spec> specs = new ArrayList<>();
        for (String part : cell.split("\\s*\\|\\|\\s*")) {
            String text = part.trim();
            if (text.isEmpty()) {
                continue;
            }
            java.util.regex.Matcher matcher = java.util.regex.Pattern
                    .compile("(\\S+)\\s+\\[(\\w+)]\\s+(\\S+)\\s+at=(\\S+)(?:\\s+require=\\S+)?"
                            + "(?:\\s+remap=\\S+)?(?:\\s+@Mixin\\(priority=(\\d+)\\))?")
                    .matcher(text);
            if (!matcher.find()) {
                continue;
            }
            String at = matcher.group(4);
            int bar = at.indexOf('|');
            String kind = bar < 0 ? at : at.substring(0, bar);
            String target = bar < 0 ? "" : at.substring(bar + 1);
            String priority = matcher.group(5);
            specs.add(new Spec(matcher.group(1), matcher.group(2), matcher.group(3), kind, target,
                    priority == null ? null : Integer.valueOf(priority)));
        }
        return specs;
    }

    private static List<String> split(String line) {
        List<String> cells = new ArrayList<>();
        StringBuilder cell = new StringBuilder();
        boolean quoted = false;
        for (int index = 0; index < line.length(); index++) {
            char ch = line.charAt(index);
            if (ch == '"') {
                if (quoted && index + 1 < line.length() && line.charAt(index + 1) == '"') {
                    cell.append('"');
                    index++;
                } else {
                    quoted = !quoted;
                }
                continue;
            }
            if (ch == ',' && !quoted) {
                cells.add(cell.toString());
                cell.setLength(0);
                continue;
            }
            cell.append(ch);
        }
        cells.add(cell.toString());
        return cells;
    }

    /** 目标类是否属于参评集制品（不是原版 / mojang 的类）。语料里目标只落在这两类里。 */
    static boolean isModClass(String internal) {
        return !internal.startsWith("net/minecraft/") && !internal.startsWith("com/mojang/");
    }

    // ------------------------------------------------------------- 字节生成

    /** 一行的还原结果；不能还原时 {@code unreplayable} 非空。 */
    static Case toCase(Row row) {
        if (row.targetClass().isEmpty() || !row.targetClass().contains("/") || row.targetMember().isEmpty()
                || !row.targetMember().contains("(")) {
            return new Case(row, "", List.of(), List.of(),
                    "CSV 没有共享目标（" + row.targetClass() + " / " + row.targetMember() + "）");
        }
        for (Spec spec : row.specs()) {
            String problem = problem(spec);
            if (problem != null) {
                return new Case(row, "", List.of(), List.of(), problem);
            }
        }
        return new Case(row, row.targetClass(), names(row), bodies(row), null);
    }

    private static String problem(Spec spec) {
        if (!spec.selector().contains("(")) {
            return "选择器没有描述符（" + spec.selector() + "）：裸名要按目标类的方法表展开，CSV 里没有那一维";
        }
        if (!"Inject".equals(spec.annotation()) && !"Redirect".equals(spec.annotation())) {
            return "注解族 " + spec.annotation() + " 不在还原范围（只做 @Inject / @Redirect）";
        }
        switch (spec.atKind()) {
            case "HEAD", "RETURN", "TAIL" -> {
                return null;
            }
            case "INVOKE", "INVOKE_ASSIGN", "INVOKE_STRING", "FIELD" -> {
                return spec.atTarget().isEmpty() ? "注入点 " + spec.atKind() + " 没有 target" : null;
            }
            default -> {
                return "注入点 " + spec.atKind() + "|" + spec.atTarget() + " 不在还原范围";
            }
        }
    }

    private static List<String> names(Row row) {
        List<String> names = new ArrayList<>();
        for (int index = 0; index < row.specs().size(); index++) {
            // 每条声明一个独立的 mixin 类：CSV 的两侧是不同类，同一类在多行里出现的形态由真实语料承担，
            // 这里要判的是「这条声明在引擎里的结局」，不是「同名类跨行合并」。
            names.add(row.specs().get(index).mixin() + "$Replay" + row.index() + "_" + index);
        }
        return names;
    }

    private static List<byte[]> bodies(Row row) {
        List<byte[]> bodies = new ArrayList<>();
        List<String> names = names(row);
        for (int index = 0; index < row.specs().size(); index++) {
            bodies.add(mixinBytes(row, names.get(index), row.specs().get(index)));
        }
        return bodies;
    }

    /**
     * 目标类：按**选择器**建成员 + 那个锚点指令。
     *
     * <p>为什么成员名取选择器而不是 CSV 的 {@code target_member}：真实路径上两者分处两套命名
     * （模组写 yarn/mojmap，目标类是 intermediary），对齐靠 refmap —— 那一维不在 CSV 里。
     * 这一层判的是「引擎对这条注解怎么处置」，落点身份用选择器名字+描述符仍然逐字相同，
     * 所以合成类里让两者同名不改变任何判据；反过来（照 target_member 建成员）会让绝大多数行
     * 因为「成员不存在」被拒，而那恰好会把「我们没还原」记成「引擎拒绝」。
     */
    static byte[] targetBytes(Row row, Map<String, byte[]> stubs) {
        ClassWriter writer = new ClassWriter(ClassWriter.COMPUTE_MAXS);
        writer.visit(Opcodes.V17, Opcodes.ACC_PUBLIC, row.targetClass(), null, "java/lang/Object", null);
        java.util.Set<String> written = new java.util.LinkedHashSet<>();
        for (Spec spec : row.specs()) {
            Member member = Member.of(spec.selector());
            if (!written.add(member.name() + member.descriptor())) {
                continue;
            }
            for (String type : member.parameterTypes()) {
                need(type, stubs);
            }
            need(member.returnType(), stubs);
            MethodVisitor method = writer.visitMethod(Opcodes.ACC_PUBLIC | Opcodes.ACC_STATIC,
                    member.name(), member.descriptor(), null, null);
            method.visitCode();
            if (spec.atTarget() != null && !spec.atTarget().isEmpty()) {
                emitAnchor(method, spec, row.targetClass(), stubs);
            }
            Member.pushDefault(method, member.returnType());
            method.visitInsn(Member.returnOpcode(member.returnType()));
            method.visitMaxs(0, 0);
            method.visitEnd();
        }
        writer.visitEnd();
        return writer.toByteArray();
    }

    /** 目标类上的成员描述（名字 + 描述符 + 是否静态）。 */
    record Member(String name, String descriptor) {

        static Member of(String text) {
            int open = text.indexOf('(');
            return new Member(text.substring(0, open), text.substring(open));
        }

        int staticAccess() {
            return "<init>".equals(name) ? Opcodes.ACC_PUBLIC : Opcodes.ACC_PUBLIC;
        }

        String returnType() {
            return descriptor.substring(descriptor.indexOf(')') + 1);
        }

        String[] parameterTypes() {
            List<String> types = new ArrayList<>();
            int index = 1;
            while (descriptor.charAt(index) != ')') {
                int start = index;
                while (descriptor.charAt(index) == '[') {
                    index++;
                }
                if (descriptor.charAt(index) == 'L') {
                    index = descriptor.indexOf(';', index) + 1;
                } else {
                    index++;
                }
                types.add(descriptor.substring(start, index));
            }
            return types.toArray(new String[0]);
        }

        static int returnOpcode(String type) {
            return switch (type.charAt(0)) {
                case 'V' -> Opcodes.RETURN;
                case 'Z', 'B', 'C', 'S', 'I' -> Opcodes.IRETURN;
                case 'J' -> Opcodes.LRETURN;
                case 'F' -> Opcodes.FRETURN;
                case 'D' -> Opcodes.DRETURN;
                default -> Opcodes.ARETURN;
            };
        }

        static void pushDefault(MethodVisitor visitor, String type) {
            switch (type.charAt(0)) {
                case 'V' -> {
                }
                case 'Z', 'B', 'C', 'S', 'I' -> visitor.visitInsn(Opcodes.ICONST_0);
                case 'J' -> visitor.visitInsn(Opcodes.LCONST_0);
                case 'F' -> visitor.visitInsn(Opcodes.FCONST_0);
                case 'D' -> visitor.visitInsn(Opcodes.DCONST_0);
                default -> visitor.visitInsn(Opcodes.ACONST_NULL);
            }
        }
    }

    private static Spec firstAnchor(List<Spec> specs) {
        for (Spec spec : specs) {
            if (spec.atTarget() != null && !spec.atTarget().isEmpty()) {
                return spec;
            }
        }
        return null;
    }

    /** 把 CSV 点名的锚点指令放进目标方法体：`INVOKE|Lowner;name(desc)ret` 或 `FIELD|Lowner;name:desc`。 */
    private static void emitAnchor(MethodVisitor method, Spec spec, String self, Map<String, byte[]> stubs) {
        String target = spec.atTarget();
        if ("FIELD".equals(spec.atKind())) {
            int colon = target.lastIndexOf(':');
            String owner = target.substring(1, target.indexOf(';'));
            String name = target.substring(target.indexOf(';') + 1, colon);
            String descriptor = target.substring(colon + 1);
            need(owner, stubs);
            need(descriptor, stubs);
            stubField(owner, name, descriptor, stubs);
            method.visitVarInsn(Opcodes.ALOAD, 0);
            method.visitFieldInsn(Opcodes.GETFIELD, owner, name, descriptor);
            dropValue(method, descriptor);
            return;
        }
        int open = target.indexOf('(');
        String owner = target.substring(1, target.indexOf(';'));
        String name = target.substring(target.indexOf(';') + 1, open);
        String descriptor = target.substring(open);
        need(owner, stubs);
        for (String parameter : Member.of(name + descriptor).parameterTypes()) {
            need(parameter, stubs);
        }
        need(Member.of(name + descriptor).returnType(), stubs);
        stubStatic(owner, name, descriptor, stubs);
        if ("INVOKE_STRING".equals(spec.atKind())) {
            method.visitLdcInsn("unimute-replay");
        }
        method.visitMethodInsn(Opcodes.INVOKESTATIC, owner, name, descriptor, false);
        dropValue(method, Member.of(name + descriptor).returnType());
    }

    private static void dropValue(MethodVisitor method, String type) {
        switch (type.charAt(0)) {
            case 'V' -> {
            }
            case 'J', 'D' -> method.visitInsn(Opcodes.POP2);
            default -> method.visitInsn(Opcodes.POP);
        }
    }

    /** 空壳类：只为让校验器看见类型（它不是被注入的目标，也不是被改写的类）。 */
    private static void need(String descriptorOrInternal, Map<String, byte[]> stubs) {
        String internal = descriptorOrInternal;
        if (internal.startsWith("L") && internal.endsWith(";")) {
            internal = internal.substring(1, internal.length() - 1);
        }
        while (internal.startsWith("[")) {
            internal = internal.substring(1);
            if (internal.startsWith("L") && internal.endsWith(";")) {
                internal = internal.substring(1, internal.length() - 1);
            }
        }
        if (internal.isEmpty() || internal.length() == 1 || internal.startsWith("java/")) {
            return;
        }
        if (stubs.containsKey(internal)) {
            return;
        }
        ClassWriter writer = new ClassWriter(ClassWriter.COMPUTE_MAXS);
        writer.visit(Opcodes.V17, Opcodes.ACC_PUBLIC, internal, null, "java/lang/Object", null);
        stubs.put(internal, writer.toByteArray());
    }

    /** 锚点要调的那个静态方法：挂到空壳类上（同一个类只补一次）。 */
    private static void stubStatic(String owner, String name, String descriptor, Map<String, byte[]> stubs) {
        ClassWriter writer = new ClassWriter(ClassWriter.COMPUTE_MAXS);
        writer.visit(Opcodes.V17, Opcodes.ACC_PUBLIC, owner, null, "java/lang/Object", null);
        MethodVisitor method = writer.visitMethod(Opcodes.ACC_PUBLIC | Opcodes.ACC_STATIC, name, descriptor, null, null);
        method.visitCode();
        Member.pushDefault(method, Member.of(name + descriptor).returnType());
        method.visitInsn(Member.returnOpcode(Member.of(name + descriptor).returnType()));
        method.visitMaxs(0, 0);
        method.visitEnd();
        writer.visitEnd();
        stubs.put(owner, writer.toByteArray());
    }

    private static void stubField(String owner, String name, String descriptor, Map<String, byte[]> stubs) {
        ClassWriter writer = new ClassWriter(ClassWriter.COMPUTE_MAXS);
        writer.visit(Opcodes.V17, Opcodes.ACC_PUBLIC, owner, null, "java/lang/Object", null);
        writer.visitField(Opcodes.ACC_PUBLIC, name, descriptor, null, null).visitEnd();
        writer.visitEnd();
        stubs.put(owner, writer.toByteArray());
    }

    /** mixin 类：`@Mixin(target)` + 一个处理器 + 一条注解。 */
    static byte[] mixinBytes(Row row, String mixinInternal, Spec spec) {
        Member member = Member.of(spec.selector());
        ClassWriter writer = new ClassWriter(ClassWriter.COMPUTE_MAXS);
        writer.visit(Opcodes.V17, Opcodes.ACC_PUBLIC, mixinInternal, null, "java/lang/Object", null);
        org.objectweb.asm.AnnotationVisitor mixin = writer.visitAnnotation(
                "Lorg/spongepowered/asm/mixin/Mixin;", false);
        org.objectweb.asm.AnnotationVisitor targets = mixin.visitArray("value");
        targets.visit(null, org.objectweb.asm.Type.getType("L" + row.targetClass() + ";"));
        targets.visitEnd();
        if (spec.priority() != null) {
            mixin.visit("priority", spec.priority());
        }
        mixin.visitEnd();

        boolean redirect = "Redirect".equals(spec.annotation());
        String handlerName = "handler";
        String handlerDescriptor = redirect
                ? redirectDescriptor(spec)
                : injectDescriptor(member);
        MethodVisitor handler = writer.visitMethod(
                Opcodes.ACC_PUBLIC | Opcodes.ACC_STATIC, handlerName, handlerDescriptor, null, null);
        handler.visitCode();
        Member.pushDefault(handler, Member.of(handlerName + handlerDescriptor).returnType());
        handler.visitInsn(Member.returnOpcode(Member.of(handlerName + handlerDescriptor).returnType()));
        handler.visitMaxs(0, 0);
        handler.visitEnd();

        String annotation = redirect
                ? "Lorg/spongepowered/asm/mixin/injection/Redirect;"
                : "Lorg/spongepowered/asm/mixin/injection/Inject;";
        org.objectweb.asm.AnnotationVisitor inject = handler.visitAnnotation(annotation, true);
        org.objectweb.asm.AnnotationVisitor methods = inject.visitArray("method");
        methods.visit(null, spec.selector());
        methods.visitEnd();
        org.objectweb.asm.AnnotationVisitor ats = inject.visitArray("at");
        org.objectweb.asm.AnnotationVisitor at = ats.visitAnnotation(null, "Lorg/spongepowered/asm/mixin/injection/At;");
        at.visit("value", spec.atKind());
        if (spec.atTarget() != null && !spec.atTarget().isEmpty()) {
            at.visit("target", spec.atTarget());
        }
        at.visitEnd();
        ats.visitEnd();
        if (!redirect) {
            // 与语料一致：HEAD/INVOKE 上的 @Inject 都带 CallbackInfo（上游的缺省形态）。
            inject.visit("cancellable", false);
        }
        inject.visitEnd();
        writer.visitEnd();
        return writer.toByteArray();
    }

    /** @Inject 处理器：目标参数 + CallbackInfo，返回 void。 */
    private static String injectDescriptor(Member member) {
        StringBuilder descriptor = new StringBuilder("(");
        for (String parameter : member.parameterTypes()) {
            descriptor.append(parameter);
        }
        descriptor.append("Lorg/spongepowered/asm/mixin/injection/callback/CallbackInfo;)V");
        return descriptor.toString();
    }

    /** @Redirect 处理器：与锚点调用同一套参数与返回类型（静态调用形态）。 */
    private static String redirectDescriptor(Spec spec) {
        String target = spec.atTarget();
        if ("FIELD".equals(spec.atKind())) {
            String owner = target.substring(1, target.indexOf(';'));
            String descriptor = target.substring(target.lastIndexOf(':') + 1);
            return "(L" + owner + ";)" + descriptor;
        }
        int open = target.indexOf('(');
        return target.substring(open);
    }

    /** 引擎/台账里用的点分名。 */
    static String dotted(String internal) {
        return internal.replace('/', '.');
    }

    /** 一行的键：mixin 点分名 → 目标类点分名（台账归属用）。 */
    static Map<String, String> ownerOf(Row row) {
        Map<String, String> owners = new LinkedHashMap<>();
        List<String> names = names(row);
        for (int index = 0; index < names.size(); index++) {
            owners.put(dotted(names.get(index)), dotted(row.targetClass()));
        }
        return owners;
    }

    /** stubs 的键集合：测试用。 */
    static Map<String, byte[]> emptyStubs() {
        return new TreeMap<>();
    }
}
