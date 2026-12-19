package cn.zaink.mock3.application.service.impl;

import cn.hutool.core.util.StrUtil;
import cn.zaink.mock3.application.consts.EnableFlag;
import cn.zaink.mock3.application.dto.MockUrlDto;
import cn.zaink.mock3.application.dto.ModuleDto;
import cn.zaink.mock3.application.dto.UrlQry;
import cn.zaink.mock3.application.event.UrlEvent;
import cn.zaink.mock3.application.service.UrlService;
import cn.zaink.mock3.core.exception.BizException;
import cn.zaink.mock3.infrastructure.domain.MockModule;
import cn.zaink.mock3.infrastructure.domain.MockResponse;
import cn.zaink.mock3.infrastructure.domain.MockResponseHeader;
import cn.zaink.mock3.infrastructure.domain.MockUrl;
import cn.zaink.mock3.infrastructure.domain.MockUrlLogic;
import cn.zaink.mock3.infrastructure.service.MockModuleService;
import cn.zaink.mock3.infrastructure.service.MockResponseHeaderService;
import cn.zaink.mock3.infrastructure.service.MockResponseService;
import cn.zaink.mock3.infrastructure.service.MockUrlLogicService;
import cn.zaink.mock3.infrastructure.service.MockUrlService;
import com.baomidou.mybatisplus.core.conditions.query.LambdaQueryWrapper;
import com.baomidou.mybatisplus.core.metadata.IPage;
import com.baomidou.mybatisplus.core.toolkit.IdWorker;
import com.baomidou.mybatisplus.core.toolkit.Wrappers;
import com.baomidou.mybatisplus.extension.plugins.pagination.Page;
import lombok.extern.slf4j.Slf4j;
import org.springframework.context.ApplicationEventPublisher;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.time.LocalDateTime;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Set;
import java.util.regex.Pattern;

import static org.apache.commons.lang3.StringUtils.isNotBlank;

/**
 * Mock API management, scoped to a project.
 */
@Slf4j
@Service
public class UrlServiceImpl implements UrlService {

    private final MockUrlService mockUrlService;
    private final MockUrlLogicService mockUrlLogicService;
    private final MockModuleService mockModuleService;
    private final MockResponseService mockResponseService;
    private final MockResponseHeaderService mockResponseHeaderService;
    private final ApplicationEventPublisher eventPublisher;

    public UrlServiceImpl(MockUrlService mockUrlService, MockUrlLogicService mockUrlLogicService,
                          MockModuleService mockModuleService, MockResponseService mockResponseService,
                          MockResponseHeaderService mockResponseHeaderService,
                          ApplicationEventPublisher eventPublisher) {
        this.mockUrlService = mockUrlService;
        this.mockUrlLogicService = mockUrlLogicService;
        this.mockModuleService = mockModuleService;
        this.mockResponseService = mockResponseService;
        this.mockResponseHeaderService = mockResponseHeaderService;
        this.eventPublisher = eventPublisher;
    }

    @Override
    public IPage<MockUrlDto> find(UrlQry req) {
        LambdaQueryWrapper<MockUrl> queryWrapper = Wrappers.<MockUrl>lambdaQuery()
                .like(StrUtil.isNotBlank(req.getName()), MockUrl::getName, req.getName())
                .like(StrUtil.isNotBlank(req.getDescription()), MockUrl::getDescription, req.getDescription())
                .eq(null != req.getResponseType(), MockUrl::getResponseType, req.getResponseType())
                .eq(null != req.getModuleId(), MockUrl::getModuleId, req.getModuleId())
                .like(isNotBlank(req.getUrl()), MockUrl::getUrl, req.getUrl())
                .orderByDesc(MockUrl::getCreateTime);
        Page<MockUrl> page = new Page<>(req.getCurrent(), req.getSize());
        return mockUrlService.page(page, queryWrapper)
                .convert(this::po2dto);
    }

    private MockUrlDto po2dto(MockUrl r) {
        if (null == r) {
            return null;
        }
        Long moduleId = r.getModuleId();
        MockModule mockModule = mockModuleService.getById(moduleId);
        ModuleDto moduleDto = null;
        if (mockModule != null) {
            moduleDto = ModuleDto.builder()
                    .id(moduleId).name(mockModule.getName())
                    .serviceName(mockModule.getServiceName())
                    .publishService(mockModule.getPublishService())
                    .urlPrefix(mockModule.getUrlPrefix())
                    .enabled(mockModule.getEnabled())
                    .description(mockModule.getDescription())
                    .build();
        }
        return MockUrlDto.builder()
                .id(r.getId()).name(r.getName()).moduleId(moduleId)
                .url(r.getUrl()).description(r.getDescription())
                .responseType(r.getResponseType())
                .enabled(r.getEnabled())
                .httpMethod(methodsOf(r.getId()))
                .createBy(r.getCreateBy()).createTime(r.getCreateTime())
                .module(moduleDto)
                .build();
    }

