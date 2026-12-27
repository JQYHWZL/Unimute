/*
 * Licensed to the Apache Software Foundation (ASF) under one or more
 * contributor license agreements. See the NOTICE file distributed with
 * this work for additional information regarding copyright ownership.
 * The ASF licenses this file to You under the Apache license, Version 2.0
 * (the "License"); you may not use this file except in compliance with
 * the License. You may obtain a copy of the License at
 *
 *      http://www.apache.org/licenses/LICENSE-2.0
 *
 * Unless required by applicable law or agreed to in writing, software
 * distributed under the License is distributed on an "AS IS" BASIS,
 * WITHOUT WARRANTIES OR CONDITIONS OF ANY KIND, either express or implied.
 * See the license for the specific language governing permissions and
 * limitations under the license.
 */

/*
 * upstream: Apache Log4j 2.19.0（log4j-api / log4j-core / log4j-slf4j2-impl）；本文件按该版本对标。
 */
package org.apache.logging.log4j.core.pattern;

import java.util.Collections;
import java.util.HashMap;
import java.util.Locale;
import java.util.Map;

import org.apache.logging.log4j.status.StatusLogger;

/**
 * Renders an input as ANSI escaped output.
 *
 * <p>上游 2.19.0 借 {@code org.fusesource.jansi.Ansi} / {@code AnsiRenderer.Code} 拼 ANSI 序列。
 * 本运行期把 jansi 当作可选依赖、不带它的类（带了会顶掉模组自己带的那份同 FQN），因此这里把
 * jansi 的那两张表换成等价的本地 SGR 编号：同样的 {@code @|code(,code)* text|@} 语法、同样的颜色/属性
 * 编号、同样的默认样式表。差异只在值类型：{@code DefaultExceptionStyleMap} 的值是本类的
 * {@code int[]} SGR 序列，不是 jansi 的 {@code AnsiRenderer.Code[]}（擦除后都是
 * {@code Map<String, ...[]>}，公开方法描述符一致）。
 */
public final class JAnsiTextRenderer implements TextRenderer {

    public static final Map<String, int[]> DefaultExceptionStyleMap;
    static final Map<String, int[]> DefaultMessageStyleMap;
    private static final Map<String, Map<String, int[]>> PrefedinedStyleMaps;

    private static final String BEGIN_TOKEN = "@|";
    private static final String END_TOKEN = "|@";
    private static final String CODE_TEXT_SEPARATOR = " ";

    private static final int WHITE = 37;
    private static final int RED = 31;
    private static final int YELLOW = 33;
    private static final int BOLD = 1;
    private static final int BG_RED = 41;

    /** jansi {@code AnsiRenderer.Code} 的等价名字表（名字 → SGR 编号）。 */
    private static final Map<String, Integer> CODES = buildCodes();

    private static Map<String, Integer> buildCodes() {
        final Map<String, Integer> codes = new HashMap<>();
        codes.put("BLACK", 30);
        codes.put("RED", 31);
        codes.put("GREEN", 32);
        codes.put("YELLOW", 33);
        codes.put("BLUE", 34);
        codes.put("MAGENTA", 35);
        codes.put("CYAN", 36);
        codes.put("WHITE", 37);
        codes.put("DEFAULT", 39);
        codes.put("FG_BLACK", 30);
        codes.put("FG_RED", 31);
        codes.put("FG_GREEN", 32);
        codes.put("FG_YELLOW", 33);
        codes.put("FG_BLUE", 34);
        codes.put("FG_MAGENTA", 35);
        codes.put("FG_CYAN", 36);
        codes.put("FG_WHITE", 37);
        codes.put("FG_DEFAULT", 39);
        codes.put("BG_BLACK", 40);
        codes.put("BG_RED", 41);
        codes.put("BG_GREEN", 42);
        codes.put("BG_YELLOW", 43);
        codes.put("BG_BLUE", 44);
        codes.put("BG_MAGENTA", 45);
        codes.put("BG_CYAN", 46);
        codes.put("BG_WHITE", 47);
        codes.put("BG_DEFAULT", 49);
        codes.put("RESET", 0);
        codes.put("INTENSITY_BOLD", 1);
        codes.put("INTENSITY_FAINT", 2);
        codes.put("ITALIC", 3);
        codes.put("UNDERLINE", 4);
        codes.put("BLINK_SLOW", 5);
        codes.put("BLINK_FAST", 6);
        codes.put("BLINK_OFF", 25);
        codes.put("NEGATIVE_ON", 7);
        codes.put("NEGATIVE_OFF", 27);
        codes.put("CONCEAL_ON", 8);
        codes.put("CONCEAL_OFF", 28);
        codes.put("UNDERLINE_DOUBLE", 21);
        codes.put("UNDERLINE_OFF", 24);
        codes.put("BOLD", 1);
        codes.put("FAINT", 2);
        return Collections.unmodifiableMap(codes);
    }

