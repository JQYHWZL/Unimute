package dev.unimute.host.patch;

import static org.junit.jupiter.api.Assertions.assertArrayEquals;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertSame;
import static org.junit.jupiter.api.Assertions.assertTrue;

import dev.unimute.inject.patch.ClassPatchAppender;
import dev.unimute.inject.patch.ForgeVanillaPatchTable;
import java.util.List;
import java.util.Set;
import java.util.TreeSet;
import org.junit.jupiter.api.Test;
import org.objectweb.asm.ClassWriter;
import org.objectweb.asm.MethodVisitor;
import org.objectweb.asm.Opcodes;

/**
 * 两条「语料 0 引用但要补」的成员：{@code MinecraftServer#getTickTime} 与 {@code HopperBlockEntity#getLastUpdateTime}。
 *
 * <p>它们走的是同一条通道（表行 + 程序化 donor），不是特例；所以判据也是同一套：
 * <ul>
 *   <li>表里以 `(根声明类, name, descriptor)` 三元出现，且描述符是上游那个（`getTickTime` 是 **1 参**）；</li>
 *   <li>补进去的体真的能读到原版字段（跑一遍，不只是「成员在不在」）；</li>
 *   <li>`getTickTime` 的语义差有一行摘要钉住（对所有维度返回同一份数组），不许静默。</li>
 * </ul>
 */
class TickTimeMemberPatchTest {

    @Test
    void theTwoRowsAreInTheTableWithTheUpstreamSignatures() {
        Set<String> rows = new TreeSet<>();
        for (ForgeVanillaPatchTable.Entry entry : ForgeVanillaPatchTable.entries()) {
            for (ClassPatchAppender.Member member : entry.members()) {
                rows.add(entry.targetClass() + "#" + member.name() + member.descriptor());
            }
        }

        assertTrue(rows.contains(ProgrammaticDonors.SERVER_TARGET + "#getTickTime(Lnet/minecraft/class_5321;)[J"),
                "getTickTime 必须是 1 参（ResourceKey）且返回 long[]，不许写成无参: " + rows);
        assertTrue(rows.contains(ProgrammaticDonors.HOPPER_TARGET + "#getLastUpdateTime()J"),
                "getLastUpdateTime 落在 class_2614（HopperBlockEntity）上: " + rows);
        List<String> labels = ProgrammaticDonors.labels();
        assertTrue(labels.contains(ProgrammaticDonors.SERVER_TICK_TIME)
                        && labels.contains(ProgrammaticDonors.HOPPER_LAST_UPDATE),
                "两条 donor 标签必须是程序化 donor 的正式成员（否则装配点会把它当「分发漏了条目」抛）: " + labels);
    }

    @Test
    void thePatchedServerReturnsTheVanillaTickTimesArray() throws Exception {
        Object server = instanceWithField(ProgrammaticDonors.SERVER_TARGET,
                ProgrammaticDonors.TICK_TIMES, "[J", new long[] {1L, 2L, 3L});

        Object answer = invoke(server, ProgrammaticDonors.SERVER_TARGET,
                ProgrammaticDonors.GET_TICK_TIME, "(Lnet/minecraft/class_5321;)[J");

        assertSame(server.getClass().getField(ProgrammaticDonors.TICK_TIMES).get(server), answer,
                "体的语义就是「把原版那一个数组交出去」：换一份副本会让调用方永远看到第一次的快照");
        assertArrayEquals(new long[] {1L, 2L, 3L}, (long[]) answer);
    }

    @Test
    void thePatchedHopperReturnsTheVanillaField() throws Exception {
        Object hopper = instanceWithField(ProgrammaticDonors.HOPPER_TARGET,
                ProgrammaticDonors.LAST_UPDATE_TIME, "J", 4242L);

        Object answer = invoke(hopper, ProgrammaticDonors.HOPPER_TARGET,
                ProgrammaticDonors.GET_LAST_UPDATE_TIME, "()J");

        assertEquals(4242L, answer, "getLastUpdateTime 必须真的读 field_12022，不是返回常量");
    }

    @Test
    void theAllDimensionsScopeIsStatedInTheSummaryLine() {
        String line = HostPatches.tickTimeScopeLine();

        assertTrue(line.contains("member=getTickTime"), "摘要行必须点名是哪条成员: " + line);
        assertTrue(line.contains("scope=all-dimensions"), "摘要行必须说清作用域: " + line);
        assertTrue(line.contains("原版没有按维度分开的计时"),
                "摘要行必须给人读懂的理由，而不是只给一个作用域词: " + line);
    }

    // ---------------------------------------------------------------- 夹具

