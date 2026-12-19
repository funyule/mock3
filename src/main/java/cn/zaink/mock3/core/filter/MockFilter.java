package cn.zaink.mock3.core.filter;

import cn.hutool.core.exceptions.ExceptionUtil;
import cn.hutool.core.util.StrUtil;
import cn.hutool.extra.servlet.ServletUtil;
import cn.hutool.http.ContentType;
import cn.zaink.mock3.application.consts.EnableFlag;
import cn.zaink.mock3.application.consts.ResponseType;
import cn.zaink.mock3.application.dto.HttpHeadersDto;
import cn.zaink.mock3.application.dto.ResponseDto;
import cn.zaink.mock3.core.event.MockUseEvent;
import cn.zaink.mock3.core.exception.BizException;
import cn.zaink.mock3.core.handler.MockResponseStrategyFactory;
import cn.zaink.mock3.core.handler.UrlHandlerChain;
import cn.zaink.mock3.core.pojo.Result;
import cn.zaink.mock3.infrastructure.domain.MockLog;
import cn.zaink.mock3.infrastructure.domain.MockModule;
import cn.zaink.mock3.infrastructure.domain.MockUrl;
import cn.zaink.mock3.infrastructure.service.MockModuleService;
import com.baomidou.mybatisplus.core.toolkit.IdWorker;
import com.baomidou.mybatisplus.core.toolkit.Wrappers;
import com.fasterxml.jackson.databind.ObjectMapper;
import lombok.extern.slf4j.Slf4j;
import org.apache.commons.collections4.CollectionUtils;
import org.apache.commons.io.IOUtils;
import org.springframework.context.ApplicationEventPublisher;
import org.springframework.core.Ordered;
import org.springframework.core.annotation.Order;
import org.springframework.http.HttpHeaders;
import org.springframework.stereotype.Component;

import javax.servlet.Filter;
import javax.servlet.FilterChain;
import javax.servlet.FilterConfig;
import javax.servlet.ServletException;
import javax.servlet.ServletRequest;
import javax.servlet.ServletResponse;
import javax.servlet.http.HttpServletRequest;
import javax.servlet.http.HttpServletResponse;
import java.io.IOException;
import java.nio.charset.Charset;
import java.time.LocalDateTime;

import static org.apache.commons.lang3.StringUtils.isBlank;

/**
 * Serves mock responses under /mock/{projectPrefix}/... .
 * /fake/{projectPrefix}/... remains as a compatible entry.
 */
@Slf4j
@Order(Ordered.HIGHEST_PRECEDENCE)
@Component
public class MockFilter implements Filter {

    private final ObjectMapper objectMapper;
    private final ApplicationEventPublisher eventPublisher;
    private final MockModuleService mockModuleService;

    public MockFilter(ObjectMapper objectMapper, ApplicationEventPublisher eventPublisher, MockModuleService mockModuleService) {
        this.objectMapper = objectMapper;
        this.eventPublisher = eventPublisher;
        this.mockModuleService = mockModuleService;
    }

    @Override
    public void init(FilterConfig filterConfig) {
        log.debug("MockFilter started");
    }

    @Override
    public void doFilter(ServletRequest servletRequest, ServletResponse servletResponse, FilterChain chain) throws IOException, ServletException {
        HttpServletRequest request = (HttpServletRequest) servletRequest;
        HttpServletResponse response = (HttpServletResponse) servletResponse;
        String requestUri = request.getRequestURI();
        if (!isMockEntry(requestUri)) {
            chain.doFilter(servletRequest, servletResponse);
            return;
        }

        ServletUtil.setHeader(response, HttpHeaders.ACCESS_CONTROL_ALLOW_ORIGIN, "*");
        response.setCharacterEncoding("UTF-8");

        long started = System.nanoTime();
        String matchedRule = null;
        String hitUrl = null;
        String remark = null;
        String responseHeader = null;
        String responseBody = null;
        try {
            CachedBodyRequest cachedRequest = new CachedBodyRequest(request);
            request = cachedRequest;
            ProjectPath projectPath = splitProjectPath(requestUri);
            cachedRequest.setAttribute(cn.zaink.mock3.core.match.RequestMatcher.BODY_ATTRIBUTE, cachedRequest.bodyText());
            cachedRequest.setAttribute(cn.zaink.mock3.core.match.RequestMatcher.API_PATH_ATTRIBUTE, projectPath.apiPath);
            MockModule module = mockModuleService.getOne(Wrappers.<MockModule>lambdaQuery()
                    .eq(MockModule::getUrlPrefix, projectPath.prefix), false);
            if (module == null) {
                throw new BizException(404, "找不到项目前缀 {}", projectPath.prefix);
            }
            if (!EnableFlag.isEnabled(module.getEnabled())) {
                throw new BizException(403, "项目已停用");
            }

            MockUrl mockUrl = UrlHandlerChain.getByUri(module.getId(), projectPath.apiPath);
            if (mockUrl == null) {
                throw new BizException(404, "找不到路径 {}", projectPath.apiPath);
            }
            hitUrl = mockUrl.getUrl();
            if (!EnableFlag.isEnabled(mockUrl.getEnabled())) {
                throw new BizException(403, "接口已停用");
            }

            ResponseType responseType = ResponseType.byCode(mockUrl.getResponseType());
            ResponseDto mockResponse = MockResponseStrategyFactory.get(responseType).doMockResponse(mockUrl, request);
            matchedRule = mockResponse.getName();
            String contentType = response.getContentType();
            if (isBlank(contentType)) {
                contentType = ContentType.JSON.getValue();
            }
            if (CollectionUtils.isNotEmpty(mockResponse.getCustomHeader())) {
                for (HttpHeadersDto customHeader : mockResponse.getCustomHeader()) {
                    response.addHeader(customHeader.getName(), customHeader.getValue());
                }
            }
            response.setStatus(mockResponse.getHttpStatus().value());
            if (matchedRule != null) {
                response.setHeader("X-Mock-Matched-Rule", encodeRuleName(matchedRule));
            }
            ServletUtil.write(response, mockResponse.getContent(), contentType);
            responseHeader = objectMapper.writerWithDefaultPrettyPrinter().writeValueAsString(mockResponse.getCustomHeader());
            responseBody = objectMapper.writerWithDefaultPrettyPrinter().writeValueAsString(mockResponse.getContent());
        } catch (BizException e) {
            remark = e.getMessage();
            writeError(response, e.getCode(), e.getMessage());
        } catch (RuntimeException e) {
            if (log.isErrorEnabled()) {
                log.error("系统错误", e);
            }
            remark = ExceptionUtil.getRootCauseMessage(e);
            writeError(response, 500, remark);
        } finally {
            recordLog(request, response, started, hitUrl, matchedRule, remark, responseHeader, responseBody);
        }
    }

