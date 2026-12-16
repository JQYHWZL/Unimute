/**
 * Forge 给酿造台加的补丁面（对标 Forge 1.20.1 / 47.4.x 的 {@code net.minecraftforge.common.brewing}）。
 *
 * <p>本包在 9 条版本线上是同名存在的（{@code cross-version.tsv} 的 {@code names_verdict=ALL_LINES_SAME}
 * 覆盖了该包下被引用的类型）。这里只补 {@code package-info}，因为上游 universal jar 里这个包没有任何
 * 公开类型被模组按名引用——事件在 {@code net.minecraftforge.event.brewing}，配方接口在
 * {@code net.minecraftforge.common.brewing} 且已由其它批次覆盖。
 */
package net.minecraftforge.common.brewing;
