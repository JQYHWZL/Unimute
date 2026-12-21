package dev.unimute.alias;

import java.util.regex.Pattern;

/**
 * 「这段文本是不是这个 kind 的合法写法」——别名表的唯一语法闸门。
 *
 * <h2>为什么语法判在查表之前</h2>
 *
 * <p>「写法非法」与「表里没有」对玩家是两件事：前者是输入坏了（模组写错、路径坏了），必须<b>拒绝并不猜</b>；
 * 后者是我们没收录，记一条缺口就行。把它们折成一个「查不到」，就会出现最贵的那种错：坏输入被当成正常缺席，
 * 于是它既不被拒绝、也不出现在记录表里——我们在报表上「什么都没发生」，而模组那边少了一整块内容。
 *
 * <h2>判据为什么收得这么紧</h2>
 *
 * <p>这三档写法的合法形态由上游自己定死：MC 的资源命名全是小写（大写在大写化的文件系统上会变成两个资源），
 * 类名是内部名（斜杠分隔），成员必须带 owner（同名成员在多个类上都有，单名字定位不了）。
 * 收紧要付的代价是「某些怪写法被拒」；放松的代价是「两种不同的东西被并成一个」。
 * 前者会让一条真实告警出现，后者会让玩家的配方悄悄串味——所以收着判。
 *
 * <p>合法形态<b>不做归一化以外的改动</b>：类名的点分形态是合法输入，归一成斜杠后写进表；
 * 标签不做任何大小写或分隔符改写（{@code forge:ingots/iron} 与 {@code forge:ingots_iron} 是两个标签）。
 */
public final class Spelling {

    /** 一次语法判定的结局。两档互斥，{@link Malformed} 必须被消费（拒绝或记未命中行）。 */
    public sealed interface Verdict permits Verdict.Ok, Verdict.Malformed {

        /** 合法；{@code canonical} 是表里查键用的形态。 */
        record Ok(String canonical) implements Verdict {}

        /** 不合法；{@code detail} 写清哪一处不合语法（进未命中行的 {@code detail=}）。 */
        record Malformed(String detail) implements Verdict {}
    }

    /** 标签命名空间：MC 允许小写字母、数字与 {@code _-}.。 */
    private static final Pattern TAG_NAMESPACE = Pattern.compile("[a-z0-9_.-]+");

    /** 标签路径：小写字母、数字与 {@code _-./}；空段与 {@code .}/{@code ..} 另判。 */
    private static final Pattern TAG_PATH = Pattern.compile("[a-z0-9_./-]+");

    /** 类名的一段（内部名形态）：允许 {@code $} 内嵌类，首字符不许是数字。 */
    private static final Pattern TYPE_SEGMENT = Pattern.compile("[A-Za-z_$][A-Za-z0-9_$]*");

    /** 成员名：允许 {@code <init>} / {@code <clinit>} 这类合成名。 */
    private static final Pattern MEMBER_NAME = Pattern.compile("[A-Za-z_$<][A-Za-z0-9_$<>]*");

    private static final int MAX_LENGTH = 512;

    private Spelling() {}

    /** 按 kind 判一次；这是全仓唯一一处「什么样的写法算合法」的判据。 */
    public static Verdict check(SemanticKind kind, String spelling) {
        if (kind == null) {
            throw new IllegalArgumentException("spelling.kind 不许为 null：不判 kind 就没法判语法");
        }
        if (spelling == null) {
            return new Verdict.Malformed("写法是 null：不是「没有这个写法」，是根本没给");
        }
        if (spelling.isEmpty()) {
            return new Verdict.Malformed("写法是空串");
        }
        if (spelling.length() > MAX_LENGTH) {
            return new Verdict.Malformed("写法长度 " + spelling.length() + " 超过上限 " + MAX_LENGTH);
        }
        return switch (kind) {
            case TAG -> tag(spelling);
            case CLASS -> type(spelling);
            case MEMBER -> member(spelling);
        };
    }

