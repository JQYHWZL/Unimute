package net.minecraftforge.eventbus;

import org.objectweb.asm.tree.MethodNode;

/**
 * eventbus 6.2.33 内部的名字常量表（对标 {@code net.minecraftforge.eventbus.Names}）。
 *
 * <p>本文件只写上游包内 record {@code Names.Method}：(方法名, 描述符) 的二元组，
 * 并可对 ASM 的 {@link MethodNode} 判等（{@code name} 与 {@code desc} 都相等才算）。
 *
 * <p><b>与模组的优先级</b>：本类属于<b>兜底实现</b>——模组若自带同名类，以模组的为准（一个名字一个定义者）；
 * 只有模组没有提供时，才落到本类。
 */
final class Names {

    private Names() {
    }

    /** 上游包内 record {@code Names.Method}：(方法名, 描述符)。{@code equals(MethodNode)} 与上游字节逐条一致。 */
    record Method(String name, String desc) {

        boolean equals(MethodNode node) {
            return name.equals(node.name) && desc.equals(node.desc);
        }
    }
}
