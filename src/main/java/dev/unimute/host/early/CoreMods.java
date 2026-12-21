package dev.unimute.host.early;

import java.io.IOException;
import java.io.InputStream;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.zip.ZipEntry;
import java.util.zip.ZipFile;

/**
 * Forge 的 coremod 声明：读制品里的 {@code META-INF/coremods.json}，把它们逐条点名。
 *
 * <p><b>Provenance</b>：{@code MinecraftForge-1.20.x@732411cb
 * fmlloader/src/main/java/net/minecraftforge/fml/loading/moddiscovery/ModFileParser.java:58-76}
 * （读 `META-INF/coremods.json`，map 的形状是「名字 → 脚本路径」，缺键返回空表）。
 * 上游随后把每一份交给 {@code ICoreModProvider#addCoreMod}（`LoadingModList.java:73-80`），
 * 由 Nashorn 执行脚本产出变压器（coremods-5.2.6 的 {@code CoreModEngine}）。
 *
 * <p><b>我们做到哪一步</b>：
 * <ul>
 *   <li><b>读得到</b>：条目、名字、脚本路径照上游形状读出来，一行一条；</li>
 *   <li><b>执行不了</b>：脚本是 JS，执行器在上游的 {@code CoreModEngine}（无源码、依赖 nashorn），
 *       而且脚本里每一次改写都落在**原版方法体**上——那属 UNIM-313 的补丁面。
 *       所以这里给 {@link #SCRIPT_UNSUPPORTED} 这个码，把「哪件制品、哪一条、哪个脚本」写进缺口记录表，
 *       而不是静默跳过（静默跳过与「这件没声明 coremod」在日志里一模一样）。</li>
 * </ul>
 *
 * <p>语料实测：45 件里 2 件带 coremods.json（Placebo 2 条、xaerominimap 1 条），都是改原版方法体。
 */
public final class CoreMods {

    /** coremod 脚本读到了、但我们不执行 JS：能力缺口，归我们。 */
    public static final String SCRIPT_UNSUPPORTED = "COREMOD_SCRIPT_UNSUPPORTED";

    /** coremods.json 存在但读不出来：制品缺陷（语法/编码坏），与「没有这个键」严格分开。 */
    public static final String DECLARATION_UNREADABLE = "COREMOD_DECLARATION_UNREADABLE";

    private static final String ENTRY = "META-INF/coremods.json";

    /** 一条 coremod 声明：哪件制品的哪一条、脚本在 jar 里的哪个路径。 */
    public record Declaration(String artifact, String name, String scriptPath) {}

    /**
     * 一件制品的 coremod 声明。
     *
     * @param declarations  读出来的条目（按名字排序，确定性）
     * @param problemCode   {@link #DECLARATION_UNREADABLE} 或 {@code null}
     * @param problemDetail 读不出来时的证据（原文片段 / 异常）
     */
    public record Result(List<Declaration> declarations, String problemCode, String problemDetail) {
        public boolean clean() {
            return problemCode == null;
        }
    }

    private CoreMods() {}

    /**
     * 读一件制品。**不抛**：读不出来时给出码与证据，由装配层决定怎么记。
     *
     * @param jar          制品（顶层 jar；嵌套层的 coremods.json 不在本次范围内，见类注释）
     * @param artifactName 记录表里点名用的制品名
     */
    public static Result read(Path jar, String artifactName) {
        java.util.Objects.requireNonNull(jar, "jar");
        if (!Files.isRegularFile(jar)) {
            return reportDefect("制品路径不是普通文件，无法读 " + ENTRY + ": " + jar);
        }
        try (ZipFile zip = new ZipFile(jar.toFile())) {
            ZipEntry entry = zip.getEntry(ENTRY);
            if (entry == null) {
                return new Result(List.of(), null, null);
            }
            String text;
            try (InputStream stream = zip.getInputStream(entry)) {
                text = new String(stream.readAllBytes(), StandardCharsets.UTF_8);
            }
            Map<String, Object> parsed = parseFlatMap(text);
            List<Declaration> declarations = new ArrayList<>();
            for (Map.Entry<String, Object> item : parsed.entrySet()) {
                declarations.add(new Declaration(artifactName, item.getKey(), String.valueOf(item.getValue())));
            }
            declarations.sort(java.util.Comparator.comparing(Declaration::name));
            return new Result(List.copyOf(declarations), null, null);
        } catch (IOException | RuntimeException unreadable) {
            return reportDefect(ENTRY + " 读不出来：" + unreadable.getClass().getName()
                    + (unreadable.getMessage() == null ? "" : ": " + unreadable.getMessage()));
        }
    }

    /** 失败汇：读不懂也是结论，且必须与「没有这个键」分开（唯一的失败汇，SC008）。 */
    private static Result reportDefect(String detail) {
        return new Result(List.of(), DECLARATION_UNREADABLE, detail);
    }

    /**
     * 只解析上游真正用到的形状：一个扁平对象，值是字符串。
     *
     * <p>不用 Gson 是为了让这条判据不依赖「另一份 JSON 读法」的配置（缩进/注释/严格模式）；
     * 形状不对就抛，由 {@link #read} 折成 {@link #DECLARATION_UNREADABLE}——「读不懂」不许当「没有」。
     */
    static Map<String, Object> parseFlatMap(String text) {
        Map<String, Object> result = new LinkedHashMap<>();
        int index = skipWhitespace(text, 0);
        expect(text, index, '{');
        index = skipWhitespace(text, index + 1);
        if (index < text.length() && text.charAt(index) == '}') {
            return result;
        }
        while (index < text.length()) {
            index = skipWhitespace(text, index);
            StringBuilder key = new StringBuilder();
            index = readString(text, index, key);
            index = skipWhitespace(text, index);
            expect(text, index, ':');
            index = skipWhitespace(text, index + 1);
            StringBuilder value = new StringBuilder();
            index = readString(text, index, value);
            result.put(key.toString(), value.toString());
            index = skipWhitespace(text, index);
            if (index < text.length() && text.charAt(index) == ',') {
                index = skipWhitespace(text, index + 1);
                continue;
            }
            expect(text, index, '}');
            return result;
        }
        throw new IllegalArgumentException("coremods.json 在对象结束前就结束了");
    }

    private static int skipWhitespace(String text, int index) {
        int cursor = index;
        while (cursor < text.length() && Character.isWhitespace(text.charAt(cursor))) {
            cursor++;
        }
        return cursor;
    }

    private static void expect(String text, int index, char expected) {
        if (index >= text.length() || text.charAt(index) != expected) {
            throw new IllegalArgumentException("coremods.json 期望 '" + expected + "' 于偏移 " + index
                    + "，实际是 " + (index >= text.length() ? "文件结束" : "'" + text.charAt(index) + "'"));
        }
    }

    private static int readString(String text, int index, StringBuilder sink) {
        expect(text, index, '"');
        int cursor = index + 1;
        while (cursor < text.length()) {
            char current = text.charAt(cursor);
            if (current == '\\') {
                if (cursor + 1 >= text.length()) {
                    break;
                }
                sink.append(text.charAt(cursor + 1));
                cursor += 2;
                continue;
            }
            if (current == '"') {
                return cursor + 1;
            }
            sink.append(current);
            cursor++;
        }
        throw new IllegalArgumentException("coremods.json 的字符串没有结束引号（偏移 " + index + "）");
    }
}
