package cn.zaink.mock3.application.auth;

import cn.zaink.mock3.infrastructure.domain.MockModule;
import cn.zaink.mock3.infrastructure.domain.MockProjectMember;
import cn.zaink.mock3.infrastructure.domain.MockUser;
import cn.zaink.mock3.infrastructure.mapper.MockProjectMemberMapper;
import cn.zaink.mock3.infrastructure.mapper.MockUserMapper;
import cn.zaink.mock3.infrastructure.service.MockModuleService;
import com.baomidou.mybatisplus.core.toolkit.IdWorker;
import com.baomidou.mybatisplus.core.toolkit.Wrappers;
import lombok.extern.slf4j.Slf4j;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.boot.ApplicationArguments;
import org.springframework.boot.ApplicationRunner;
import org.springframework.core.annotation.Order;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.stereotype.Component;

/**
 * Creates local demo users when the user table is empty.
 * Passwords come from environment variables and are not logged.
 */
@Slf4j
@Component
@Order(20)
public class AuthDataSeeder implements ApplicationRunner {

    private final JdbcTemplate jdbcTemplate;
    private final MockUserMapper userMapper;
    private final MockProjectMemberMapper memberMapper;
    private final MockModuleService mockModuleService;
    private final String adminPassword;
    private final String editorPassword;
    private final String viewerPassword;

    public AuthDataSeeder(JdbcTemplate jdbcTemplate, MockUserMapper userMapper, MockProjectMemberMapper memberMapper,
                          MockModuleService mockModuleService,
                          @Value("${MOCK_ADMIN_PASSWORD:mock3-admin}") String adminPassword,
                          @Value("${MOCK_EDITOR_PASSWORD:mock3-editor}") String editorPassword,
                          @Value("${MOCK_VIEWER_PASSWORD:mock3-viewer}") String viewerPassword) {
        this.jdbcTemplate = jdbcTemplate;
        this.userMapper = userMapper;
        this.memberMapper = memberMapper;
        this.mockModuleService = mockModuleService;
        this.adminPassword = adminPassword;
        this.editorPassword = editorPassword;
        this.viewerPassword = viewerPassword;
    }

    @Override
    public void run(ApplicationArguments args) {
        ensureTables();
        ensureUser("admin", "管理员", ProjectAccess.ADMIN, adminPassword);
        MockUser editor = ensureUser("editor", "编辑成员", ProjectAccess.USER, editorPassword);
        MockUser viewer = ensureUser("viewer", "查看成员", ProjectAccess.USER, viewerPassword);
        MockModule orders = mockModuleService.getOne(Wrappers.<MockModule>lambdaQuery().eq(MockModule::getUrlPrefix, "orders"));
        if (orders != null) {
            ensureMember(orders.getId(), editor.getId(), ProjectAccess.EDIT);
            ensureMember(orders.getId(), viewer.getId(), ProjectAccess.VIEW);
        }
        log.info("Local demo users are ready: admin, editor, viewer");
    }

    private void ensureTables() {
        jdbcTemplate.execute("CREATE TABLE IF NOT EXISTS mock_user ("
                + "id BIGINT NOT NULL, username VARCHAR(64) NOT NULL, password_hash VARCHAR(128) NOT NULL, "
                + "display_name VARCHAR(128) DEFAULT NULL, role VARCHAR(16) NOT NULL, enabled INT NOT NULL DEFAULT 1, "
                + "PRIMARY KEY (id), UNIQUE KEY uk_mock_user_username (username)) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4");
        jdbcTemplate.execute("CREATE TABLE IF NOT EXISTS mock_project_member ("
                + "id BIGINT NOT NULL, module_id BIGINT NOT NULL, user_id BIGINT NOT NULL, permission VARCHAR(16) NOT NULL, "
                + "PRIMARY KEY (id), UNIQUE KEY uk_mock_project_member (module_id, user_id), "
                + "KEY idx_mock_project_member_user (user_id)) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4");
    }

    private MockUser ensureUser(String username, String displayName, String role, String password) {
        MockUser existing = userMapper.selectOne(Wrappers.<MockUser>lambdaQuery().eq(MockUser::getUsername, username));
        if (existing != null) {
            return existing;
        }
        MockUser user = MockUser.builder()
                .id(IdWorker.getId())
                .username(username)
                .passwordHash(AuthService.hash(username, password))
                .displayName(displayName)
                .role(role)
                .enabled(1)
                .build();
        userMapper.insert(user);
        return user;
    }

    private void ensureMember(Long moduleId, Long userId, String permission) {
        Long count = memberMapper.selectCount(Wrappers.<MockProjectMember>lambdaQuery()
                .eq(MockProjectMember::getModuleId, moduleId)
                .eq(MockProjectMember::getUserId, userId));
        if (count != null && count > 0) {
            return;
        }
        memberMapper.insert(MockProjectMember.builder()
                .id(IdWorker.getId())
                .moduleId(moduleId)
                .userId(userId)
                .permission(permission)
                .build());
    }
}
