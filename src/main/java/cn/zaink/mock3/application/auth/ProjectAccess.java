package cn.zaink.mock3.application.auth;

import cn.zaink.mock3.core.exception.BizException;
import cn.zaink.mock3.infrastructure.domain.MockProjectMember;
import cn.zaink.mock3.infrastructure.domain.MockUrl;
import cn.zaink.mock3.infrastructure.domain.MockUser;
import cn.zaink.mock3.infrastructure.mapper.MockProjectMemberMapper;
import cn.zaink.mock3.infrastructure.service.MockUrlService;
import com.baomidou.mybatisplus.core.toolkit.Wrappers;
import org.springframework.stereotype.Service;

import java.util.Collections;
import java.util.List;
import java.util.stream.Collectors;

@Service
public class ProjectAccess {

    public static final String ADMIN = "admin";
    public static final String USER = "user";
    public static final String VIEW = "view";
    public static final String EDIT = "edit";

    private final MockProjectMemberMapper memberMapper;
    private final MockUrlService mockUrlService;

    public ProjectAccess(MockProjectMemberMapper memberMapper, MockUrlService mockUrlService) {
        this.memberMapper = memberMapper;
        this.mockUrlService = mockUrlService;
    }

    public MockUser requireUser() {
        MockUser user = AuthContext.get();
        if (user == null) {
            throw new BizException(401, "请先登录");
        }
        return user;
    }

    public boolean isAdmin() {
        MockUser user = requireUser();
        return ADMIN.equals(user.getRole());
    }

    public void requireAdmin() {
        if (!isAdmin()) {
            throw new BizException(403, "只有管理员可以执行该操作");
        }
    }

    public List<Long> visibleModuleIds() {
        if (isAdmin()) {
            return null;
        }
        List<MockProjectMember> members = memberMapper.selectList(Wrappers.<MockProjectMember>lambdaQuery()
                .eq(MockProjectMember::getUserId, requireUser().getId()));
        if (members.isEmpty()) {
            return Collections.emptyList();
        }
        return members.stream().map(MockProjectMember::getModuleId).collect(Collectors.toList());
    }

    public String permissionOf(Long moduleId) {
        if (moduleId == null) {
            return null;
        }
        if (isAdmin()) {
            return EDIT;
        }
        MockProjectMember member = memberMapper.selectOne(Wrappers.<MockProjectMember>lambdaQuery()
                .eq(MockProjectMember::getModuleId, moduleId)
                .eq(MockProjectMember::getUserId, requireUser().getId()));
        return member == null ? null : member.getPermission();
    }

    public boolean canEdit(Long moduleId) {
        return EDIT.equals(permissionOf(moduleId));
    }

    public void requireView(Long moduleId) {
        if (permissionOf(moduleId) == null) {
            throw new BizException(403, "没有该项目的访问权限");
        }
    }

    public void requireEdit(Long moduleId) {
        if (!canEdit(moduleId)) {
            throw new BizException(403, "当前权限只能查看，不能修改");
        }
    }

    public void requireViewUrl(Long urlId) {
        requireView(moduleIdOfUrl(urlId));
    }

    public void requireEditUrl(Long urlId) {
        requireEdit(moduleIdOfUrl(urlId));
    }

    public Long moduleIdOfUrl(Long urlId) {
        MockUrl url = mockUrlService.getById(urlId);
        if (url == null) {
            throw new BizException(404, "接口不存在");
        }
        return url.getModuleId();
    }
}
