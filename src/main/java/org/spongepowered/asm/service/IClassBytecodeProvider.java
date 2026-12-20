package org.spongepowered.asm.service;

import java.io.IOException;
import org.objectweb.asm.tree.ClassNode;

/**
 * 上游 Mixin 0.8.5 的 {@code org.spongepowered.asm.service.IClassBytecodeProvider}：
 * 「按名拿到一个类的字节视图」。
 *
 * <h2>语料证据</h2>
 *
 * <p>{@code getClassNode(String)} 在语料里被真实调用（3 处），返回 {@code org.objectweb.asm.tree.ClassNode}。
 *
 * <h2>对齐情况（{@code javap} 原文，0.8.5）</h2>
 *
 * <pre>
 * public interface org.spongepowered.asm.service.IClassBytecodeProvider {
 *   org.objectweb.asm.tree.ClassNode getClassNode(java.lang.String) throws ClassNotFoundException, IOException;
 *   org.objectweb.asm.tree.ClassNode getClassNode(java.lang.String, boolean)
 *       throws ClassNotFoundException, IOException;
 * }
 * </pre>
 *
 * <p><b>实现了</b>：两条（接口，无默认体）。<b>没实现</b>：无。
 */
public interface IClassBytecodeProvider {

    ClassNode getClassNode(String name) throws ClassNotFoundException, IOException;

    ClassNode getClassNode(String name, boolean runTransformers) throws ClassNotFoundException, IOException;
}
