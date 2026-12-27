/**
 * upstream: net.minecraftforge:forge:1.20.1-47.4.28 / 1.21.1-52.1.20（见 tools/shim-surface/upstream-src.manifest）
 */
package net.minecraftforge.fml;

import com.google.gson.Gson;
import java.io.BufferedReader;
import java.io.IOException;
import java.io.InputStream;
import java.io.InputStreamReader;
import java.net.URISyntaxException;
import java.net.URL;
import java.net.http.HttpClient;
import java.net.http.HttpRequest;
import java.net.http.HttpResponse;
import java.time.Duration;
import java.util.ArrayList;
import java.util.Collections;
import java.util.LinkedHashMap;
import java.util.LinkedList;
import java.util.List;
import java.util.Map;
import java.util.concurrent.ConcurrentHashMap;
import java.util.stream.Collectors;
import java.util.zip.GZIPInputStream;
import net.minecraftforge.fml.loading.FMLConfig;
import net.minecraftforge.fml.loading.FMLLoader;
import net.minecraftforge.forgespi.language.IModInfo;
import org.apache.logging.log4j.LogManager;
import org.apache.logging.log4j.Logger;
import org.apache.maven.artifact.versioning.ComparableVersion;

/**
 * Forge 的更新检查（对标 {@code net.minecraftforge:fmlcore:1.20.1-47.4.28} 里同名类，按反编译源对齐）。
 *
 * <p>{@link #startVersionCheck()} 起一个名为 {@code Forge Version Check} 的线程：
 * 配置里 {@code versionCheck} 关了就直接返回；否则对每个带 updateURL 的模组拉 JSON、
 * 与 {@code promos} 表比对并记下 {@link CheckResult}。{@link #getResult(IModInfo)} 未检查过时答
 * {@code PENDING}（上游同一个 {@code PENDING_CHECK} 常量）。
 */
public class VersionChecker {
    private static final Logger LOGGER = LogManager.getLogger();
    private static final int MAX_HTTP_REDIRECTS = Integer.getInteger("http.maxRedirects", 20);
    private static final int HTTP_TIMEOUT_SECS = Integer.getInteger("http.timeoutSecs", 15);
    private static final Map<IModInfo, CheckResult> RESULTS = new ConcurrentHashMap<>();
    private static final CheckResult PENDING_CHECK = new CheckResult(Status.PENDING, null, null, null);

