package dev.unimute.convert;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

import dev.unimute.preflight.host.MappingProfile;
import java.nio.charset.StandardCharsets;
import org.junit.jupiter.api.Test;

/**
 * {@link RefMap.Resolved#exact()} 的口径：**原样键命中才是表的事实**，前缀兜底是我们自己的启发式。
 *
 * <p>上游 {@code ReferenceMapper.remap} 只有原样键查找（{@code classMappings.get(reference)}），
 * 查不到就原样返回——没有任何前缀匹配。我们的前缀兜底是超越上游的一步，它的产出必须带
 * {@code exact=false} 交出去，消费方才不会把「表没写、我们替它猜的映射」当成表的事实。
 */
class RefMapExactHitFlagTest {

    private static final String MIXIN = "net/example/mixin/WildcardMixin";

    private static RefMap refMap(String json) throws Exception {
        return RefMap.parse(json.getBytes(StandardCharsets.UTF_8), SrgMapping.shared(), MappingProfile.minecraft1201());
    }

    @Test
    void exactWildcardKeyHitIsExact() throws Exception {
        RefMap map = refMap("""
                {
                  "mappings": {
                    "%s": {
                      "tick*": "Lnet/minecraft/class_310;method_1504()V"
                    }
                  }
                }
                """.formatted(MIXIN));

        RefMap.Resolved resolved = map.resolve(MIXIN, "tick*");
        assertEquals("method_1504()V", resolved.member());
        assertTrue(resolved.wildcard(), "选择器带量词的事实要在返回里活下来");
        assertTrue(resolved.exact(), "键与选择器逐字相同：这是表的事实");
    }

    @Test
    void prefixFallbackHitIsNotExact() throws Exception {
        RefMap map = refMap("""
                {
                  "mappings": {
                    "%s": {
                      "tick*": "Lnet/minecraft/class_310;method_1504()V"
                    }
                  }
                }
                """.formatted(MIXIN));

        RefMap.Resolved resolved = map.resolve(MIXIN, "tickExtra");
        assertTrue(resolved.wildcard(), "被通配键的前缀兜底命中");
        assertFalse(resolved.exact(), "上游没有这一步查找：兜底命中不是表的事实，不许被当成表值承载");
    }

    @Test
    void plainExactKeyHitIsExact() throws Exception {
        RefMap map = refMap("""
                {
                  "mappings": {
                    "%s": {
                      "tick": "Lnet/minecraft/class_310;method_1504()V"
                    }
                  }
                }
                """.formatted(MIXIN));

        RefMap.Resolved resolved = map.resolve(MIXIN, "tick");
        assertFalse(resolved.wildcard());
        assertTrue(resolved.exact());
    }
}
