package org.apache.logging.log4j.util;

import org.apache.logging.log4j.message.Message;

/**
 * upstream: log4j2 <b>2.19.0</b> {@code org.apache.logging.log4j.util.MessageSupplier}
 * （{@code interface}，单抽象方法 {@code Message get()}）。
 *
 * <p>存在的理由：上游 {@code Logger} 有 {@code info(MessageSupplier)} 这一整族重载，形参类型就是它；
 * 不声明它，那一族的描述符里就有个解析不了的类型。语义是「<b>只有该级别会写出时才求值</b>」——
 * 调用方拿它把昂贵的字符串拼接推到门槛之后。
 *
 * <p>与 {@link Supplier} 的区别在上游是一条判据：{@code Supplier} 给任意对象（按 {@code String.valueOf} 落成正文），
 * {@code MessageSupplier} 直接给一条 {@link Message}（模板与参数的分工由它自己决定）。
 */
public interface MessageSupplier {

    /** 造一条消息；调用方保证只在级别门槛通过之后才调它。 */
    Message get();
}