    /** 造一个带指定字段、构造器把值写进去的假原版类，再把表里那一行补上去，定义成真类。 */
    private static Object instanceWithField(String internalName, String field, String descriptor, Object value)
            throws Exception {
        byte[] patched = new ForgePatchMembers(label -> {
            if (label.equals(ProgrammaticDonors.SERVER_TICK_TIME)) {
                return ProgrammaticDonors.serverTickTime();
            }
            if (label.equals(ProgrammaticDonors.HOPPER_LAST_UPDATE)) {
                return ProgrammaticDonors.hopperLastUpdateTime();
            }
            return null;
        }).patch(internalName, holder(internalName, field, descriptor));

        Class<?> defined = new DefiningLoader().define(internalName.replace('/', '.'), patched);
        Class<?>[] ctorArguments = descriptor.equals("J") ? new Class<?>[] {long.class} : new Class<?>[] {};
        Object instance = descriptor.equals("J")
                ? defined.getDeclaredConstructor(long.class).newInstance(value)
                : defined.getDeclaredConstructor().newInstance();
        defined.getField(field).set(instance, value);
        return instance;
    }

    private static byte[] holder(String internalName, String field, String descriptor) {
        ClassWriter writer = new ClassWriter(ClassWriter.COMPUTE_MAXS);
        writer.visit(Opcodes.V21, Opcodes.ACC_PUBLIC | Opcodes.ACC_SUPER, internalName, null, "java/lang/Object", null);
        writer.visitField(Opcodes.ACC_PUBLIC, field, descriptor, null, null).visitEnd();

        MethodVisitor noArg = writer.visitMethod(Opcodes.ACC_PUBLIC, "<init>", "()V", null, null);
        noArg.visitCode();
        noArg.visitVarInsn(Opcodes.ALOAD, 0);
        noArg.visitMethodInsn(Opcodes.INVOKESPECIAL, "java/lang/Object", "<init>", "()V", false);
        noArg.visitInsn(Opcodes.RETURN);
        noArg.visitMaxs(0, 0);
        noArg.visitEnd();

        if (descriptor.equals("J")) {
            MethodVisitor longArg = writer.visitMethod(Opcodes.ACC_PUBLIC, "<init>", "(J)V", null, null);
            longArg.visitCode();
            longArg.visitVarInsn(Opcodes.ALOAD, 0);
            longArg.visitMethodInsn(Opcodes.INVOKESPECIAL, "java/lang/Object", "<init>", "()V", false);
            longArg.visitVarInsn(Opcodes.ALOAD, 0);
            longArg.visitVarInsn(Opcodes.LLOAD, 1);
            longArg.visitFieldInsn(Opcodes.PUTFIELD, internalName, field, descriptor);
            longArg.visitInsn(Opcodes.RETURN);
            longArg.visitMaxs(0, 0);
            longArg.visitEnd();
        }
        writer.visitEnd();
        return writer.toByteArray();
    }

    private static Object invoke(Object receiver, String internalName, String name, String descriptor)
            throws Exception {
        String binaryName = internalName.replace('/', '.');
        for (var method : receiver.getClass().getMethods()) {
            if (method.getName().equals(name) && org.objectweb.asm.Type.getMethodDescriptor(method).equals(descriptor)) {
                return method.getParameterCount() == 0 ? method.invoke(receiver) : method.invoke(receiver, new Object[] {null});
            }
        }
        throw new AssertionError(binaryName + " 上找不到 " + name + descriptor + "：补丁没落上去");
    }

    private static final class DefiningLoader extends ClassLoader {

        DefiningLoader() {
            super(TickTimeMemberPatchTest.class.getClassLoader());
        }

        Class<?> define(String binaryName, byte[] bytes) {
            return defineClass(binaryName, bytes, 0, bytes.length);
        }

        /**
         * 反射取方法会解析参数类型，所以 {@code net.minecraft.class_5321}（{@code ResourceKey}）必须能解析到。
         * 我们树里没有这个类的垫片（用不到），这里现造一个空的——**只为了把参数类型解析出来**，
         * 不是把它当产品依赖。
         */
        @Override
        protected Class<?> findClass(String name) throws ClassNotFoundException {
            if (!"net.minecraft.class_5321".equals(name)) {
                throw new ClassNotFoundException(name);
            }
            ClassWriter writer = new ClassWriter(0);
            // 接口不许带 ACC_SUPER（JVM 判 Illegal class modifiers），所以只留 PUBLIC|ABSTRACT|INTERFACE。
            writer.visit(Opcodes.V21, Opcodes.ACC_PUBLIC | Opcodes.ACC_ABSTRACT | Opcodes.ACC_INTERFACE,
                    "net/minecraft/class_5321", null, "java/lang/Object", null);
            writer.visitEnd();
            byte[] bytes = writer.toByteArray();
            return defineClass(name, bytes, 0, bytes.length);
        }
    }
}
