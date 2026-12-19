package cn.zaink.mock3.core.match;

import cn.zaink.mock3.application.dto.MatchConditionDto;
import cn.zaink.mock3.application.dto.ResponseDto;
import cn.zaink.mock3.core.exception.BizException;
import cn.zaink.mock3.infrastructure.domain.MockUrl;
import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;
import org.springframework.http.HttpMethod;
import org.springframework.stereotype.Component;

import javax.servlet.http.HttpServletRequest;
import java.util.ArrayList;
import java.util.Collections;
import java.util.Comparator;
import java.util.Enumeration;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.regex.Matcher;
import java.util.regex.Pattern;
import java.util.regex.PatternSyntaxException;

/**
 * Selects one enabled rule for a request.
 * Higher priority wins. Fallback rules are used only when no normal rule matches.
 */
@Component
public class RequestMatcher {

    public static final String BODY_ATTRIBUTE = "mock3.requestBody";
    public static final String API_PATH_ATTRIBUTE = "mock3.apiPath";

    private static final Pattern PLACEHOLDER = Pattern.compile("\\{([^{}]+)\\}");

    private final ObjectMapper objectMapper;

    public RequestMatcher(ObjectMapper objectMapper) {
        this.objectMapper = objectMapper;
    }

    public ResponseDto select(List<ResponseDto> rules, MockUrl url, HttpServletRequest request) {
        HttpMethod method = HttpMethod.resolve(request.getMethod());
        List<ResponseDto> candidates = new ArrayList<ResponseDto>();
        for (ResponseDto rule : rules) {
            if (method == rule.getHttpMethod() && rule.getEnable() != null && rule.getEnable() == 1) {
                candidates.add(rule);
            }
        }
        if (candidates.isEmpty()) {
            throw new BizException(405, "没有匹配的请求方法");
        }
        candidates.sort(new Comparator<ResponseDto>() {
            @Override
            public int compare(ResponseDto left, ResponseDto right) {
                int priority = Integer.compare(priorityOf(right), priorityOf(left));
                if (priority != 0) {
                    return priority;
                }
                return String.valueOf(left.getId()).compareTo(String.valueOf(right.getId()));
            }
        });

        String body = bodyOf(request);
        Map<String, String> pathParams = pathParams(url == null ? null : url.getUrl(), apiPath(request));

        ResponseDto fallback = null;
        for (ResponseDto rule : candidates) {
            if (isFallback(rule)) {
                if (fallback == null) {
                    fallback = rule;
                }
                continue;
            }
            if (matches(rule, request, body, pathParams)) {
                return rule;
            }
        }
        if (fallback != null) {
            return fallback;
        }
        throw new BizException(404, "没有匹配的规则，且未配置兜底响应");
    }

    public void validate(List<MatchConditionDto> conditions) {
        if (conditions == null) {
            return;
        }
        for (MatchConditionDto condition : conditions) {
            if (condition == null) {
                continue;
            }
            String operator = normalize(condition.getOperator(), "exact");
            if (!"exact".equals(operator) && !"fuzzy".equals(operator) && !"regex".equals(operator)) {
                throw new BizException(400, "匹配方式只支持 exact、fuzzy、regex");
            }
            String location = normalize(condition.getLocation(), "");
            if (!"query".equals(location) && !"header".equals(location)
                    && !"body".equals(location) && !"path".equals(location)) {
                throw new BizException(400, "匹配位置只支持 query、header、body、path");
            }
            if ("regex".equals(operator)) {
                try {
                    Pattern.compile(condition.getValue() == null ? "" : condition.getValue());
                } catch (PatternSyntaxException e) {
                    throw new BizException(400, "正则表达式无效: {}", condition.getValue());
                }
            }
        }
    }

    private boolean matches(ResponseDto rule, HttpServletRequest request, String body, Map<String, String> pathParams) {
        List<MatchConditionDto> conditions = rule.getMatchRules();
        if (conditions == null || conditions.isEmpty()) {
            return true;
        }
        for (MatchConditionDto condition : conditions) {
            if (condition == null) {
                continue;
            }
            if (!matchesOne(condition, request, body, pathParams)) {
                return false;
            }
        }
        return true;
    }

