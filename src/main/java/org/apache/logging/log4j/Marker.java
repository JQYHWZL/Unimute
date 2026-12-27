package org.apache.logging.log4j;

import java.io.Serializable;

/**
 * 上游 log4j2 2.19.0 的 {@code org.apache.logging.log4j.Marker}（interface，{@code extends Serializable}）。
 *
 * <p>存在的理由：模组与 Mojang 自己的 {@code com.mojang.logging.LogUtils} 都会按这个类型解析成员，
 * 少声明一个成员在模组侧是 {@code NoSuchMethodError}——真事故：
 * {@code NoSuchMethodError: 'org.apache.logging.log4j.Marker org.apache.logging.log4j.Marker.setParents(...)'}
 * 让 {@code com.mojang.logging.LogUtils} 初始化失败，touhoulittlemaid 的构造器入口点整条抛异常
 * （{@code MOD_CLASS_UNRESOLVED}）。
 *
 * <p><b>公开面按上游保留</b>（{@code javap} 对 {@code log4j-api-2.19.0.jar} 的逐条比对）：
 * {@code addParents} / {@code setParents} / {@code getParents} / {@code hasParents} /
 * {@code isInstanceOf(Marker)} / {@code isInstanceOf(String)} / {@code remove} / {@code getName} /
 * {@code equals} / {@code hashCode}。少一个就是运行期 {@code NoSuchMethodError}，多一个没人调不收费。
 *
 * <p>语义按上游：marker 有 parent 层次，{@code isInstanceOf} 沿父链判定（自己也算自己的实例），
 * 相等按名字。实现在 {@link MarkerManager} 里。
 */

/*
 * upstream: Apache Log4j 2.19.0（log4j-api / log4j-core / log4j-slf4j2-impl）；本文件按该版本对标。
 */
public interface Marker extends Serializable {

    /** 追加父 marker 并返回自身（上游语义：同一父重复追加只保留一次）。 */
    Marker addParents(Marker... markers);

    /** marker 名（上游语义：非空、小写优先）。 */
    String getName();

    /** 父 marker 副本（上游语义：没有父时返回空数组，不是 null）。 */
    Marker[] getParents();

    /** 有没有父 marker。 */
    boolean hasParents();

    /** 沿父链判「这个 marker 是不是 {@code marker} 的实例」（上游语义：自己也算）。 */
    boolean isInstanceOf(Marker marker);

    /** 按名字沿父链判实例（上游语义：自己也算）。 */
    boolean isInstanceOf(String name);

    /** 从父链里摘掉 {@code marker}（上游语义：连同父链的父链一起摘，返回是否摘到过）。 */
    boolean remove(Marker marker);

    /** 整组替换父 marker 并返回自身。 */
    Marker setParents(Marker... markers);

    /** 相等按名字（上游语义：两个名字相同的 marker 相等）。 */
    @Override
    boolean equals(Object other);

    /** 与 {@link #equals(Object)} 一致：名字的哈希。 */
    @Override
    int hashCode();
}
