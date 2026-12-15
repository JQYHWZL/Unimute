package dev.unimute.inject;

import java.util.Optional;
import java.util.regex.Pattern;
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

    /** JVM 非限定名里不许出现的字符；{@code <init>}/{@code <clinit>} 由 {@link #legalMethodName} 另判。 */
    private static final Pattern ILLEGAL = Pattern.compile("[()\\[;/.<>\\s]");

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

    /** 方法名合法？{@code <init>}/{@code <clinit>} 是唯二例外。 */
    public static boolean legalMethodName(String name) {
        if ("<init>".equals(name) || "<clinit>".equals(name)) {
            return true;
        }
        return name != null && !name.isBlank() && !ILLEGAL.matcher(name).find();
    }

    /** 字段名合法？（字段没有 {@code <init>}/{@code <clinit>} 这种例外。） */
    public static boolean legalFieldName(String name) {
        return name != null && !name.isBlank() && !ILLEGAL.matcher(name).find();
    }

    private static String evidence(String className, String member, String what) {
        return className + "#" + member + " —— 写出的" + what + "不是合法 JVM 名"
                + "（不许出现 ( ) ; [ / . < > 与空白，<init>/<clinit> 除外）："
                + "这份字节一进 defineClass 就是 ClassFormatError";
    }
}
