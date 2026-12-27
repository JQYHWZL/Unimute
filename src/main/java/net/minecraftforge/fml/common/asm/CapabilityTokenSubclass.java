package net.minecraftforge.fml.common.asm;

import cpw.mods.modlauncher.serviceapi.ILaunchPluginService;
import java.util.ArrayDeque;
import java.util.Deque;
import java.util.EnumSet;
import org.objectweb.asm.MethodVisitor;
import org.objectweb.asm.Type;
import org.objectweb.asm.signature.SignatureReader;
import org.objectweb.asm.signature.SignatureVisitor;
import org.objectweb.asm.tree.ClassNode;
import org.objectweb.asm.tree.MethodNode;

/**
 * CapabilityToken 子类生成（对标 {@code net.minecraftforge:fmlloader:1.20.1-47.4.28} 里同名类，
 * 按反编译源对齐）：{@code CapabilityToken#getType} 去掉 {@code final}；继承 {@code CapabilityToken} 的子类
 * 从类签名里析出类型，改写出一枚 {@code getType()} 返回字符串常量。
 */
public class CapabilityTokenSubclass implements ILaunchPluginService {
    private static final String FUNC_NAME = "getType";
    private static final String FUNC_DESC = "()Ljava/lang/String;";
    private static final String CAP_INJECT = "net/minecraftforge/common/capabilities/CapabilityToken";
    private static final EnumSet<ILaunchPluginService.Phase> YAY = EnumSet.of(ILaunchPluginService.Phase.AFTER);
    private static final EnumSet<ILaunchPluginService.Phase> NAY =
            EnumSet.noneOf(ILaunchPluginService.Phase.class);

    public String name() {
        return "capability_token_subclass";
    }

    public EnumSet<ILaunchPluginService.Phase> handlesClass(Type classType, boolean isEmpty) {
        if (isEmpty) {
            return NAY;
        }
        String internalName = classType.getInternalName();
        if (internalName.startsWith("net/minecraft/") || internalName.startsWith("com/mojang/")) {
            return NAY;
        }
        return YAY;
    }

    public int processClassWithFlags(ILaunchPluginService.Phase phase, ClassNode classNode, Type classType,
            String reason) {
        if (CAP_INJECT.equals(classNode.name)) {
            for (MethodNode mtd : classNode.methods) {
                if (!FUNC_NAME.equals(mtd.name) || !FUNC_DESC.equals(mtd.desc)) {
                    continue;
                }
                mtd.access &= 0xFFFFFFEF;
            }
            return 256;
        }
        if (CAP_INJECT.equals(classNode.superName)) {
            final Holder cls = new Holder();
            SignatureReader reader = new SignatureReader(classNode.signature);
            reader.accept(new SignatureVisitor(589824) {
                final Deque<String> stack = new ArrayDeque<>();

                @Override
                public void visitClassType(String name) {
                    this.stack.push(name);
                }

                @Override
                public void visitInnerClassType(String name) {
                    this.stack.push(this.stack.pop() + "$" + name);
                }

                @Override
                public void visitEnd() {
                    String val = this.stack.pop();
                    if (!this.stack.isEmpty() && CAP_INJECT.equals(this.stack.peek())) {
                        cls.value = val;
                    }
                }
            });
            if (cls.value == null) {
                throw new IllegalStateException("Could not find signature for CapabilityToken on "
                        + classNode.name + " from " + classNode.signature);
            }
            MethodVisitor mtd = classNode.visitMethod(1, FUNC_NAME, FUNC_DESC, null, new String[0]);
            mtd.visitLdcInsn(cls.value);
            mtd.visitInsn(176);
            mtd.visitEnd();
            return 1;
        }
        return 0;
    }

    private static final class Holder {
        String value;
    }
}
