package dev.unimute.convert;

import com.fasterxml.jackson.core.JsonLocation;
import com.fasterxml.jackson.core.JsonProcessingException;
import com.fasterxml.jackson.core.io.JsonEOFException;
import java.io.IOException;

/**
 * 描述符解析失败时「坏在哪一段」的唯一算法。
 *
 * <p><b>为什么要有这一个类</b>：同一个「描述符读不动」的结论在四个入口各写一遍（归属判定、Forge/NeoForge 的
 * mixin 配置、原生包 lock/declare），位置文字一旦各写各的，就会出现「同一份坏文件在不同入口给出不同坐标」——
 * 而坐标是让人去原文核对的那把尺子。
 *
 * <p><b>判据（2026-12-14 踩出来的）</b>：截断在不同语法位置抛的异常类不同——文件末尾停在数组/对象中间时
 * Jackson 抛 {@code JsonParseException}（消息 `Unexpected end-of-input within/between … entries`），
 * 只有部分形态才是 {@code JsonEOFException}。所以判「是否截断」必须**同时看类与消息**，
 * 只认类会把最常见的那种漏成「语法写错」。
 */
public final class DescriptorJson {

    private DescriptorJson() {}

    /**
     * 失败位置后缀，直接拼在拒绝理由后面：`；位置 line=… column=… byte-offset=…；条目长度=… 字节`，
     * 截断形态再补一句「输入在读取中结束」。
     *
     * <p>不返回 null、也不返回空串：拿不到坐标时至少给条目长度——理由里永远有「这份描述符多长」，
     * 否则「截断在哪」只剩一句形容词。
     */
    public static String failureSite(byte[] content, IOException broken) {
        StringBuilder site = new StringBuilder();
        if (broken instanceof JsonProcessingException processing) {
            JsonLocation where = processing.getLocation();
            if (where != null) {
                site.append("；位置 line=").append(where.getLineNr()).append(" column=").append(where.getColumnNr());
                if (where.getByteOffset() >= 0) {
                    site.append(" byte-offset=").append(where.getByteOffset());
                }
            }
            String original = processing.getOriginalMessage() == null ? "" : processing.getOriginalMessage();
            boolean ended = processing instanceof JsonEOFException
                    || original.contains("end-of-input")
                    || original.contains("Unexpected end-of-input");
            site.append("；条目长度=").append(content == null ? 0 : content.length).append(" 字节");
            if (ended) {
                site.append("；输入在读取中结束（文件被截断的形态），不是键名/取值写错");
            }
            return site.toString();
        }
        // 不是 JSON 解析器的异常（读流失败等）：坐标无从谈起，长度仍然给得出来。
        site.append("；条目长度=").append(content == null ? 0 : content.length).append(" 字节");
        return site.toString();
    }
}
