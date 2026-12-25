package dev.unimute.inject;

import java.util.ArrayList;
import java.util.List;
import java.util.Optional;
import org.objectweb.asm.ClassReader;
import org.objectweb.asm.ClassVisitor;
import org.objectweb.asm.FieldVisitor;
import org.objectweb.asm.MethodVisitor;
import org.objectweb.asm.Opcodes;

/**
 * 成员名的语法判据：**写进宿主的方法名/字段名必须是名字，不许是「名字(描述符)」**。
 *
 * <p>JVM 的非限定名里不许出现 {@code . ; [ /}，方法名还额外不许出现 {@code < >}（{@code <init>} /
 * {@code <clinit>} 是唯二的例外），空白同样不许。违反它的字节一进 {@code defineClass} 就是
 * {@code ClassFormatError: Illegal method name}——而那时崩溃栈里只剩加载器，看不出是谁写的这个名字。
 *
 * <p>真实事故（2026-12-16）：合入时把成员<b>键</b> {@code onLoadBlockEntity(Lnet/minecraft/class_2586;…)V}
 * 当成了名字写进 {@code visitMethod}，宿主 {@code net/minecraft/class_2818} 直接装不上，整发启动
 * {@code GAME_MAIN_THREW}。两个混入类声明同签名处理器是常态（fabric 的 client 与 server 两个
 * {@code WorldChunkMixin}），第二个必然走「宿主已有该键」那条改名分支——**「已存在」分支最容易把键当名字**。
 *
 * <p><b>判据只在这里定义一处</b>，两个出口都调它（{@code OutputBytecodeVerifier} 在注入改写之后、
 * {@code WrittenBytecodeVerification} 在 {@code defineClass} 之前）：出口不止一个，规则只能有一份。
 */
public final class MemberNameSyntax {

    /** 方法名的禁止字符（JVMS 4.2.2）：非限定名不许出现 . ; [ /，方法名再加 < >（<init>/<clinit> 另判）。 */
    private static final String FORBIDDEN_IN_METHOD = ".;[</>()";

    /**
     * 字段名的禁止字符（JVMS 4.2.2）：非限定名只禁 {@code . ; [ /}。
     *
     * <p><b>不能复用方法名那条</b>：{@code ( ) < >} 是方法名的限制，空白也不在禁止表里。复用之后我们比
     * JVM 严，被拒的是一份 HotSpot 照常定义的合法字节（对抗输入：字段名 {@code a(b)}），而这条校验对
     * 每个模组类都跑——拒绝会落在模组头上，错的是我们的判据。
     */
    private static final String FORBIDDEN_IN_FIELD = ".;[/";

    private MemberNameSyntax() {}

    /**
     * 这份字节里第一个非法成员名。
     *
     * @return 空表示名字全合法；有值是一行证据（{@code 类#成员 —— 哪个名字位、为什么非法}）
     */
    public static Optional<String> illegalMember(byte[] classBytes) {
        String[] found = {null};
        String[] klass = {"<unknown>"};
        new ClassReader(classBytes).accept(new ClassVisitor(Opcodes.ASM9) {
            @Override
            public void visit(int version, int access, String className, String signature, String superName,
                    String[] interfaces) {
                klass[0] = className;
            }

            @Override
            public FieldVisitor visitField(
                    int access, String name, String descriptor, String signature, Object value) {
                if (found[0] == null && !legalFieldName(name)) {
                    found[0] = evidence(klass[0], name + descriptor, "字段名");
                }
                return null;
            }

            @Override
            public MethodVisitor visitMethod(
                    int access, String name, String descriptor, String signature, String[] exceptions) {
                if (found[0] == null && !legalMethodName(name)) {
                    found[0] = evidence(klass[0], name + descriptor, "方法名");
                }
                return null;
            }
        }, ClassReader.SKIP_CODE | ClassReader.SKIP_DEBUG | ClassReader.SKIP_FRAMES);
        return Optional.ofNullable(found[0]);
    }

