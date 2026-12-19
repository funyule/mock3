package cn.zaink.mock3.core.handler.impl;

import cn.zaink.mock3.core.handler.AbstractUrlHandler;
import cn.zaink.mock3.infrastructure.domain.MockUrl;
import cn.zaink.mock3.infrastructure.service.MockUrlService;
import com.baomidou.mybatisplus.core.toolkit.Wrappers;
import lombok.extern.slf4j.Slf4j;
import org.springframework.core.Ordered;
import org.springframework.stereotype.Component;

/**
 * Path-parameter match, scoped to one project.
 */
@Slf4j
@Component
public class PathUrlHandler extends AbstractUrlHandler {
    private final MockUrlService mockUrlService;

    public PathUrlHandler(MockUrlService mockUrlService) {
        this.mockUrlService = mockUrlService;
    }

    @Override
    public MockUrl doGetByUri(Long moduleId, String uri) {
        return mockUrlService.getOne(Wrappers.<MockUrl>lambdaQuery()
                .eq(MockUrl::getModuleId, moduleId)
                .isNotNull(MockUrl::getLogic)
                .apply("EXISTS (SELECT 1 FROM mock_url_logic l WHERE l.id = logic AND {0} REGEXP l.sub_url)", uri)
                .last("LIMIT 1"), false);
    }

    @Override
    public int getOrder() {
        return Ordered.HIGHEST_PRECEDENCE / 2;
    }
}
