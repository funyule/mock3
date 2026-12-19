package cn.zaink.mock3.application.controller;

import cn.zaink.mock3.application.auth.AuthService;
import cn.zaink.mock3.application.auth.ProjectAccess;
import cn.zaink.mock3.application.dto.ProjectMemberDto;
import cn.zaink.mock3.application.dto.UserAccountDto;
import cn.zaink.mock3.core.exception.BizException;
import cn.zaink.mock3.core.pojo.Result;
import cn.zaink.mock3.infrastructure.domain.MockProjectMember;
import cn.zaink.mock3.infrastructure.domain.MockUser;
import cn.zaink.mock3.infrastructure.mapper.MockProjectMemberMapper;
import cn.zaink.mock3.infrastructure.mapper.MockUserMapper;
import com.baomidou.mybatisplus.core.toolkit.IdWorker;
import com.baomidou.mybatisplus.core.toolkit.Wrappers;
import org.springframework.web.bind.annotation.*;

import java.util.List;
import java.util.stream.Collectors;

import static org.apache.commons.lang3.StringUtils.isBlank;

@RestController
@RequestMapping("/system")
public class ProjectMemberController {

    private final ProjectAccess projectAccess;
    private final MockProjectMemberMapper memberMapper;
    private final MockUserMapper userMapper;

    public ProjectMemberController(ProjectAccess projectAccess, MockProjectMemberMapper memberMapper, MockUserMapper userMapper) {
        this.projectAccess = projectAccess;
        this.memberMapper = memberMapper;
        this.userMapper = userMapper;
    }

    @GetMapping("/users")
    public Result<List<UserAccountDto>> users() {
        projectAccess.requireAdmin();
        List<UserAccountDto> users = userMapper.selectList(Wrappers.<MockUser>lambdaQuery().orderByAsc(MockUser::getUsername))
                .stream()
                .map(user -> UserAccountDto.builder()
                        .id(user.getId())
                        .username(user.getUsername())
                        .displayName(user.getDisplayName())
                        .role(user.getRole())
                        .build())
                .collect(Collectors.toList());
        return Result.ok(users);
    }

    @PostMapping("/users")
    public Result<UserAccountDto> createUser(@RequestBody UserAccountDto body) {
        projectAccess.requireAdmin();
        if (body == null || isBlank(body.getUsername()) || isBlank(body.getPassword())) {
            throw new BizException(400, "用户名和密码不能为空");
        }
        String username = body.getUsername().trim();
        if (username.length() > 64) {
            throw new BizException(400, "用户名不能超过 64 个字符");
        }
        MockUser existing = userMapper.selectOne(Wrappers.<MockUser>lambdaQuery().eq(MockUser::getUsername, username));
        if (existing != null) {
            throw new BizException(400, "用户名已存在");
        }
        MockUser user = MockUser.builder()
                .id(IdWorker.getId())
                .username(username)
                .passwordHash(AuthService.hash(username, body.getPassword()))
                .displayName(isBlank(body.getDisplayName()) ? username : body.getDisplayName().trim())
                .role(ProjectAccess.USER)
                .enabled(1)
                .build();
        userMapper.insert(user);
        return Result.ok(UserAccountDto.builder()
                .id(user.getId())
                .username(user.getUsername())
                .displayName(user.getDisplayName())
                .role(user.getRole())
                .build());
    }

    @GetMapping("/modules/{id}/members")
    public Result<List<ProjectMemberDto>> members(@PathVariable Long id) {
        projectAccess.requireAdmin();
        return Result.ok(listMembers(id));
    }

    @PostMapping("/modules/{id}/members")
    public Result<ProjectMemberDto> add(@PathVariable Long id, @RequestBody ProjectMemberDto body) {
        projectAccess.requireAdmin();
        String permission = normalizePermission(body == null ? null : body.getPermission());
        MockUser user = findUser(body);
        MockProjectMember existing = memberMapper.selectOne(Wrappers.<MockProjectMember>lambdaQuery()
                .eq(MockProjectMember::getModuleId, id)
                .eq(MockProjectMember::getUserId, user.getId()));
        if (existing != null) {
            existing.setPermission(permission);
            memberMapper.updateById(existing);
            return Result.ok(toDto(existing, user));
        }
        MockProjectMember member = MockProjectMember.builder()
                .id(IdWorker.getId())
                .moduleId(id)
                .userId(user.getId())
                .permission(permission)
                .build();
        memberMapper.insert(member);
        return Result.ok(toDto(member, user));
    }

    @PutMapping("/modules/{id}/members/{userId}")
    public Result<Boolean> update(@PathVariable Long id, @PathVariable Long userId, @RequestBody ProjectMemberDto body) {
        projectAccess.requireAdmin();
        MockProjectMember member = requireMember(id, userId);
        member.setPermission(normalizePermission(body == null ? null : body.getPermission()));
        memberMapper.updateById(member);
        return Result.ok(true);
    }

    @DeleteMapping("/modules/{id}/members/{userId}")
    public Result<Boolean> remove(@PathVariable Long id, @PathVariable Long userId) {
        projectAccess.requireAdmin();
        memberMapper.delete(Wrappers.<MockProjectMember>lambdaQuery()
                .eq(MockProjectMember::getModuleId, id)
                .eq(MockProjectMember::getUserId, userId));
        return Result.ok(true);
    }

    private List<ProjectMemberDto> listMembers(Long moduleId) {
        return memberMapper.selectList(Wrappers.<MockProjectMember>lambdaQuery().eq(MockProjectMember::getModuleId, moduleId))
                .stream()
                .map(member -> toDto(member, userMapper.selectById(member.getUserId())))
                .collect(Collectors.toList());
    }

    private MockUser findUser(ProjectMemberDto body) {
        if (body == null) {
            throw new BizException(400, "请选择用户");
        }
        MockUser user = null;
        if (body.getUserId() != null) {
            user = userMapper.selectById(body.getUserId());
        } else if (!isBlank(body.getUsername())) {
            user = userMapper.selectOne(Wrappers.<MockUser>lambdaQuery().eq(MockUser::getUsername, body.getUsername().trim()));
        }
        if (user == null) {
            throw new BizException(404, "用户不存在");
        }
        if (ProjectAccess.ADMIN.equals(user.getRole())) {
            throw new BizException(400, "管理员可以管理全部项目，不必加入成员");
        }
        return user;
    }

    private MockProjectMember requireMember(Long moduleId, Long userId) {
        MockProjectMember member = memberMapper.selectOne(Wrappers.<MockProjectMember>lambdaQuery()
                .eq(MockProjectMember::getModuleId, moduleId)
                .eq(MockProjectMember::getUserId, userId));
        if (member == null) {
            throw new BizException(404, "成员不存在");
        }
        return member;
    }

    private String normalizePermission(String permission) {
        if (ProjectAccess.VIEW.equals(permission) || ProjectAccess.EDIT.equals(permission)) {
            return permission;
        }
        throw new BizException(400, "成员权限只能是 view 或 edit");
    }

    private ProjectMemberDto toDto(MockProjectMember member, MockUser user) {
        return ProjectMemberDto.builder()
                .id(member.getId())
                .moduleId(member.getModuleId())
                .userId(member.getUserId())
                .username(user == null ? null : user.getUsername())
                .displayName(user == null ? null : user.getDisplayName())
                .permission(member.getPermission())
                .build();
    }
}