    private String methodsOf(Long urlId) {
        List<MockResponse> responses = mockResponseService.list(Wrappers.<MockResponse>lambdaQuery()
                .eq(MockResponse::getUrlId, urlId)
                .orderByAsc(MockResponse::getId));
        Set<String> methods = new LinkedHashSet<String>();
        for (MockResponse response : responses) {
            if (response.getHttpMethod() != null && !response.getHttpMethod().trim().isEmpty()) {
                methods.add(response.getHttpMethod().trim().toUpperCase());
            }
        }
        List<String> ordered = new ArrayList<String>();
        for (String method : Arrays.asList("GET", "POST", "PUT", "PATCH", "DELETE")) {
            if (methods.remove(method)) {
                ordered.add(method);
            }
        }
        ordered.addAll(methods);
        return ordered.isEmpty() ? null : String.join(", ", ordered);
    }

    @Transactional(rollbackFor = Throwable.class)
    @Override
    public Long create(MockUrlDto req) {
        requireModule(req.getModuleId());
        String formatUrlStr = formatUrlStr(req.getUrl());
        assertPathAvailable(req.getModuleId(), formatUrlStr, null);
        MockUrlLogic logUrl = createLogUrl(formatUrlStr);
        MockUrl mockUrl = MockUrl.builder()
                .id(IdWorker.getId()).moduleId(req.getModuleId())
                .name(req.getName()).url(formatUrlStr)
                .responseType(req.getResponseType() == null ? 1 : req.getResponseType())
                .enabled(EnableFlag.normalize(req.getEnabled(), EnableFlag.ENABLED))
                .logic(null != logUrl ? logUrl.getId() : null)
                .description(req.getDescription())
                .createTime(LocalDateTime.now())
                .build();
        mockUrlService.save(mockUrl);
        eventPublisher.publishEvent(new UrlEvent.Create(mockUrl));
        return mockUrl.getId();
    }

    private String formatUrlStr(String url) {
        if (StrUtil.isBlank(url)) {
            throw new BizException(400, "路径不能为空");
        }
        if (!url.startsWith(StrUtil.SLASH)) {
            url = StrUtil.SLASH.concat(url);
        }
        while (url.endsWith(StrUtil.SLASH) && url.length() > 1) {
            url = url.substring(0, url.length() - 1);
        }
        return url;
    }

    private static final Pattern PLACEHOLD = Pattern.compile("\\/\\{([^{}]+)\\}");

    private MockUrlLogic createLogUrl(String url) {
        boolean findPlaceHolder = PLACEHOLD.matcher(url).find();
        log.debug("findPlaceHolder {}", findPlaceHolder);
        if (findPlaceHolder) {
            String regexStr = url
                    .replaceFirst("/", "\\\\/")
                    .replaceAll("\\.", "\\\\.")
                    .replaceAll("\\/\\{([^{}]+)\\}", "\\\\\\/([^/]+)");
            MockUrlLogic urlLogic = MockUrlLogic.builder()
                    .id(IdWorker.getId())
                    .subUrl(regexStr)
                    .build();
            mockUrlLogicService.save(urlLogic);
            return urlLogic;
        }
        return null;
    }

    @Override
    public MockUrlDto detail(Long id) {
        MockUrl mockUrl = mockUrlService.getById(id);
        return po2dto(mockUrl);
    }

    @Transactional(rollbackFor = Throwable.class)
    @Override
    public Boolean delete(Long id) {
        MockUrl mockUrl = mockUrlService.getById(id);
        boolean removeById = mockUrlService.removeById(id);
        if (removeById) {
            eventPublisher.publishEvent(new UrlEvent.Delete(mockUrl));
        }
        return removeById;
    }

    @Transactional(rollbackFor = Throwable.class)
    @Override
    public Boolean update(MockUrlDto req) {
        MockUrl existing = mockUrlService.getById(req.getId());
        if (existing == null) {
            throw new BizException(404, "接口不存在");
        }
        Long moduleId = req.getModuleId() == null ? existing.getModuleId() : req.getModuleId();
        requireModule(moduleId);
        String nextUrl = existing.getUrl();
        Long nextLogic = existing.getLogic();
        if (isNotBlank(req.getUrl())) {
            nextUrl = formatUrlStr(req.getUrl());
            assertPathAvailable(moduleId, nextUrl, existing.getId());
            if (!nextUrl.equals(existing.getUrl())) {
                if (existing.getLogic() != null) {
                    mockUrlLogicService.removeById(existing.getLogic());
                }
                MockUrlLogic logic = createLogUrl(nextUrl);
                nextLogic = logic == null ? null : logic.getId();
            }
        }
        boolean updated = mockUrlService.update(Wrappers.<MockUrl>lambdaUpdate()
                .set(isNotBlank(req.getName()), MockUrl::getName, req.getName())
                .set(MockUrl::getUrl, nextUrl)
                .set(MockUrl::getLogic, nextLogic)
                .set(null != req.getDescription(), MockUrl::getDescription, req.getDescription())
                .set(MockUrl::getModuleId, moduleId)
                .set(null != req.getResponseType(), MockUrl::getResponseType, req.getResponseType())
                .set(null != req.getEnabled(), MockUrl::getEnabled, EnableFlag.normalize(req.getEnabled(), EnableFlag.ENABLED))
                .eq(MockUrl::getId, req.getId()));
        if (updated) {
            MockUrl mockUrl = mockUrlService.getById(req.getId());
            eventPublisher.publishEvent(new UrlEvent.Update(mockUrl));
        }
        return updated;
    }