    private boolean matchesOne(MatchConditionDto condition, HttpServletRequest request, String body, Map<String, String> pathParams) {
        String location = normalize(condition.getLocation(), "");
        String actual;
        if ("query".equals(location)) {
            actual = request.getParameter(condition.getName());
        } else if ("header".equals(location)) {
            actual = header(request, condition.getName());
        } else if ("body".equals(location)) {
            actual = bodyValue(body, condition.getName());
        } else if ("path".equals(location)) {
            actual = pathParams.get(condition.getName());
        } else {
            return false;
        }
        return compare(actual, condition.getOperator(), condition.getValue());
    }

    private boolean compare(String actual, String operator, String expected) {
        if (actual == null) {
            return false;
        }
        String op = normalize(operator, "exact");
        String want = expected == null ? "" : expected;
        if ("fuzzy".equals(op)) {
            return actual.toLowerCase(Locale.ROOT).contains(want.toLowerCase(Locale.ROOT));
        }
        if ("regex".equals(op)) {
            try {
                return Pattern.compile(want).matcher(actual).find();
            } catch (PatternSyntaxException e) {
                return false;
            }
        }
        return actual.equals(want);
    }

    private String bodyValue(String body, String field) {
        if (body == null) {
            return null;
        }
        if (field == null || field.trim().isEmpty()) {
            return body;
        }
        try {
            JsonNode root = objectMapper.readTree(body);
            JsonNode node = root.get(field);
            if (node == null || node.isNull()) {
                return null;
            }
            return node.isValueNode() ? node.asText() : node.toString();
        } catch (Exception e) {
            return null;
        }
    }

    private String header(HttpServletRequest request, String name) {
        if (name == null) {
            return null;
        }
        Enumeration<String> names = request.getHeaderNames();
        while (names != null && names.hasMoreElements()) {
            String current = names.nextElement();
            if (name.equalsIgnoreCase(current)) {
                return request.getHeader(current);
            }
        }
        return null;
    }

    private String bodyOf(HttpServletRequest request) {
        Object cached = request.getAttribute(BODY_ATTRIBUTE);
        return cached == null ? "" : String.valueOf(cached);
    }

    private String apiPath(HttpServletRequest request) {
        Object cached = request.getAttribute(API_PATH_ATTRIBUTE);
        return cached == null ? "" : String.valueOf(cached);
    }

    Map<String, String> pathParams(String pattern, String apiPath) {
        if (pattern == null || apiPath == null || pattern.indexOf('{') < 0) {
            return Collections.emptyMap();
        }
        Matcher placeholders = PLACEHOLDER.matcher(pattern);
        StringBuffer regex = new StringBuffer();
        regex.append('^');
        List<String> names = new ArrayList<String>();
        int last = 0;
        while (placeholders.find()) {
            regex.append(Pattern.quote(pattern.substring(last, placeholders.start())));
            regex.append("([^/]+)");
            names.add(placeholders.group(1));
            last = placeholders.end();
        }
        regex.append(Pattern.quote(pattern.substring(last)));
        regex.append('$');
        Matcher matched = Pattern.compile(regex.toString()).matcher(apiPath);
        if (!matched.matches()) {
            return Collections.emptyMap();
        }
        Map<String, String> values = new LinkedHashMap<String, String>();
        for (int i = 0; i < names.size(); i++) {
            values.put(names.get(i), matched.group(i + 1));
        }
        return values;
    }

    private boolean isFallback(ResponseDto rule) {
        return rule.getFallback() != null && rule.getFallback() == 1;
    }

    private int priorityOf(ResponseDto rule) {
        return rule.getPriority() == null ? 0 : rule.getPriority();
    }

    private String normalize(String value, String defaultValue) {
        return value == null || value.trim().isEmpty() ? defaultValue : value.trim().toLowerCase(Locale.ROOT);
    }
}
