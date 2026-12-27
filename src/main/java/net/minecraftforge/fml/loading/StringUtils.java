package net.minecraftforge.fml.loading;

import java.net.MalformedURLException;
import java.net.URL;
import java.util.Locale;
import java.util.Map;
import java.util.stream.Stream;
import org.apache.commons.lang3.text.StrSubstitutor;

/**
 * 上游 fmlloader 47.4.28 的 {@code net.minecraftforge.fml.loading.StringUtils}：
 * 大小写折叠（{@code Locale.ROOT}）、后缀判定、占位符替换（StrSubstitutor）。
 */
public class StringUtils {

    public static String toLowerCase(String str) {
        return str.toLowerCase(Locale.ROOT);
    }

    public static String toUpperCase(String str) {
        return str.toUpperCase(Locale.ROOT);
    }

    public static boolean endsWith(String search, String... endings) {
        String lowerSearch = toLowerCase(search);
        return Stream.of(endings).anyMatch(lowerSearch::endsWith);
    }

    public static String parseStringFormat(String input, Map<String, String> properties) {
        return StrSubstitutor.replace(input, properties);
    }

    /** 上游 {@code binToHex}：每个字节写成两位小写十六进制。 */
    public static String binToHex(byte[] bytes) {
        StringBuilder sb = new StringBuilder();
        for (int i = 0; i < bytes.length; i++) {
            sb.append(Integer.toHexString((bytes[i] & 0xF0) >> 4));
            sb.append(Integer.toHexString(bytes[i] & 0xF));
        }
        return sb.toString();
    }

    public static URL toURL(String string) {
        if (string == null || string.trim().isEmpty() || string.contains("myurl.me") || string.contains("example.invalid")) {
            return null;
        }
        try {
            return new URL(string);
        } catch (MalformedURLException e) {
            throw new RuntimeException(e);
        }
    }
    // region forge1211gen net/minecraftforge/fml/loading/StringUtils
    public  static java.lang.String binToHex(byte[] a0) {
        throw new UnsupportedOperationException(dev.unimute.host.HostFailure.SHIM_MEMBER_UNIMPLEMENTED + " 本成员由 shim-gen 生成、语义未实现 net.minecraftforge.fml.loading.StringUtils#binToHex([B)Ljava/lang/String;");
    }
    // endregion forge1211gen
}
