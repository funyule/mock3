package cn.zaink.mock3.application.service.impl;

import cn.hutool.core.lang.Assert;
import cn.hutool.core.util.StrUtil;
import cn.zaink.mock3.application.auth.ProjectAccess;
import cn.zaink.mock3.application.consts.EnableFlag;
import cn.zaink.mock3.application.dto.ModuleDto;
import cn.zaink.mock3.application.dto.ModuleQry;
import cn.zaink.mock3.application.event.ModuleEvent;
import cn.zaink.mock3.application.service.ModuleService;
import cn.zaink.mock3.core.exception.BizException;
import cn.zaink.mock3.infrastructure.domain.MockModule;
import cn.zaink.mock3.infrastructure.service.MockModuleService;
import cn.zaink.mock3.infrastructure.service.MockResponseService;
import cn.zaink.mock3.infrastructure.service.MockUrlService;
import com.baomidou.mybatisplus.core.metadata.IPage;
import com.baomidou.mybatisplus.core.toolkit.IdWorker;
import com.baomidou.mybatisplus.core.toolkit.Wrappers;
import com.baomidou.mybatisplus.extension.plugins.pagination.Page;
import com.hankcs.hanlp.HanLP;
import lombok.extern.slf4j.Slf4j;
import org.apache.commons.text.WordUtils;
import org.springframework.context.ApplicationEventPublisher;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.util.Locale;
import java.util.regex.Pattern;

import static org.apache.commons.lang3.StringUtils.isBlank;
import static org.apache.commons.lang3.StringUtils.isNotBlank;

/**
 * Project (module) management.
 */
@Slf4j
@Service
public class ModuleServiceImpl implements ModuleService {

    private static final Pattern PREFIX = Pattern.compile("^[A-Za-z0-9][A-Za-z0-9_-]{0,63}$");

    private final MockModuleService mockModuleService;
    private final MockUrlService mockUrlService;
    private final MockResponseService mockResponseService;
    private final ProjectAccess projectAccess;

    private final ApplicationEventPublisher eventPublisher;

    public ModuleServiceImpl(MockModuleService mockModuleService, MockUrlService mockUrlService, MockResponseService mockResponseService, ProjectAccess projectAccess, ApplicationEventPublisher eventPublisher) {
        this.mockModuleService = mockModuleService;
        this.mockUrlService = mockUrlService;
        this.mockResponseService = mockResponseService;
        this.projectAccess = projectAccess;
        this.eventPublisher = eventPublisher;
    }

    @Transactional(rollbackFor = Throwable.class)
    @Override
    public Boolean delete(Long id) {
        projectAccess.requireEdit(id);
        MockModule mockModule = mockModuleService.getById(id);
        boolean removeById = mockModuleService.removeById(id);
        if (removeById) {
            eventPublisher.publishEvent(new ModuleEvent.Delete(mockModule));
        }
        return removeById;
    }

    @Transactional(rollbackFor = Throwable.class)
    @Override
    public Long create(ModuleDto req) {
        projectAccess.requireAdmin();
        if (isBlank(req.getName())) {
            throw new BizException(400, "项目名称不能为空");
        }
        String prefix = normalizePrefix(req.getUrlPrefix(), req.getName());
        assertPrefixAvailable(prefix, null);
        MockModule mockModule = MockModule.builder()
                .id(IdWorker.getId())
                .name(req.getName())
                .serviceName(req.getServiceName())
                .publishService(req.getPublishService() == null ? 0 : req.getPublishService())
                .urlPrefix(prefix)
                .enabled(EnableFlag.normalize(req.getEnabled(), EnableFlag.ENABLED))
                .description(req.getDescription())
                .build();
        if (isBlank(mockModule.getServiceName())) {
            String namePinyin = HanLP.convertToPinyinString(req.getName(), "_", false);
            String capitalizeFully = WordUtils.capitalizeFully(namePinyin, '_')
                    .replaceAll("_", "");
            mockModule.setServiceName(capitalizeFully);
        }
        boolean saved = mockModuleService.save(mockModule);
        Assert.isTrue(saved);
        eventPublisher.publishEvent(new ModuleEvent.Create(mockModule));
        return mockModule.getId();
    }