    /**
     * 这份字节里第一个非法的<b>类名</b>（内部名形态）。
     *
     * <p>为什么要单独一条：{@link #illegalMember} 只看成员名位，而类名位上的点分写法同样让字节装不上——
     * {@code ClassFormatError: Illegal class name "bench.Handler" in class file bench/Host}。产生它的地方
     * 不在改写器里，而在<b>被搬进来的字节</b>：合入处理器体时把它的 {@code invokedynamic} 句柄原样抄进宿主，
     * 句柄的 owner 是什么就抄成什么。所以这道判据读的是<b>常量池里的每一个 CONSTANT_Class</b>，
     * 而不是只看类头——只看类头会漏掉「引用里的类名」这一整类。
     *
     * <p>JVMS 4.2.1/4.2.2：内部名由 {@code /} 分隔的非空段组成，段里不许出现 {@code . ; [}。
     *
     * @return 空表示所有类名都合法；有值是一行证据（非法名 + 为什么它一进 defineClass 就崩）。
     *         常量池本身读不完时也给值——「判不了」不许当成「合法」。
     */
    public static Optional<String> illegalClassName(byte[] classBytes) {
        ConstantPoolScan scan = ConstantPoolScan.of(classBytes);
        if (scan.problem().isPresent()) {
            return scan.problem();
        }
        return scan.classNames().stream()
                .filter(name -> !legalConstantClassName(name))
                .findFirst()
                .map(MemberNameSyntax::classEvidence);
    }

    private static String classEvidence(String name) {
        return name + " —— 写出的类名不是合法 JVM 内部名（段里不许出现 . ; [，段不得为空）："
                + "这份字节一进 defineClass 就是 ClassFormatError";
    }

    /**
     * {@code CONSTANT_Class} 里的名字合法？
     *
     * <p>这一格除了内部名还能是<b>数组描述符</b>（{@code checkcast [Ljava/lang/String;} 就是这种条目），
     * 所以先把数组维度剥掉再判内部名——直接拿「不许出现 [ ;」去判会把合法的数组引用判成非法。
     */
    static boolean legalConstantClassName(String name) {
        int start = 0;
        while (start < name.length() && name.charAt(start) == '[') {
            start++;
        }
        if (start == 0) {
            return legalClassName(name);
        }
        char element = start < name.length() ? name.charAt(start) : 0;
        if (element == 'L') {
            return name.length() > start + 1
                    && name.charAt(name.length() - 1) == ';'
                    && legalClassName(name.substring(start + 1, name.length() - 1));
        }
        return element == 'Z' || element == 'B' || element == 'C' || element == 'S'
                || element == 'I' || element == 'J' || element == 'F' || element == 'D';
    }

    /** 内部名合法？（{@code /} 分隔的非空段，段里不许出现 {@code . ; [}。） */
    public static boolean legalClassName(String name) {
        return name != null
                && !name.isEmpty()
                && name.chars().noneMatch(character -> character == '.' || character == ';' || character == '[')
                && segmentsAreNamed(name);
    }

    private static boolean segmentsAreNamed(String name) {
        for (String segment : name.split("/", -1)) {
            if (segment.isEmpty()) {
                return false;
            }
        }
        return true;
    }

    /**
     * 常量池里所有 {@code CONSTANT_Class} 的名字。
     *
     * <p>直接读常量池而不是让 ASM 把引用位逐个回调：句柄的 owner、方法句柄的 owner、{@code @Mixin} 一类
     * 注解里的类型都是 {@code CONSTANT_Class}，逐个回调要穷举十几个访问点，漏一个就等于没查。
     *
     * <p>读不完的那一份不进「无问题」：{@code problem} 有值就说明这份字节连常量池都不完整，
     * 调用方据此拒绝（走的是「连解析都过不去」那一档），而不是把它当成「类名都合法」。
     */
    private record ConstantPoolScan(List<String> classNames, Optional<String> problem) {

        private static final int HEADER = 10;