    private static void put(final Map<String, int[]> map, final String name, final int... codes) {
        map.put(name, codes);
    }

    static {
        final Map<String, Map<String, int[]>> tempPreDefs = new HashMap<>();
        // Default style: Spock
        {
            final Map<String, int[]> map = new HashMap<>();
            put(map, "Prefix", WHITE);
            put(map, "Name", BG_RED, WHITE);
            put(map, "NameMessageSeparator", BG_RED, WHITE);
            put(map, "Message", BG_RED, WHITE, BOLD);
            put(map, "At", WHITE);
            put(map, "CauseLabel", WHITE);
            put(map, "Text", WHITE);
            put(map, "More", WHITE);
            put(map, "Suppressed", WHITE);
            // StackTraceElement
            put(map, "StackTraceElement.ClassName", YELLOW);
            put(map, "StackTraceElement.ClassMethodSeparator", YELLOW);
            put(map, "StackTraceElement.MethodName", YELLOW);
            put(map, "StackTraceElement.NativeMethod", YELLOW);
            put(map, "StackTraceElement.FileName", RED);
            put(map, "StackTraceElement.LineNumber", RED);
            put(map, "StackTraceElement.Container", RED);
            put(map, "StackTraceElement.ContainerSeparator", WHITE);
            put(map, "StackTraceElement.UnknownSource", RED);
            // ExtraClassInfo
            put(map, "ExtraClassInfo.Inexact", YELLOW);
            put(map, "ExtraClassInfo.Container", YELLOW);
            put(map, "ExtraClassInfo.ContainerSeparator", YELLOW);
            put(map, "ExtraClassInfo.Location", YELLOW);
            put(map, "ExtraClassInfo.Version", YELLOW);
            // Save
            DefaultExceptionStyleMap = Collections.unmodifiableMap(map);
            tempPreDefs.put("Spock", DefaultExceptionStyleMap);
        }
        // Style: Kirk
        {
            final Map<String, int[]> map = new HashMap<>();
            put(map, "Prefix", WHITE);
            put(map, "Name", BG_RED, YELLOW, BOLD);
            put(map, "NameMessageSeparator", BG_RED, YELLOW);
            put(map, "Message", BG_RED, WHITE, BOLD);
            put(map, "At", WHITE);
            put(map, "CauseLabel", WHITE);
            put(map, "Text", WHITE);
            put(map, "More", WHITE);
            put(map, "Suppressed", WHITE);
            // StackTraceElement
            put(map, "StackTraceElement.ClassName", BG_RED, WHITE);
            put(map, "StackTraceElement.ClassMethodSeparator", BG_RED, YELLOW);
            put(map, "StackTraceElement.MethodName", BG_RED, YELLOW);
            put(map, "StackTraceElement.NativeMethod", BG_RED, YELLOW);
            put(map, "StackTraceElement.FileName", RED);
            put(map, "StackTraceElement.LineNumber", RED);
            put(map, "StackTraceElement.Container", RED);
            put(map, "StackTraceElement.ContainerSeparator", WHITE);
            put(map, "StackTraceElement.UnknownSource", RED);
            // ExtraClassInfo
            put(map, "ExtraClassInfo.Inexact", YELLOW);
            put(map, "ExtraClassInfo.Container", WHITE);
            put(map, "ExtraClassInfo.ContainerSeparator", WHITE);
            put(map, "ExtraClassInfo.Location", YELLOW);
            put(map, "ExtraClassInfo.Version", YELLOW);
            // Save
            tempPreDefs.put("Kirk", Collections.unmodifiableMap(map));
        }
        {
            final Map<String, int[]> temp = new HashMap<>();
            DefaultMessageStyleMap = Collections.unmodifiableMap(temp);
        }
        PrefedinedStyleMaps = Collections.unmodifiableMap(tempPreDefs);
    }

    private final String beginToken;
    private final int beginTokenLen;
    private final String endToken;
    private final int endTokenLen;
    private final Map<String, int[]> styleMap;

