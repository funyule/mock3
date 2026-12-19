package cn.zaink.mock3.application.auth;

import cn.zaink.mock3.infrastructure.domain.MockUser;

public final class AuthContext {
    private static final ThreadLocal<MockUser> CURRENT = new ThreadLocal<MockUser>();

    private AuthContext() {
    }

    public static void set(MockUser user) {
        CURRENT.set(user);
    }

    public static MockUser get() {
        return CURRENT.get();
    }

    public static void clear() {
        CURRENT.remove();
    }
}
