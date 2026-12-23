package dev.unimute.merge;

/** 参数自检：本层的输入由装配层交上来，空串只可能是我们自己拼错了。 */
final class Texts {

    private Texts() {}

    static String require(String value, String what) {
        if (value == null || value.isBlank()) {
            throw new IllegalArgumentException(what + " 不能为空");
        }
        return value;
    }

    static String orEmpty(String value) {
        return value == null ? "" : value;
    }
}