        private static ConstantPoolScan of(byte[] classBytes) {
            if (classBytes.length < HEADER) {
                return unreadable("类文件比常量池入口还短（" + classBytes.length + " 字节）：判不了类名");
            }
            int count = ((classBytes[8] & 0xFF) << 8) | (classBytes[9] & 0xFF);
            String[] utf8 = new String[count];
            int[] classNames = new int[count];
            int offset = HEADER;
            for (int index = 1; index < count; index++) {
                if (offset >= classBytes.length) {
                    return unreadable("常量池在第 " + index + " 项处就结束了：判不了类名");
                }
                int tag = classBytes[offset] & 0xFF;
                if (tag == 1) {
                    if (offset + 3 > classBytes.length) {
                        return unreadable("第 " + index + " 项 UTF8 的长度位被截断：判不了类名");
                    }
                    int length = ((classBytes[offset + 1] & 0xFF) << 8) | (classBytes[offset + 2] & 0xFF);
                    if (offset + 3 + length > classBytes.length) {
                        return unreadable("第 " + index + " 项 UTF8 的内容被截断：判不了类名");
                    }
                    utf8[index] = new String(classBytes, offset + 3, length,
                            java.nio.charset.StandardCharsets.UTF_8);
                    offset += 3 + length;
                } else if (tag == 7) {
                    if (offset + 3 > classBytes.length) {
                        return unreadable("第 " + index + " 项类引用的名字下标被截断：判不了类名");
                    }
                    classNames[index] = ((classBytes[offset + 1] & 0xFF) << 8) | (classBytes[offset + 2] & 0xFF);
                    offset += 3;
                } else {
                    // 定长项：tag 本身占 1 字节，后面才是 entrySize 说的那几位。
                    int size = entrySize(tag);
                    if (size < 0) {
                        return unreadable("第 " + index + " 项的 tag=" + tag + " 认不出来：判不了类名");
                    }
                    if (offset + 1 + size > classBytes.length) {
                        return unreadable("第 " + index + " 项被截断：判不了类名");
                    }
                    offset += 1 + size;
                    if (tag == 5 || tag == 6) {
                        index++;
                    }
                }
            }
            List<String> names = new ArrayList<>();
            for (int nameIndex : classNames) {
                if (nameIndex > 0 && nameIndex < utf8.length && utf8[nameIndex] != null) {
                    names.add(utf8[nameIndex]);
                }
            }
            return new ConstantPoolScan(List.copyOf(names), Optional.empty());
        }

        private static ConstantPoolScan unreadable(String detail) {
            return new ConstantPoolScan(List.of(), Optional.of(detail));
        }

        /** 每项占的字节数（不含 tag 本身那 1 字节）；{@code -1} 表示认不出来。 */
        private static int entrySize(int tag) {
            return switch (tag) {
                case 8, 16, 19, 20 -> 2;
                case 15 -> 3;
                case 3, 4, 9, 10, 11, 12, 17, 18 -> 4;
                case 5, 6 -> 8;
                default -> -1;
            };
        }
    }

    /** 方法名合法？{@code <init>}/{@code <clinit>} 是唯二例外。 */
    public static boolean legalMethodName(String name) {
        if ("<init>".equals(name) || "<clinit>".equals(name)) {
            return true;
        }
        return name != null && !name.isEmpty() && noneOf(name, FORBIDDEN_IN_METHOD);
    }

    /** 字段名合法？（字段没有 {@code <init>}/{@code <clinit>} 这种例外；禁止字符只有 {@code . ; [ /}。） */
    public static boolean legalFieldName(String name) {
        return name != null && !name.isEmpty() && noneOf(name, FORBIDDEN_IN_FIELD);
    }

    /** 名字里有没有这一组禁止字符（逐字符查，不走正则——正则字符类里的 {@code [} 要转义，转义错一次就静默放宽）。 */
    private static boolean noneOf(String name, String forbidden) {
        for (int index = 0; index < name.length(); index++) {
            if (forbidden.indexOf(name.charAt(index)) >= 0) {
                return false;
            }
        }
        return true;
    }

    private static String evidence(String className, String member, String what) {
        String forbidden = "方法名".equals(what)
                ? "非限定名不许出现 . ; [ /，方法名再加 < >（<init>/<clinit> 除外）"
                : "非限定名不许出现 . ; [ /";
        return className + "#" + member + " —— 写出的" + what + "不是合法 JVM 名"
                + "（" + forbidden + "）：这份字节一进 defineClass 就是 ClassFormatError";
    }
}
