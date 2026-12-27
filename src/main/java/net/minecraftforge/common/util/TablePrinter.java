package net.minecraftforge.common.util;

import java.util.ArrayList;
import java.util.Collection;
import java.util.List;
import java.util.function.Function;

/**
 * 上游 Forge 47.4.28 的 {@code net.minecraftforge.common.util.TablePrinter}：把一组行按若干列
 * 格式化成等宽文本表（ModListScreen 的「加载器信息」面板用它）。
 *
 * <p>语义与上游一致：每列宽度取「表头长度 / 各行取值长度」的最大值 + 2；表头居中、数据列左右补空格；
 * 行分隔线宽度按全部列宽 + 3 计算；{@code header(name, supplier, right)} 第三参为 true 时数据右对齐。
 */
public class TablePrinter<T> {

    private final List<Header<T>> headers = new ArrayList<>();
    private final List<T> rows = new ArrayList<>();

    public TablePrinter<T> header(String name, Function<T, String> supplier) {
        return header(name, supplier, false);
    }

    public TablePrinter<T> header(String name, Function<T, String> supplier, boolean right) {
        headers.add(new Header<>(name, supplier, right));
        return this;
    }

    public void clearRows() {
        rows.clear();
    }

    public TablePrinter<T> add(T row) {
        rows.add(row);
        return this;
    }

    @SafeVarargs
    public final TablePrinter<T> add(T row, T... more) {
        add(row);
        for (T each : more) {
            add(each);
        }
        return this;
    }

    public TablePrinter<T> add(Collection<? extends T> rows) {
        rows.forEach(this::add);
        return this;
    }

    @Override
    public String toString() {
        StringBuilder buf = new StringBuilder();
        build(buf);
        return buf.toString();
    }

    public void build(StringBuilder buf) {
        int[] count = new int[headers.size()];
        int width = 1;
        for (int x = 0; x < count.length; x++) {
            count[x] = headers.get(x).name.length() + 2;
        }
        for (T row : rows) {
            for (int x = 0; x < count.length; x++) {
                count[x] = Math.max(count[x], headers.get(x).supplier.apply(row).length() + 2);
            }
        }
        for (int x = 0; x < count.length; x++) {
            width += count[x] + 3;
        }
        line(buf, width);
        for (int x = 0; x < count.length; x++) {
            Header<T> header = headers.get(x);
            int left = (count[x] - header.name.length()) / 2;
            int right = count[x] - header.name.length() - left;
            buf.append('|').append(' ');
            pad(buf, left);
            buf.append(header.name);
            pad(buf, right);
            buf.append(' ');
        }
        buf.append('|').append('\n');
        line(buf, width);
        for (T row : rows) {
            for (int x = 0; x < count.length; x++) {
                Header<T> header = headers.get(x);
                String data = header.supplier.apply(row);
                int padding = count[x] - data.length();
                buf.append('|').append(' ');
                if (header.right) {
                    pad(buf, padding);
                }
                buf.append(data);
                if (!header.right) {
                    pad(buf, padding);
                }
                buf.append(' ');
            }
            buf.append('|').append('\n');
        }
        line(buf, width);
    }

    private static void line(StringBuilder buf, int size) {
        buf.append('|');
        for (int x = 0; x < size - 2; x++) {
            buf.append('-');
        }
        buf.append('|').append('\n');
    }

    private static void pad(StringBuilder buf, int size) {
        for (int y = 0; y < size; y++) {
            buf.append(' ');
        }
    }

    private static final class Header<T> {
        private final String name;
        private final Function<T, String> supplier;
        private final boolean right;

        private Header(String name, Function<T, String> supplier, boolean right) {
            this.name = name;
            this.supplier = supplier;
            this.right = right;
        }
    }
}