    private void recordLog(HttpServletRequest request, HttpServletResponse response, long started,
                           String hitUrl, String matchedRule, String remark,
                           String responseHeader, String responseBody) {
        try {
            int durationMs = (int) Math.max(0L, (System.nanoTime() - started) / 1_000_000L);
            eventPublisher.publishEvent(new MockUseEvent(MockLog.builder()
                    .id(IdWorker.getId()).createTime(LocalDateTime.now())
                    .requestUrl(requestPath(request))
                    .requestMethod(request.getMethod())
                    .requestIp(ServletUtil.getClientIP(request))
                    .hitUrl(hitUrl)
                    .matchedRule(matchedRule)
                    .durationMs(durationMs)
                    .responseStatus(response.getStatus())
                    .responseHeader(responseHeader)
                    .responseBody(responseBody)
                    .remark(remark)
                    .build()));
        } catch (RuntimeException e) {
            log.warn("写入 Mock 请求日志失败", e);
        }
    }

    private String encodeRuleName(String ruleName) {
        try {
            return java.net.URLEncoder.encode(ruleName, "UTF-8");
        } catch (java.io.UnsupportedEncodingException e) {
            return ruleName;
        }
    }

    private String requestPath(HttpServletRequest request) {
        String path = request.getRequestURI();
        String query = request.getQueryString();
        if (query == null || query.isEmpty()) {
            return path;
        }
        return path + "?" + query;
    }

    private boolean isMockEntry(String uri) {
        return uri.equals("/mock") || uri.startsWith("/mock/") || uri.equals("/fake") || uri.startsWith("/fake/");
    }

    private ProjectPath splitProjectPath(String requestUri) {
        String rest;
        if (requestUri.startsWith("/mock/")) {
            rest = requestUri.substring("/mock/".length());
        } else if (requestUri.startsWith("/fake/")) {
            rest = requestUri.substring("/fake/".length());
        } else {
            throw new BizException(404, "Mock 入口需要项目前缀");
        }
        if (StrUtil.isBlank(rest)) {
            throw new BizException(404, "Mock 入口需要项目前缀");
        }
        int slash = rest.indexOf('/');
        String prefix = slash < 0 ? rest : rest.substring(0, slash);
        String apiPath = slash < 0 ? "/" : rest.substring(slash);
        if (StrUtil.isBlank(apiPath)) {
            apiPath = "/";
        }
        while (apiPath.endsWith("/") && apiPath.length() > 1) {
            apiPath = apiPath.substring(0, apiPath.length() - 1);
        }
        return new ProjectPath(prefix, apiPath);
    }

    private void writeError(HttpServletResponse response, int code, String message) throws IOException {
        int status = code >= 400 && code <= 599 ? code : 500;
        response.setStatus(status);
        String value = objectMapper.writeValueAsString(Result.fail(code, message));
        ServletUtil.write(response, IOUtils.toInputStream(value, Charset.defaultCharset()), ContentType.JSON.getValue());
    }

    private static final class ProjectPath {
        private final String prefix;
        private final String apiPath;

        private ProjectPath(String prefix, String apiPath) {
            this.prefix = prefix;
            this.apiPath = apiPath;
        }
    }
}
