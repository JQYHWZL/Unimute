package dev.unimute.inject.injectAt;

import static org.junit.jupiter.api.Assertions.assertEquals;

import java.lang.reflect.InvocationTargetException;
import org.junit.jupiter.api.Test;
import org.objectweb.asm.ClassReader;
import org.objectweb.asm.ClassVisitor;
import org.objectweb.asm.ClassWriter;
import org.objectweb.asm.MethodVisitor;
import org.objectweb.asm.Opcodes;

/**
 * 方法体录制器的指令完整性：{@code iinc} 与 {@code multianewarray} 必须进配方，重放后行为不变。
 *
 * <p>{@code @Overwrite} 走「录制处理器体 → 重放到宿主」这条路。录制器漏掉一条指令时，
 * 重放出的方法体少一条，而<b>栈形状不变</b>——两道写回校验都抓不到：
 *
 * <ul>
 *   <li>{@code iinc} 漏掉：循环计数器不前进（死循环），或计数值少加一次；</li>
 *   <li>{@code multianewarray} 漏掉：栈上少一个数组引用，重放出的字节码连校验都过不了。</li>
 * </ul>
 *
 * <p>所以这里不看「录制器记了几条」，而是把配方重放成一个可加载的类、真的调用一次：
 * 这是行为级证据，也是这条缺陷唯一能红的形态。
 */
class MethodRecipeReplayTest {

    private static final String HOLDER = "bench/RecipeHolder";
    private static final String REPLAY = "bench/ReplayTarget";

    @Test
    void iincSurvivesReplaySoCountersStillAdvance() throws Exception {
        byte[] holder = holder(method -> {
            method.visitInsn(Opcodes.ICONST_0);
            method.visitVarInsn(Opcodes.ISTORE, 0);
            method.visitIincInsn(0, 5);
            method.visitVarInsn(Opcodes.ILOAD, 0);
            method.visitInsn(Opcodes.IRETURN);
        });

        assertEquals(5, invoke(replay(holder)), "重放后自增必须仍然生效：漏掉 iinc 会得到 0");
    }

    @Test
    void multiANewArraySurvivesReplay() throws Exception {
        byte[] holder = holder(method -> {
            method.visitInsn(Opcodes.ICONST_2);
            method.visitInsn(Opcodes.ICONST_3);
            method.visitMultiANewArrayInsn("[[I", 2);
            method.visitInsn(Opcodes.ARRAYLENGTH);
            method.visitInsn(Opcodes.IRETURN);
        });

        assertEquals(2, invoke(replay(holder)), "new int[2][3].length == 2：漏掉 multianewarray 会连校验都过不了");
    }

    private interface Body {
        void write(MethodVisitor method);
    }

    /** 一个只有静态方法 {@code body()I} 的持有类：它的方法体就是被测的配方。 */
    private static byte[] holder(Body body) {
        ClassWriter writer = new ClassWriter(ClassWriter.COMPUTE_MAXS);
        writer.visit(Opcodes.V21, Opcodes.ACC_PUBLIC | Opcodes.ACC_SUPER, HOLDER, null, "java/lang/Object", null);
        MethodVisitor method = writer.visitMethod(
                Opcodes.ACC_PUBLIC | Opcodes.ACC_STATIC, "body", "()I", null, null);
        method.visitCode();
        body.write(method);
        method.visitMaxs(0, 0);
        method.visitEnd();
        writer.visitEnd();
        return writer.toByteArray();
    }

    /** 把持有类的方法体录成配方，再重放成一个新的可加载类里的 {@code run()I}。 */
    private static byte[] replay(byte[] holder) {
        MethodRecipe recipe = new MethodRecipe();
        new ClassReader(holder).accept(new ClassVisitor(Opcodes.ASM9) {
            @Override
            public MethodVisitor visitMethod(
                    int access, String name, String descriptor, String signature, String[] exceptions) {
                return "body".equals(name) ? recipe : null;
            }
        }, 0);

        ClassWriter writer = new ClassWriter(ClassWriter.COMPUTE_MAXS);
        writer.visit(Opcodes.V21, Opcodes.ACC_PUBLIC | Opcodes.ACC_SUPER, REPLAY, null, "java/lang/Object", null);
        MethodVisitor method = writer.visitMethod(
                Opcodes.ACC_PUBLIC | Opcodes.ACC_STATIC, "run", "()I", null, null);
        method.visitCode();
        recipe.replay(method, owner -> owner);
        method.visitMaxs(0, 0);
        method.visitEnd();
        writer.visitEnd();
        return writer.toByteArray();
    }

    private static int invoke(byte[] replay) throws Exception {
        Class<?> defined = new ClassLoader(MethodRecipeReplayTest.class.getClassLoader()) {
            Class<?> define() {
                return defineClass(REPLAY.replace('/', '.'), replay, 0, replay.length);
            }
        }.define();
        try {
            return (int) defined.getMethod("run").invoke(null);
        } catch (InvocationTargetException thrown) {
            Throwable cause = thrown.getCause();
            throw new AssertionError("重放出的方法执行时抛出 " + cause, cause);
        }
    }
}