    private static Verdict tag(String spelling) {
        if (spelling.startsWith("#")) {
            return new Verdict.Malformed("标签写法不带 # 前缀：原文里的 # 是引用记法，标签本身是 namespace:path");
        }
        int colon = spelling.indexOf(':');
        if (colon < 0) {
            return new Verdict.Malformed("标签写法必须是 namespace:path，这里没有冒号");
        }
        if (colon != spelling.lastIndexOf(':')) {
            return new Verdict.Malformed("标签写法里出现不止一个冒号");
        }
        String namespace = spelling.substring(0, colon);
        String path = spelling.substring(colon + 1);
        if (!TAG_NAMESPACE.matcher(namespace).matches()) {
            return new Verdict.Malformed("命名空间「" + namespace + "」不是小写字母/数字/_-./ 组成的合法命名空间");
        }
        if (!TAG_PATH.matcher(path).matches()) {
            return new Verdict.Malformed("标签路径「" + path + "」含非法字符（MC 的资源路径是全小写字母/数字/_-./）");
        }
        if (path.startsWith("/") || path.endsWith("/") || path.contains("//")) {
            return new Verdict.Malformed("标签路径「" + path + "」有空段（前导/尾随/连续斜杠）");
        }
        for (String segment : path.split("/")) {
            if (segment.equals(".") || segment.equals("..")) {
                return new Verdict.Malformed("标签路径「" + path + "」含 . 或 .. 段");
            }
        }
        return new Verdict.Ok(spelling);
    }

    private static Verdict type(String spelling) {
        if (spelling.indexOf(';') >= 0 || spelling.indexOf('(') >= 0 || spelling.indexOf('[') >= 0) {
            return new Verdict.Malformed("类名写法带描述符/签名记号（; ( [）：那不是类名，是类型描述符或方法签名");
        }
        if (containsWhitespace(spelling)) {
            return new Verdict.Malformed("类名写法含空白字符");
        }
        boolean slash = spelling.indexOf('/') >= 0;
        boolean dot = spelling.indexOf('.') >= 0;
        if (slash && dot) {
            return new Verdict.Malformed("类名里同时出现 / 与 . 两种分隔符：分不清是内部名还是点分名");
        }
        String[] segments = spelling.split(slash ? "/" : "\\.", -1);
        if (segments.length < 2) {
            return new Verdict.Malformed("类名「" + spelling + "」没有包名：一段的名字不是可查的类名");
        }
        for (String segment : segments) {
            if (!TYPE_SEGMENT.matcher(segment).matches()) {
                return new Verdict.Malformed("类名段「" + segment + "」不是合法标识符");
            }
        }
        if (slash) {
            return new Verdict.Ok(spelling);
        }
        return new Verdict.Ok(String.join("/", segments));
    }

    private static Verdict member(String spelling) {
        int hash = spelling.indexOf('#');
        if (hash < 0) {
            return new Verdict.Malformed("成员写法必须是 owner#name（可带描述符）：只写名字定位不了成员——同名成员在多个类上都有");
        }
        if (hash != spelling.lastIndexOf('#')) {
            return new Verdict.Malformed("成员写法里出现不止一个 #");
        }
        String owner = spelling.substring(0, hash);
        String rest = spelling.substring(hash + 1);
        if (rest.isEmpty()) {
            return new Verdict.Malformed("# 后面没有成员名");
        }
        Verdict ownerVerdict = type(owner);
        if (ownerVerdict instanceof Verdict.Malformed malformed) {
            return new Verdict.Malformed("owner 不合类名语法：" + malformed.detail());
        }
        String canonicalOwner = ((Verdict.Ok) ownerVerdict).canonical();
        int paren = rest.indexOf('(');
        String name = paren < 0 ? rest : rest.substring(0, paren);
        String descriptor = paren < 0 ? "" : rest.substring(paren);
        if (!MEMBER_NAME.matcher(name).matches()) {
            return new Verdict.Malformed("成员名「" + name + "」不是合法标识符");
        }
        if (!descriptor.isEmpty()) {
            if (!descriptor.startsWith("(") || !descriptor.endsWith(")") || descriptor.length() < 3) {
                return new Verdict.Malformed("描述符「" + descriptor + "」不是 (参数)返回 的括号形态");
            }
            if (containsWhitespace(descriptor)) {
                return new Verdict.Malformed("描述符「" + descriptor + "」含空白字符");
            }
        }
        return new Verdict.Ok(canonicalOwner + "#" + name + descriptor);
    }

    private static boolean containsWhitespace(String text) {
        for (int index = 0; index < text.length(); index++) {
            if (Character.isWhitespace(text.charAt(index))) {
                return true;
            }
        }
        return false;
    }
}