    public static void startVersionCheck() {
        new Thread("Forge Version Check") {
            private HttpClient client;

            @Override
            public void run() {
                if (!FMLConfig.getBoolConfigValue(FMLConfig.ConfigValue.VERSION_CHECK)) {
                    LOGGER.info("Global Forge version check system disabled, no further processing.");
                    return;
                }
                this.client = HttpClient.newBuilder()
                        .connectTimeout(Duration.ofSeconds(HTTP_TIMEOUT_SECS)).build();
                VersionChecker.gatherMods().forEach(this::process);
            }

            private String openUrlString(URL url, IModInfo mod)
                    throws IOException, URISyntaxException, InterruptedException {
                URL currentUrl = url;
                StringBuilder sb = new StringBuilder();
                sb.append("Java-http-client/").append(System.getProperty("java.version")).append(' ');
                sb.append("MinecraftForge/").append(FMLLoader.versionInfo().mcAndForgeVersion()).append(' ');
                sb.append(mod.getModId()).append('/').append(mod.getVersion());
                String userAgent = sb.toString();
                for (int redirects = 0; redirects < MAX_HTTP_REDIRECTS; redirects++) {
                    HttpRequest request = HttpRequest.newBuilder().uri(currentUrl.toURI())
                            .timeout(Duration.ofSeconds(HTTP_TIMEOUT_SECS))
                            .setHeader("Accept-Encoding", "gzip")
                            .setHeader("User-Agent", userAgent)
                            .GET().build();
                    HttpResponse<InputStream> response =
                            this.client.send(request, HttpResponse.BodyHandlers.ofInputStream());
                    int responseCode = response.statusCode();
                    if (responseCode < 300 || responseCode > 399) {
                        String bodyStr;
                        boolean isGzipEncoded =
                                response.headers().firstValue("Content-Encoding").orElse("").equals("gzip");
                        try (InputStream inStream =
                                     isGzipEncoded ? new GZIPInputStream(response.body()) : response.body();
                             BufferedReader bufferedReader =
                                     new BufferedReader(new InputStreamReader(inStream))) {
                            bodyStr = bufferedReader.lines().collect(Collectors.joining("\n"));
                        }
                        return bodyStr;
                    }
                    String newLocation = response.headers().firstValue("Location")
                            .orElseThrow(() -> new IOException(
                                    "Got a 3xx response code but Location header was null while trying to fetch " + url));
                    currentUrl = new URL(currentUrl, newLocation);
                }
                throw new IOException("Too many redirects while trying to fetch " + url);
            }

            private void process(IModInfo mod) {
                Status status = Status.PENDING;
                ComparableVersion target = null;
                LinkedHashMap<ComparableVersion, String> changes = null;
                String display_url = null;
                try {
                    if (mod.getUpdateURL().isEmpty()) {
                        return;
                    }
                    URL url = mod.getUpdateURL().get();
                    LOGGER.info("[{}] Starting version check at {}", mod.getModId(), url.toString());
                    String data = this.openUrlString(url, mod);
                    LOGGER.debug("[{}] Received version check data:\n{}", mod.getModId(), data);
                    @SuppressWarnings("unchecked")
                    Map<String, Object> json = new Gson().fromJson(data, Map.class);
                    @SuppressWarnings("unchecked")
                    Map<String, String> promos = (Map<String, String>) json.get("promos");
                    display_url = (String) json.get("homepage");
                    String mcVersion = FMLLoader.versionInfo().mcVersion();
                    String rec = promos.get(mcVersion + "-recommended");
                    String lat = promos.get(mcVersion + "-latest");
                    ComparableVersion current = new ComparableVersion(mod.getVersion().toString());
                    if (rec != null) {
                        ComparableVersion recommended = new ComparableVersion(rec);
                        int diff = recommended.compareTo(current);
                        if (diff == 0) {
                            status = Status.UP_TO_DATE;
                        } else if (diff < 0) {
                            ComparableVersion latest;
                            status = Status.AHEAD;
                            if (lat != null && current.compareTo(latest = new ComparableVersion(lat)) < 0) {
                                status = Status.OUTDATED;
                                target = latest;
                            }
                        } else {
                            status = Status.OUTDATED;
                            target = recommended;
                        }
                    } else if (lat != null) {
                        ComparableVersion latest = new ComparableVersion(lat);
                        status = current.compareTo(latest) < 0 ? Status.BETA_OUTDATED : Status.BETA;
                        target = latest;
                    } else {
                        status = Status.BETA;
                    }
                    LOGGER.info("[{}] Found status: {} Current: {} Target: {}",
                            mod.getModId(), status, current, target);
                    changes = new LinkedHashMap<>();
                    @SuppressWarnings("unchecked")
                    Map<String, String> tmp = (Map<String, String>) json.get(mcVersion);
                    if (tmp != null) {
                        ArrayList<ComparableVersion> ordered = new ArrayList<>();
                        for (String key : tmp.keySet()) {
                            ComparableVersion ver = new ComparableVersion(key);
                            if (ver.compareTo(current) <= 0 || (target != null && ver.compareTo(target) >= 1)) {
                                continue;
                            }
                            ordered.add(ver);
                        }
                        Collections.sort(ordered);
                        for (ComparableVersion ver : ordered) {
                            changes.put(ver, tmp.get(ver.toString()));
                        }
                    }
                } catch (Exception e) {
                    LOGGER.warn("Failed to process update information", e);
                    status = Status.FAILED;
                }
                RESULTS.put(mod, new CheckResult(status, target, changes, display_url));
            }
        }.start();
    }

    private static List<IModInfo> gatherMods() {
        LinkedList<IModInfo> ret = new LinkedList<>();
        for (IModInfo info : ModList.get().getMods()) {
            if (!info.getUpdateURL().isPresent()) {
                continue;
            }
            ret.add(info);
        }
        return ret;
    }

    public static CheckResult getResult(IModInfo mod) {
        return RESULTS.getOrDefault(mod, PENDING_CHECK);
    }

    /** 上游 {@code VersionChecker.Status}（枚举）：七个常量顺序照 {@code $VALUES}。 */
    public enum Status {
        PENDING,
        FAILED,
        UP_TO_DATE,
        OUTDATED(3, true),
        AHEAD,
        BETA,
        BETA_OUTDATED(6, true);

        private final int sheetOffset;
        private final boolean draw;
        private final boolean animated;

        Status() {
            this(0, false, false);
        }

        Status(int sheetOffset, boolean animated) {
            this(sheetOffset, true, animated);
        }

        Status(int sheetOffset, boolean draw, boolean animated) {
            this.sheetOffset = sheetOffset;
            this.draw = draw;
            this.animated = animated;
        }

        public int getSheetOffset() {
            return sheetOffset;
        }

        public boolean shouldDraw() {
            return draw;
        }

        public boolean isAnimated() {
            return animated;
        }

        public boolean isOutdated() {
            return this == OUTDATED || this == BETA_OUTDATED;
        }
    }

    /** 上游 {@code VersionChecker.CheckResult}（record）：一次版本检查的结果（状态、目标版本、变更表、URL）。纯数据。 */
    public record CheckResult(Status status, ComparableVersion target,
            Map<ComparableVersion, String> changes, String url) {
    }
}
