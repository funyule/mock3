package cn.zaink.mock3.core.handler;

import cn.hutool.core.lang.Assert;
import cn.zaink.mock3.application.consts.ResponseType;
import cn.zaink.mock3.application.dto.ResponseDto;
import cn.zaink.mock3.application.dto.ResponseQry;
import cn.zaink.mock3.application.service.ResponseService;
import cn.zaink.mock3.core.exception.BizException;
import cn.zaink.mock3.core.match.RequestMatcher;
import cn.zaink.mock3.core.mockjs.MockJsRenderer;
import cn.zaink.mock3.infrastructure.domain.MockUrl;
import com.baomidou.mybatisplus.core.metadata.IPage;
import lombok.extern.slf4j.Slf4j;
import org.springframework.stereotype.Component;

import javax.servlet.http.HttpServletRequest;

/**
 * @author zaink
 **/
@Slf4j
@Component
public class ResfulMockResponseStrategy implements MockResponseStrategy {
    private final ResponseService responseService;
    private final MockJsRenderer mockJsRenderer;
    private final RequestMatcher requestMatcher;

    public ResfulMockResponseStrategy(ResponseService responseService, MockJsRenderer mockJsRenderer, RequestMatcher requestMatcher) {
        this.responseService = responseService;
        this.mockJsRenderer = mockJsRenderer;
        this.requestMatcher = requestMatcher;
    }

    @Override
    public ResponseDto doMockResponse(MockUrl url, HttpServletRequest request) {
        IPage<ResponseDto> page = responseService.find(ResponseQry.builder()
                .urlId(url.getId()).enable(true)
                .current(1L).size(Long.MAX_VALUE)
                .build());
        Assert.notEmpty(page.getRecords(), () -> new BizException(404, "系统存在该路径，但是还没有启用一个返回体"));
        ResponseDto mockResponse = requestMatcher.select(page.getRecords(), url, request);
        mockResponse.setContent(mockJsRenderer.render(mockResponse.getContent()));
        return mockResponse;
    }

    @Override
    public ResponseType type() {
        return ResponseType.RESTFUL;
    }
}
