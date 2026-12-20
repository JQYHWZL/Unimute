package org.spongepowered.asm.service;

import java.net.URL;

/**
 * 上游 Mixin 0.8.5 的 {@code org.spongepowered.asm.service.IClassProvider}：
 * 「Mixin 怎么读类」的服务面（类路径 + 按名找类）。
 *
 * <h2>语料证据</h2>
 *
 * <p>{@code IClassProvider.findClass(String, boolean)} 在语料里被真实调用；本接口是那条调用的接收者类型。
 *
 * <h2>对齐情况（{@code javap} 原文，0.8.5）</h2>
 *
 * <pre>
 * public interface org.spongepowered.asm.service.IClassProvider {
 *   java.net.URL[] getClassPath();
 *   java.lang.Class&lt;?&gt; findClass(java.lang.String) throws java.lang.ClassNotFoundException;
 *   java.lang.Class&lt;?&gt; findClass(java.lang.String, boolean) throws java.lang.ClassNotFoundException;
 *   java.lang.Class&lt;?&gt; findAgentClass(java.lang.String, boolean) throws java.lang.ClassNotFoundException;
 * }
 * </pre>
 *
 * <p><b>实现了</b>：四条全部（接口，无默认体）。<b>没实现</b>：无。
 */
public interface IClassProvider {

    URL[] getClassPath();

    Class<?> findClass(String name) throws ClassNotFoundException;

    Class<?> findClass(String name, boolean initialize) throws ClassNotFoundException;

    Class<?> findAgentClass(String name, boolean initialize) throws ClassNotFoundException;
}
