package cn.zaink.mock3.application.auth;

import cn.hutool.core.util.IdUtil;
import cn.hutool.crypto.digest.DigestUtil;
import cn.zaink.mock3.application.controller.api.UserInfo;
import cn.zaink.mock3.core.exception.BizException;
import cn.zaink.mock3.infrastructure.domain.MockUser;
import cn.zaink.mock3.infrastructure.mapper.MockUserMapper;
import com.baomidou.mybatisplus.core.toolkit.Wrappers;
import org.springframework.stereotype.Service;

import java.util.Map;
import java.util.concurrent.ConcurrentHashMap;

import static org.apache.commons.lang3.StringUtils.isBlank;

@Service
public class AuthService {

    private final MockUserMapper userMapper;
    private final Map<String, Long> sessions = new ConcurrentHashMap<String, Long>();

    public AuthService(MockUserMapper userMapper) {
        this.userMapper = userMapper;
    }

    public UserInfo login(String username, String password) {
        if (isBlank(username) || isBlank(password)) {
            throw new BizException(400, "用户名和密码不能为空");
        }
        MockUser user = userMapper.selectOne(Wrappers.<MockUser>lambdaQuery().eq(MockUser::getUsername, username.trim()));
        if (user == null || user.getEnabled() == null || user.getEnabled() != 1
                || !hash(user.getUsername(), password).equals(user.getPasswordHash())) {
            throw new BizException(401, "用户名或密码错误");
        }
        String token = IdUtil.fastSimpleUUID();
        sessions.put(token, user.getId());
        return toInfo(user, token);
    }

    public void logout(String token) {
        if (!isBlank(token)) {
            sessions.remove(normalize(token));
        }
    }

    public MockUser userByToken(String token) {
        if (isBlank(token)) {
            return null;
        }
        Long userId = sessions.get(normalize(token));
        if (userId == null) {
            return null;
        }
        MockUser user = userMapper.selectById(userId);
        if (user == null || user.getEnabled() == null || user.getEnabled() != 1) {
            sessions.remove(normalize(token));
            return null;
        }
        return user;
    }

    public UserInfo currentInfo() {
        MockUser user = AuthContext.get();
        if (user == null) {
            throw new BizException(401, "请先登录");
        }
        return toInfo(user, null);
    }

    public static String hash(String username, String password) {
        return DigestUtil.sha256Hex(username + ":" + password);
    }

    private UserInfo toInfo(MockUser user, String token) {
        UserInfo info = new UserInfo();
        info.setId(user.getId());
        info.setUsername(user.getUsername());
        info.setName(user.getDisplayName());
        info.setRoleId(user.getRole());
        info.setStatus(user.getEnabled());
        info.setToken(token);
        return info;
    }

    private String normalize(String token) {
        String value = token.trim();
        if (value.regionMatches(true, 0, "Bearer ", 0, 7)) {
            return value.substring(7).trim();
        }
        return value;
    }
}
