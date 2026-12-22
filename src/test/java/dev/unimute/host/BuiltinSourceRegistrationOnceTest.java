package dev.unimute.host;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.util.HashSet;
import java.util.List;
import java.util.Map;
import java.util.TreeSet;
import java.util.stream.Collectors;
import org.junit.jupiter.api.Test;

/**
 * 内置注入源在一次装配里只许登记一次。
 *
 * <p>此前 {@link InjectionWiring#apply} 先把内置源放进 {@code mixins}，{@code applyForBatch} 又先加一遍再
 * {@code addAll(mixins)}：同一份内置源进引擎两次，于是站点行与台账翻倍、同一处钩子被写两次调用、
 * priority 也被第二份顶掉。这份用例钉的就是「一次装配 = 一份内置源」——重复登记时同一站点会印两行，
 * 行集合出现重复，而 header 的 {@code sources=} 也会与站点行里的来源数对不上。
 */
class BuiltinSourceRegistrationOnceTest {

    @Test
    void everyBuiltinSiteIsListedExactlyOnce() throws Exception {
        InjectionWiring.Applied applied = InjectionWiring.applyForBatch(List.of(), Map.of(), List.of());

        List<String> sites = applied.builtinSites().stream()
                .filter(line -> line.startsWith("builtin-site "))
                .toList();
        assertTrue(!sites.isEmpty(), "没有宿主类时内置源也要逐条印出来: " + applied.builtinSites());
        assertEquals(sites.size(), new HashSet<>(sites).size(),
                "同一内置站点只许一行；重复登记会印出两行完全相同的内容: " + sites);

        String header = applied.builtinSites().stream()
                .filter(line -> line.startsWith("builtin-sites "))
                .findFirst()
                .orElseThrow(() -> new AssertionError("缺 builtin-sites 节头: " + applied.builtinSites()));
        int sourcesInHeader = Integer.parseInt(header.replaceAll(".*\\bsources=(\\d+).*", "$1"));
        TreeSet<String> mixinsInSites = sites.stream()
                .map(line -> line.replaceAll(".*\\bmixin=(\\S+).*", "$1"))
                .collect(Collectors.toCollection(TreeSet::new));
        assertEquals(mixinsInSites.size(), sourcesInHeader,
                "节头的 sources= 必须等于站点行里出现的不同来源数（重复登记时它会小一倍）: " + header);
    }
}
