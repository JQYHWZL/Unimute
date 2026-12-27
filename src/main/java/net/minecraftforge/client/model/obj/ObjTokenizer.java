/**
 * upstream: net.minecraftforge:forge:1.20.1-47.4.28 / 1.21.1-52.1.20（见 tools/shim-surface/upstream-src.manifest）
 */
package net.minecraftforge.client.model.obj;

import java.io.BufferedReader;
import java.io.IOException;
import java.io.InputStream;
import java.io.InputStreamReader;
import java.nio.charset.StandardCharsets;
import java.util.ArrayList;
import java.util.Arrays;

/**
 * OBJ 文件的按行分词器（对标 {@code net.minecraftforge:forge:1.20.1-47.4.28} 里同名类，按反编译源对齐）：
 * 跳过 {@code #} 注释行、支持行尾 {@code \\} 续行、按空白切分并滤掉空串。
 */
public class ObjTokenizer implements AutoCloseable {
    private final BufferedReader lineReader;

    public ObjTokenizer(InputStream inputStream) {
        this.lineReader = new BufferedReader(new InputStreamReader(inputStream, StandardCharsets.UTF_8));
    }

    public String[] readAndSplitLine(boolean ignoreEmptyLines) throws IOException {
        do {
            String currentLine;
            if ((currentLine = this.lineReader.readLine()) == null) {
                return null;
            }
            ArrayList<String> lineParts = new ArrayList<>();
            if (currentLine.startsWith("#")) {
                currentLine = "";
            }
            if (currentLine.length() > 0) {
                boolean hasContinuation;
                do {
                    String tmp = (hasContinuation = currentLine.endsWith("\\"))
                            ? currentLine.substring(0, currentLine.length() - 1) : currentLine;
                    Arrays.stream(tmp.split("[\t ]+"))
                            .filter(s -> s != null && !s.isEmpty())
                            .forEach(lineParts::add);
                } while ((!hasContinuation
                        || (currentLine = this.lineReader.readLine()) != null && currentLine.length() != 0
                        && !currentLine.startsWith("#")) && hasContinuation);
            }
            if (lineParts.size() <= 0) {
                continue;
            }
            return lineParts.toArray(new String[0]);
        } while (ignoreEmptyLines);
        return new String[0];
    }

    @Override
    public void close() throws IOException {
        this.lineReader.close();
    }
}
