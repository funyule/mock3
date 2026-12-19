package cn.zaink.mock3.application.controller.api;

import cn.zaink.mock3.application.auth.AuthService;
import cn.zaink.mock3.core.pojo.Result;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

import javax.servlet.http.HttpServletRequest;

/**
 * Login endpoint reused from the existing /auth/login stub.
 */
@RestController
@RequestMapping("/auth")
public class AuthController {

    private final AuthService authService;

    public AuthController(AuthService authService) {
        this.authService = authService;
    }

    @PostMapping("/login")
    public Result<UserInfo> login(@RequestBody UserInfo login) {
        return Result.ok(authService.login(login == null ? null : login.getUsername(), login == null ? null : login.getPassword()));
    }

    @PostMapping("/logout")
    public Result<Boolean> logout(HttpServletRequest request) {
        authService.logout(request.getHeader("Authorization"));
        return Result.ok(true);
    }
}
