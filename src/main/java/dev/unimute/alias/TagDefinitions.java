package dev.unimute.alias;

/**
 * 把一条资源路径读成「注册表 + 标签写法」。
 *
 * <p>数据包里的标签文件路径就是标签的身份：{@code data/forge/tags/items/ingots/iron.json} 声明的是
 * {@code forge:ingots/iron}（注册表 {@code items}）。这一段转换必须只有一处，理由与别名表本身相同——
 * 两处各写一份，「这一段是注册表还是标签路径的一部分」迟早有一处搞错，而错了的表现是
 * 「这个标签从来没被收录过」，看起来像模组的问题。
 *
 * <p>不是标签文件的路径返回 {@link Located.NotATag}，<b>不是</b>空串或 null：调用方要能区分
 * 「这不是标签」与「这是标签但读不出来」，把它们并成一个「没有」，路径解析的 bug 就会静默。
 */
public final class TagDefinitions {

    /** 一次路径解析的结局。 */
    public sealed interface Located permits Located.Found, Located.NotATag {

        /** 读出来了：{@code registry} 是注册表 id（{@code items}/{@code blocks}/…），{@code spelling} 是标签写法。 */
        record Found(String registry, String spelling) implements Located {}

        /** 不是标签文件（或路径不足以取到标签 id）；{@code why} 写清哪一段缺了。 */
        record NotATag(String why) implements Located {}
    }

    private static final String DATA = "data/";

    private static final String TAGS = "/tags/";

    private static final String JSON = ".json";

    private TagDefinitions() {}

    /** 读一条数据侧条目路径。 */
    public static Located of(String path) {
        if (path == null || path.isEmpty()) {
            return new Located.NotATag("路径是空的");
        }
        if (!path.startsWith(DATA)) {
            return new Located.NotATag("不在 data/ 下：" + path);
        }
        int tags = path.indexOf(TAGS);
        if (tags < 0) {
            return new Located.NotATag("不在 data/<namespace>/tags/ 下：" + path);
        }
        if (!path.endsWith(JSON)) {
            return new Located.NotATag("不是 .json（标签文件都是 JSON）：" + path);
        }
        String namespace = path.substring(DATA.length(), tags);
        String rest = path.substring(tags + TAGS.length(), path.length() - JSON.length());
        if (namespace.isEmpty()) {
            return new Located.NotATag("缺命名空间段：" + path);
        }
        int slash = rest.indexOf('/');
        if (slash <= 0 || slash == rest.length() - 1) {
            return new Located.NotATag("缺注册表段或标签路径段（data/<ns>/tags/<registry>/<path>.json）：" + path);
        }
        String registry = rest.substring(0, slash);
        String tagPath = rest.substring(slash + 1);
        return new Located.Found(registry, namespace + ":" + tagPath);
    }
}
