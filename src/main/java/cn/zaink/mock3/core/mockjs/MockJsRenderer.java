package cn.zaink.mock3.core.mockjs;

import cn.zaink.mock3.core.exception.BizException;
import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;
import jdk.nashorn.api.scripting.ClassFilter;
import jdk.nashorn.api.scripting.NashornScriptEngineFactory;
import lombok.extern.slf4j.Slf4j;
import org.springframework.core.io.ClassPathResource;
import org.springframework.stereotype.Component;
import org.springframework.util.StreamUtils;

import javax.annotation.PostConstruct;
import javax.script.ScriptEngine;
import java.io.InputStream;
import java.nio.charset.StandardCharsets;
import java.util.Iterator;
import java.util.Map;
import java.util.concurrent.Callable;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;
import java.util.concurrent.Future;
import java.util.concurrent.TimeUnit;
import java.util.concurrent.TimeoutException;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

/**
 * Renders Mock.js templates inside Nashorn with Java access disabled.
 * Static JSON is returned unchanged. Custom JavaScript is rejected.
 */
@Slf4j
@Component
public class MockJsRenderer {

    private static final int MAX_TEMPLATE_CHARS = 64 * 1024;
    private static final Pattern PLACEHOLDER = Pattern.compile("@([A-Za-z][A-Za-z0-9_]*)(?:\\((.*?)\\))?");
    private static final Pattern SAFE_ARGS = Pattern.compile(
            "^\\s*$|^(?:\\s*(?:-?\\d+(?:\\.\\d+)?|true|false|null|'(?:\\\\'|[^'])*'|\"(?:\\\\\"|[^\"])*\")\\s*,?)+$");
    private static final Pattern CUSTOM_JS = Pattern.compile(
            "(?i)(\\bfunction\\b|=>|\\beval\\s*\\(|\\bJava\\.|\\bPackages\\.|\\bload\\s*\\(|\\bexit\\s*\\(|\\bquit\\s*\\()");

    private final ObjectMapper objectMapper;
    private final ExecutorService executor = Executors.newSingleThreadExecutor();
    private final Object engineLock = new Object();
    private ScriptEngine sharedEngine;
    private String mockJsSource;

    public MockJsRenderer(ObjectMapper objectMapper) {
        this.objectMapper = objectMapper;
    }

    @PostConstruct
    public void loadLibrary() throws Exception {
        ClassPathResource resource = new ClassPathResource("mockjs/mock.js");
        try (InputStream in = resource.getInputStream()) {
            mockJsSource = StreamUtils.copyToString(in, StandardCharsets.UTF_8);
        }
    }

    public String render(String content) {
        return render(content, true);
    }

    public void validate(String content) {
        // Check that the template can generate, without advancing the saved increment.
        render(content, false);
    }

    private String render(String content, boolean persistIncrement) {
        if (content == null) {
            return null;
        }
        if (content.length() > MAX_TEMPLATE_CHARS) {
            throw new BizException(400, "响应模板超过 64KB");
        }
        String trimmed = content.trim();
        if (trimmed.isEmpty()) {
            return content;
        }
        if (CUSTOM_JS.matcher(trimmed).find() && !isJson(trimmed)) {
            throw new BizException(400, "不支持自定义 JavaScript，请使用 Mock.js 模板");
        }
        JsonNode root;
        try {
            root = objectMapper.readTree(trimmed);
        } catch (Exception e) {
            throw new BizException(400, "响应体必须是 JSON 或 Mock.js JSON 模板，不支持自定义 JavaScript");
        }
        if (!isTemplate(root)) {
            return content;
        }
        assertSafePlaceholders(root);
        return evaluate(trimmed, persistIncrement);
    }

    private boolean isJson(String content) {
        try {
            objectMapper.readTree(content);
            return true;
        } catch (Exception e) {
            return false;
        }
    }

    private boolean isTemplate(JsonNode node) {
        if (node == null) {
            return false;
        }
        if (node.isObject()) {
            Iterator<Map.Entry<String, JsonNode>> fields = node.fields();
            while (fields.hasNext()) {
                Map.Entry<String, JsonNode> field = fields.next();
                if (field.getKey().indexOf('|') >= 0 || isTemplate(field.getValue())) {
                    return true;
                }
            }
            return false;
        }
        if (node.isArray()) {
            for (JsonNode child : node) {
                if (isTemplate(child)) {
                    return true;
                }
            }
            return false;
        }
        return node.isTextual() && PLACEHOLDER.matcher(node.asText()).find();
    }

    private void assertSafePlaceholders(JsonNode node) {
        if (node == null) {
            return;
        }
        if (node.isObject()) {
            Iterator<Map.Entry<String, JsonNode>> fields = node.fields();
            while (fields.hasNext()) {
                assertSafePlaceholders(fields.next().getValue());
            }
            return;
        }
        if (node.isArray()) {
            for (JsonNode child : node) {
                assertSafePlaceholders(child);
            }
            return;
        }
        if (!node.isTextual()) {
            return;
        }
        Matcher matcher = PLACEHOLDER.matcher(node.asText());
        while (matcher.find()) {
            String args = matcher.group(2);
            if (args != null && !SAFE_ARGS.matcher(args).matches()) {
                throw new BizException(400, "不支持自定义 JavaScript 表达式: @{}({})", matcher.group(1), args);
            }
        }
    }

    private String evaluate(final String templateJson, final boolean persistIncrement) {
        Future<String> future = executor.submit(new Callable<String>() {
            @Override
            public String call() throws Exception {
                synchronized (engineLock) {
                    if (sharedEngine == null) {
                        sharedEngine = newEngine();
                        // Mock.js advances "id|+1" by mutating the parsed template object.
                        sharedEngine.eval("var __mockTemplates = {};");
                    }
                    sharedEngine.put("templateJson", templateJson);
                    sharedEngine.put("persistIncrement", persistIncrement ? "1" : "0");
                    Object result = sharedEngine.eval(
                            "(function(){"
                                    + "var key = String(templateJson);"
                                    + "var template;"
                                    + "if (persistIncrement === '1') {"
                                    + "  if (!__mockTemplates[key]) { __mockTemplates[key] = JSON.parse(key); }"
                                    + "  template = __mockTemplates[key];"
                                    + "} else {"
                                    + "  template = JSON.parse(key);"
                                    + "}"
                                    + "return JSON.stringify(Mock.mock(template));"
                                    + "})()");
                    return result == null ? "null" : String.valueOf(result);
                }
            }
        });
        try {
            return future.get(2, TimeUnit.SECONDS);
        } catch (TimeoutException e) {
            future.cancel(true);
            throw new BizException(400, "Mock.js 模板执行超时");
        } catch (Exception e) {
            Throwable cause = e.getCause() == null ? e : e.getCause();
            throw new BizException(400, "Mock.js 模板无法生成: {}", cause.getMessage());
        }
    }

    private ScriptEngine newEngine() throws Exception {
        NashornScriptEngineFactory factory = new NashornScriptEngineFactory();
        ScriptEngine engine = factory.getScriptEngine(new String[]{"--no-java"}, null, new ClassFilter() {
            @Override
            public boolean exposeToScripts(String className) {
                return false;
            }
        });
        if (engine == null) {
            throw new BizException(500, "当前 Java 运行时没有 Nashorn，无法执行 Mock.js");
        }
        engine.eval(mockJsSource);
        return engine;
    }
}
