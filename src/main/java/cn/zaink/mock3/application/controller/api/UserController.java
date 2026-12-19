package cn.zaink.mock3.application.controller.api;

import cn.zaink.mock3.application.auth.AuthService;
import cn.zaink.mock3.core.pojo.Result;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

/**
 * Current user, reused from the existing /user/info endpoint.
 */
@RestController
@RequestMapping("/user")
public class UserController {

    private final AuthService authService;

    public UserController(AuthService authService) {
        this.authService = authService;
    }

    @GetMapping("/info")
    public Result<UserInfo> info() {
        return Result.ok(authService.currentInfo());
    }
}