    @Transactional(rollbackFor = Throwable.class)
    @Override
    public Boolean setEnabled(Long id, Integer enabled) {
        MockUrl existing = mockUrlService.getById(id);
        if (existing == null) {
            throw new BizException(404, "接口不存在");
        }
        return mockUrlService.update(Wrappers.<MockUrl>lambdaUpdate()
                .set(MockUrl::getEnabled, EnableFlag.normalize(enabled, EnableFlag.DISABLED))
                .eq(MockUrl::getId, id));
    }

    @Transactional(rollbackFor = Throwable.class)
    @Override
    public Long copy(Long id) {
        MockUrl source = mockUrlService.getById(id);
        if (source == null) {
            throw new BizException(404, "接口不存在");
        }
        String copiedPath = uniqueCopyPath(source.getModuleId(), source.getUrl());
        MockUrlLogic logic = createLogUrl(copiedPath);
        MockUrl copied = MockUrl.builder()
                .id(IdWorker.getId())
                .moduleId(source.getModuleId())
                .name(source.getName() + " copy")
                .url(copiedPath)
                .description(source.getDescription())
                .responseType(source.getResponseType())
                .enabled(source.getEnabled())
                .logic(logic == null ? null : logic.getId())
                .createTime(LocalDateTime.now())
                .build();
        mockUrlService.save(copied);

        List<MockResponse> responses = mockResponseService.list(Wrappers.<MockResponse>lambdaQuery()
                .eq(MockResponse::getUrlId, source.getId()));
        for (MockResponse response : responses) {
            Long newResponseId = IdWorker.getId();
            MockResponse copiedResponse = MockResponse.builder()
                    .id(newResponseId)
                    .name(response.getName())
                    .urlId(copied.getId())
                    .content(response.getContent())
                    .httpStatus(response.getHttpStatus())
                    .enable(response.getEnable())
                    .description(response.getDescription())
                    .httpMethod(response.getHttpMethod())
                    .priority(response.getPriority() == null ? 0 : response.getPriority())
                    .fallback(response.getFallback() == null ? 0 : response.getFallback())
                    .matchRules(response.getMatchRules())
                    .remark(response.getRemark())
                    .createTime(LocalDateTime.now())
                    .build();
            mockResponseService.save(copiedResponse);
            List<MockResponseHeader> headers = mockResponseHeaderService.list(Wrappers.<MockResponseHeader>lambdaQuery()
                    .eq(MockResponseHeader::getMockResponseId, response.getId()));
            for (MockResponseHeader header : headers) {
                mockResponseHeaderService.save(MockResponseHeader.builder()
                        .id(IdWorker.getId())
                        .mockResponseId(newResponseId)
                        .name(header.getName())
                        .value(header.getValue())
                        .createTime(LocalDateTime.now())
                        .build());
            }
        }
        return copied.getId();
    }

    private void requireModule(Long moduleId) {
        if (moduleId == null || mockModuleService.getById(moduleId) == null) {
            throw new BizException(400, "项目不存在");
        }
    }

    private void assertPathAvailable(Long moduleId, String url, Long excludeId) {
        long count = mockUrlService.count(Wrappers.<MockUrl>lambdaQuery()
                .eq(MockUrl::getModuleId, moduleId)
                .eq(MockUrl::getUrl, url)
                .ne(excludeId != null, MockUrl::getId, excludeId));
        if (count > 0) {
            throw new BizException(400, "该项目下路径已存在: {}", url);
        }
    }

    private String uniqueCopyPath(Long moduleId, String url) {
        String base = "/".equals(url) ? "/copy" : url + "-copy";
        String candidate = base;
        int i = 2;
        while (mockUrlService.count(Wrappers.<MockUrl>lambdaQuery()
                .eq(MockUrl::getModuleId, moduleId)
                .eq(MockUrl::getUrl, candidate)) > 0) {
            candidate = base + "-" + i;
            i++;
        }
        return candidate;
    }
}