    @Transactional(rollbackFor = Throwable.class)
    @Override
    public Boolean update(Long id, ModuleDto module) {
        projectAccess.requireEdit(id);
        MockModule existing = mockModuleService.getById(id);
        if (existing == null) {
            throw new BizException(404, "项目不存在");
        }
        String prefix = existing.getUrlPrefix();
        if (isNotBlank(module.getUrlPrefix())) {
            prefix = normalizePrefix(module.getUrlPrefix(), module.getName());
            assertPrefixAvailable(prefix, id);
        }
        boolean update = mockModuleService.update(Wrappers.<MockModule>lambdaUpdate()
                .set(isNotBlank(module.getName()), MockModule::getName, module.getName())
                .set(isNotBlank(module.getServiceName()), MockModule::getServiceName, module.getServiceName())
                .set(null != module.getPublishService(), MockModule::getPublishService, module.getPublishService())
                .set(MockModule::getUrlPrefix, prefix)
                .set(null != module.getEnabled(), MockModule::getEnabled, EnableFlag.normalize(module.getEnabled(), EnableFlag.ENABLED))
                .set(null != module.getDescription(), MockModule::getDescription, module.getDescription())
                .eq(MockModule::getId, id));
        if (update) {
            MockModule mockModule = mockModuleService.getById(id);
            eventPublisher.publishEvent(new ModuleEvent.Update(mockModule));
        }
        return update;
    }

    @Override
    public ModuleDto detail(Long id) {
        projectAccess.requireView(id);
        return toDto(mockModuleService.getById(id));
    }

    @Override
    public IPage<ModuleDto> lists(ModuleQry qry) {
        java.util.List<Long> visible = projectAccess.visibleModuleIds();
        Page<MockModule> page = new Page<>(qry.getCurrent(), qry.getSize());
        if (visible != null && visible.isEmpty()) {
            return page.convert(this::toDto);
        }
        return mockModuleService.page(page, Wrappers.<MockModule>lambdaQuery()
                        .eq(null != qry.getId(), MockModule::getId, qry.getId())
                        .like(isNotBlank(qry.getName()), MockModule::getName, qry.getName())
                        .like(isNotBlank(qry.getServiceName()), MockModule::getServiceName, qry.getServiceName())
                        .eq(null != qry.getPublishService(), MockModule::getPublishService, qry.getPublishService())
                        .in(visible != null, MockModule::getId, visible))
                .convert(this::toDto);
    }

    private ModuleDto toDto(MockModule r) {
        if (r == null) {
            return null;
        }
        return ModuleDto.builder()
                .id(r.getId())
                .name(r.getName())
                .serviceName(r.getServiceName())
                .publishService(r.getPublishService())
                .urlPrefix(r.getUrlPrefix())
                .enabled(r.getEnabled())
                .description(r.getDescription())
                .permission(projectAccess.permissionOf(r.getId()))
                .canEdit(projectAccess.canEdit(r.getId()))
                .build();
    }

    private String normalizePrefix(String rawPrefix, String name) {
        String prefix = StrUtil.trim(rawPrefix);
        if (isBlank(prefix)) {
            prefix = slugFromName(name);
        }
        prefix = prefix.replaceAll("^/+", "").replaceAll("/+$", "");
        if (!PREFIX.matcher(prefix).matches()) {
            throw new BizException(400, "URL 前缀只能包含字母、数字、下划线和短横线");
        }
        return prefix;
    }

    private String slugFromName(String name) {
        String pinyin = HanLP.convertToPinyinString(name, "", false);
        String slug = pinyin.toLowerCase(Locale.ROOT).replaceAll("[^a-z0-9_-]", "");
        if (isBlank(slug)) {
            slug = "project";
        }
        if (!Character.isLetterOrDigit(slug.charAt(0))) {
            slug = "p" + slug;
        }
        return slug.length() > 64 ? slug.substring(0, 64) : slug;
    }

    private void assertPrefixAvailable(String prefix, Long excludeId) {
        long count = mockModuleService.count(Wrappers.<MockModule>lambdaQuery()
                .eq(MockModule::getUrlPrefix, prefix)
                .ne(excludeId != null, MockModule::getId, excludeId));
        if (count > 0) {
            throw new BizException(400, "URL 前缀已存在: {}", prefix);
        }
    }
}
