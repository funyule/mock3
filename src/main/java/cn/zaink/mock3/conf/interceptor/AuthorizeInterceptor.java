package cn.zaink.mock3.conf.interceptor;

import cn.zaink.mock3.application.auth.AuthContext;
import cn.zaink.mock3.application.auth.AuthService;
import cn.zaink.mock3.infrastructure.domain.MockUser;
import org.springframework.http.MediaType;
import org.springframework.stereotype.Component;
import org.springframework.web.servlet.HandlerInterceptor;

import javax.servlet.http.HttpServletRequest;
import javax.servlet.http.HttpServletResponse;
import java.nio.charset.StandardCharsets;

/**
 * Requires a login token for management APIs. Mock call URLs are not intercepted.
 */
@Component
public class AuthorizeInterceptor implements HandlerInterceptor {

    private final AuthService authService;

    public AuthorizeInterceptor(AuthService authService) {
        this.authService = authService;
    }

    @Override
    public boolean preHandle(HttpServletRequest request, HttpServletResponse response, Object handler) throws Exception {
        if ("OPTIONS".equalsIgnoreCase(request.getMethod())) {
            return true;
        }
        String token = request.getHeader("Authorization");
        MockUser user = authService.userByToken(token);
        if (user == null) {
            response.setStatus(HttpServletResponse.SC_UNAUTHORIZED);
            response.setCharacterEncoding(StandardCharsets.UTF_8.name());
            response.setContentType(MediaType.APPLICATION_JSON_VALUE);
            response.getWriter().write("{\"code\":401,\"data\":null,\"msg\":\"请先登录\",\"success\":false}");
            return false;
        }
        AuthContext.set(user);
        return true;
    }

    @Override
    public void afterCompletion(HttpServletRequest request, HttpServletResponse response, Object handler, Exception ex) {
        AuthContext.clear();
    }
}