    public JAnsiTextRenderer(final String[] formats, final Map<String, int[]> defaultStyleMap) {
        String tempBeginToken = BEGIN_TOKEN;
        String tempEndToken = END_TOKEN;
        Map<String, int[]> map;
        if (formats.length > 1) {
            final String allStylesStr = formats[1];
            // Style def split
            final String[] allStyleAssignmentsArr = allStylesStr.split(" ");
            map = new HashMap<>(allStyleAssignmentsArr.length + defaultStyleMap.size());
            map.putAll(defaultStyleMap);
            for (final String styleAssignmentStr : allStyleAssignmentsArr) {
                final String[] styleAssignmentArr = styleAssignmentStr.split("=");
                if (styleAssignmentArr.length != 2) {
                    StatusLogger.getLogger().warn("{} parsing style \"{}\", expected format: StyleName=Code(,Code)*",
                            getClass().getSimpleName(), styleAssignmentStr);
                } else {
                    final String styleName = styleAssignmentArr[0];
                    final String codeListStr = styleAssignmentArr[1];
                    final String[] codeNames = codeListStr.split(",");
                    if (codeNames.length == 0) {
                        StatusLogger.getLogger().warn(
                                "{} parsing style \"{}\", expected format: StyleName=Code(,Code)*",
                                getClass().getSimpleName(), styleAssignmentStr);
                    } else {
                        switch (styleName) {
                        case "BeginToken":
                            tempBeginToken = codeNames[0];
                            break;
                        case "EndToken":
                            tempEndToken = codeNames[0];
                            break;
                        case "StyleMapName":
                            final String predefinedMapName = codeNames[0];
                            final Map<String, int[]> predefinedMap = PrefedinedStyleMaps.get(predefinedMapName);
                            if (predefinedMap != null) {
                                map.putAll(predefinedMap);
                            } else {
                                StatusLogger.getLogger().warn("Unknown predefined map name {}, pick one of {}",
                                        predefinedMapName, PrefedinedStyleMaps.keySet());
                            }
                            break;
                        default:
                            final int[] codes = new int[codeNames.length];
                            for (int i = 0; i < codes.length; i++) {
                                codes[i] = toCode(codeNames[i]);
                            }
                            map.put(styleName, codes);
                        }
                    }
                }
            }
        } else {
            map = defaultStyleMap;
        }
        styleMap = map;
        beginToken = tempBeginToken;
        endToken = tempEndToken;
        beginTokenLen = tempBeginToken.length();
        endTokenLen = tempEndToken.length();
    }

    public Map<String, int[]> getStyleMap() {
        return styleMap;
    }

    private static void appendCode(final StringBuilder output, final int code) {
        output.append('\u001b').append('[').append(code).append('m');
    }

    private String render(final String text, final String... names) {
        final StringBuilder output = new StringBuilder();
        for (final String name : names) {
            final int[] codes = styleMap.get(name);
            if (codes != null) {
                for (final int code : codes) {
                    appendCode(output, code);
                }
            } else {
                appendCode(output, toCode(name));
            }
        }
        output.append(text);
        appendCode(output, 0);
        return output.toString();
    }

    @Override
    public void render(final String input, final StringBuilder output, final String styleName)
            throws IllegalArgumentException {
        output.append(render(input, styleName));
    }

    @Override
    public void render(final StringBuilder input, final StringBuilder output) throws IllegalArgumentException {
        int i = 0;
        int j;
        int k;

        while (true) {
            j = input.indexOf(beginToken, i);
            if (j == -1) {
                output.append(input);
                return;
            }
            output.append(input.substring(i, j));
            k = input.indexOf(endToken, j);

            if (k == -1) {
                output.append(input);
                return;
            }
            j += beginTokenLen;
            final String spec = input.substring(j, k);

            final String[] items = spec.split(CODE_TEXT_SEPARATOR, 2);
            if (items.length == 1) {
                output.append(input);
                return;
            }
            final String replacement = render(items[1], items[0].split(","));

            output.append(replacement);

            i = k + endTokenLen;
        }
    }

    private static int toCode(final String name) {
        final Integer code = CODES.get(name.toUpperCase(Locale.ENGLISH));
        if (code == null) {
            throw new IllegalArgumentException("No enum constant org.fusesource.jansi.AnsiRenderer.Code." + name.toUpperCase(Locale.ENGLISH));
        }
        return code;
    }

    @Override
    public String toString() {
        return "JAnsiMessageRenderer [beginToken=" + beginToken + ", beginTokenLen=" + beginTokenLen + ", endToken="
                + endToken + ", endTokenLen=" + endTokenLen + ", styleMap=" + styleMap + "]";
    }

}
