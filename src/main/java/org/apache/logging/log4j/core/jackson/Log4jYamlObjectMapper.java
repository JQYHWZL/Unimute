/*
 * upstream: Apache Log4j 2.22.1（log4j-core）；本文件按该版本对标。
 *
 * 2.22.1 的 `Log4jYamlObjectMapper extends com.fasterxml.jackson.dataformat.yaml.YAMLMapper`；
 * 1.20.1 编译视图没有 jackson-dataformat-yaml，因此按 ObjectMapper 落地，构造器签名与上游一致。
 */
package org.apache.logging.log4j.core.jackson;

import com.fasterxml.jackson.annotation.JsonInclude;
import com.fasterxml.jackson.databind.ObjectMapper;

public class Log4jYamlObjectMapper extends ObjectMapper {

    private static final long serialVersionUID = 1L;

    public Log4jYamlObjectMapper() {
        this(false, true, false);
    }

    public Log4jYamlObjectMapper(
            final boolean encodeThreadContextAsList,
            final boolean includeStacktrace,
            final boolean stacktraceAsString) {
        super();
        this.registerModule(new Log4jYamlModule(encodeThreadContextAsList, includeStacktrace, stacktraceAsString));
        this.setSerializationInclusion(JsonInclude.Include.NON_EMPTY);
    }
}
