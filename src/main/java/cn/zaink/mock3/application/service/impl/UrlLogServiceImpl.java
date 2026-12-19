package cn.zaink.mock3.application.service.impl;

import cn.zaink.mock3.application.auth.ProjectAccess;
import cn.zaink.mock3.application.dto.LogDto;
import cn.zaink.mock3.application.service.UrlLogService;
import cn.zaink.mock3.core.exception.BizException;
import cn.zaink.mock3.infrastructure.domain.MockLog;
import cn.zaink.mock3.infrastructure.domain.MockModule;
import cn.zaink.mock3.infrastructure.service.MockLogService;
import cn.zaink.mock3.infrastructure.service.MockModuleService;
import com.baomidou.mybatisplus.core.conditions.query.LambdaQueryWrapper;
import com.baomidou.mybatisplus.core.metadata.IPage;
import com.baomidou.mybatisplus.core.toolkit.Wrappers;
import com.baomidou.mybatisplus.extension.plugins.pagination.Page;

import java.util.List;
import lombok.extern.slf4j.Slf4j;
import org.springframework.stereotype.Service;

/**
 * @author zaink
 **/
@Slf4j
@Service
public class UrlLogServiceImpl implements UrlLogService {

    private final MockLogService mockLogService;
    private final MockModuleService mockModuleService;
    private final ProjectAccess projectAccess;

    public UrlLogServiceImpl(MockLogService mockLogService, MockModuleService mockModuleService, ProjectAccess projectAccess) {
        this.mockLogService = mockLogService;
        this.mockModuleService = mockModuleService;
        this.projectAccess = projectAccess;
    }

    @Override
    public IPage<LogDto.Response> find(LogDto.Request urlQry) {
        Page<MockLog> page = new Page<>(urlQry.getCurrent(), urlQry.getSize());
        LambdaQueryWrapper<MockLog> query = Wrappers.<MockLog>lambdaQuery().orderByDesc(MockLog::getCreateTime);
        List<Long> visible = projectAccess.visibleModuleIds();
        if (visible != null) {
            if (visible.isEmpty()) {
                page.setRecords(java.util.Collections.<MockLog>emptyList());
                page.setTotal(0);
                return page.convert(l -> null);
            }
            List<MockModule> modules = mockModuleService.listByIds(visible);
            query.and(wrapper -> {
                boolean first = true;
                for (MockModule module : modules) {
                    String mockPath = "/mock/" + module.getUrlPrefix();
                    String fakePath = "/fake/" + module.getUrlPrefix();
                    if (!first) {
                        wrapper.or();
                    }
                    wrapper.eq(MockLog::getRequestUrl, mockPath)
                            .or().likeRight(MockLog::getRequestUrl, mockPath + "/")
                            .or().likeRight(MockLog::getRequestUrl, mockPath + "?")
                            .or().eq(MockLog::getRequestUrl, fakePath)
                            .or().likeRight(MockLog::getRequestUrl, fakePath + "/")
                            .or().likeRight(MockLog::getRequestUrl, fakePath + "?");
                    first = false;
                }
            });
        }
        return mockLogService.page(page, query)
                .convert(l -> LogDto.Response.builder()
                        .id(l.getId())
                        .requestMethod(l.getRequestMethod()).requestUrl(l.getRequestUrl())
                        .requestIp(l.getRequestIp())
                        .matchedRule(l.getMatchedRule())
                        .durationMs(l.getDurationMs())
                        .responseStatus(l.getResponseStatus())
                        .responseHeader(l.getResponseHeader())
                        .responseBody(l.getResponseBody())
                        .createTime(l.getCreateTime()).remark(l.getRemark())
                        .build());
    }

    @Override
    public Boolean clear() {
        if (!projectAccess.isAdmin()) {
            throw new BizException(403, "只有管理员可以清空请求记录");
        }
        return mockLogService.remove(Wrappers.lambdaQuery());
    }
}
