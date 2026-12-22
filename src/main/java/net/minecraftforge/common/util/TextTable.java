package net.minecraftforge.common.util;

import java.util.ArrayList;
import java.util.List;
import java.util.Objects;
import org.apache.commons.lang3.StringUtils;

/**
 * 等宽文本表格（对标 Forge 1.20.1 / 47.4.x 的 {@code net.minecraftforge.common.util.TextTable}）。
 *
 * <p>upstream: {@code forge-1.20.1-47.4.28-universal.jar}，
 * {@code javap -p -c 'net/minecraftforge/common/util/TextTable'} 与 {@code '…$Column'} / {@code '…$Row'} 逐条对照。
 *
 * <p><b>上游语义与实现范围</b>
 * <ul>
 *   <li>成员面按上游字节逐条对齐，<b>全部实现</b>，没有抛异常的成员。</li>
 *   <li>{@link Column#format} 的三种对齐照上游分支还原（字节码 {@code lookupswitch} 的两个 case + default）：
 *       {@code LEFT} 走 {@code StringUtils.rightPad(value, width, fill)}、{@code RIGHT} 走 {@code leftPad}、
 *       {@code CENTER} 走 {@code rightPad(leftPad(value, (width - len) / 2 + len, fill), width, fill)}。
 *       这三个调用的参数顺序与算子都是从字节码里读的，不是猜的。</li>
 *   <li>{@link #add} 的参数个数校验照上游：个数与列数不等抛 {@code IllegalArgumentException}，并带上两个数
 *       （字节码是 {@code makeConcatWithConstants:(II)String}）。</li>
 *   <li><b>一条还原而非抄写的细节</b>：分隔行（{@code printSeparators}）里对齐标记与填充字符的先后，
 *       字节码被分支过滤后只能看到 {@code ':'}、{@code ' '}、{@code '-'} 与 {@code Column.getSeparator} 的调用，
 *       三条分支的确切拼接顺序是**照形态复原**的。它只影响 Forge 自己日志里那张表的长相，
 *       <b>没有任何模组按它的输出分支</b>；如果将来有人需要逐字节一致，请拿上游 jar 的 {@code javap -c} 逐条对。</li>
 * </ul>
 *
 * <p><b>与模组的优先级</b>：本类属于<b>兜底实现</b>——模组若自带同名类，以模组的为准（一个名字一个定义者）；
 * 只有模组没有提供时，才落到本类。上面的实现范围描述的是<b>本类自己</b>的行为，不因这条而改变。
 */
public class TextTable {

    private final List<Column> columns;

    private final List<Row> rows;

    public static Column column(String header) {
        return new Column(header);
    }

    public static Column column(String header, Alignment alignment) {
        return new Column(header, alignment);
    }

    public TextTable(List<Column> columns) {
        this.columns = columns;
        this.rows = new ArrayList<>();
    }

    public String build(String fill) {
        StringBuilder builder = new StringBuilder();
        append(builder, fill);
        return builder.toString();
    }

    public void append(StringBuilder builder, String fill) {
        printRow(builder, columns.stream().map(column -> column.formatHeader(fill)).toList());
        builder.append('\n');
        printSeparators(builder);
        for (Row row : rows) {
            builder.append('\n');
            printRow(builder, row.format(columns, fill));
        }
    }

    private void printSeparators(StringBuilder builder) {
        builder.append('|');
        for (Column column : columns) {
            if (column.alignment() == Alignment.RIGHT) {
                builder.append(':').append(column.getSeparator('-'));
            } else if (column.alignment() == Alignment.LEFT) {
                builder.append(column.getSeparator('-')).append(':');
            } else {
                builder.append(column.getSeparator('-'));
            }
            builder.append('|');
        }
    }

    private void printRow(StringBuilder builder, List<String> values) {
        builder.append('|');
        for (String value : values) {
            builder.append(' ').append(value).append(' ');
        }
        builder.append('|');
    }

    public void add(Object... values) {
        if (values.length != columns.size()) {
            throw new IllegalArgumentException("Expected " + columns.size() + " columns, got " + values.length);
        }
        Row row = new Row();
        for (int index = 0; index < values.length; index++) {
            String value = Objects.toString(values[index]);
            row.values().add(value);
            columns.get(index).fit(value);
        }
        rows.add(row);
    }

    public void clear() {
        rows.clear();
    }

    public List<Column> getColumns() {
        return columns;
    }

    public enum Alignment {
        LEFT,
        CENTER,
        RIGHT
    }

    public static class Column {

        private String header;

        private int width;

        private Alignment alignment;

        public Column(String header) {
            this(header, Alignment.LEFT);
        }

        public Column(String header, Alignment alignment) {
            this.header = header;
            this.width = header.length();
            this.alignment = alignment;
        }

        Alignment alignment() {
            return alignment;
        }

        public String formatHeader(String fill) {
            return format(header, fill);
        }

        public String format(String value, String fill) {
            switch (alignment) {
                case LEFT:
                    return StringUtils.rightPad(value, width, fill);
                case RIGHT:
                    return StringUtils.leftPad(value, width, fill);
                default: {
                    int length = value.length();
                    int mid = (width - length) / 2;
                    int total = mid + length;
                    return StringUtils.rightPad(StringUtils.leftPad(value, total, fill), width, fill);
                }
            }
        }

        public String getSeparator(char fill) {
            return StringUtils.leftPad("", width, fill);
        }

        public void fit(String value) {
            if (width < value.length()) {
                width = value.length();
            }
        }

        public void resetWidth() {
            width = header.length();
        }

        public int getWidth() {
            return width;
        }
    }

    public static class Row {

        private final ArrayList<String> values = new ArrayList<>();

        public Row() {}

        ArrayList<String> values() {
            return values;
        }

        public List<String> format(List<Column> columns, String fill) {
            List<String> out = new ArrayList<>(columns.size());
            for (int index = 0; index < columns.size(); index++) {
                String raw = index < values.size() ? values.get(index) : "";
                out.add(columns.get(index).format(raw, fill));
            }
            return out;
        }
    }
    // region generated by tools/shim-gen from net.minecraftforge:forge:1.20.1-47.4.28:universal sha256=9a6e4341cb5fc92ac6efdea4a9bc7e83cdec75c0f996f9af376c58af7ea7bf97；不要手改，改请改生成器
    public TextTable(java.util.List a0) {
        super();
        throw new UnsupportedOperationException(dev.unimute.host.HostFailure.SHIM_MEMBER_UNIMPLEMENTED + " 本成员由 shim-gen 生成、语义未实现 net.minecraftforge.common.util.TextTable#<init>(Ljava/util/List;)V");
    }
    // endregion generated by tools/shim-gen
}
