package itcast.cloud.mall.exercise.aop;

import java.util.Set;

/**
 * 安全上下文(简化版)
 * @author Yjson
 * @date 2026/6/19 16:32
 */
public class SecurityContext {

    private static final ThreadLocal<Set<String>> permissionsHolder = new ThreadLocal<>();
    private static final ThreadLocal<Set<String>> rolesHolder = new ThreadLocal<>();

    public static void setCurrentUserPermissions(Set<String> permissions) {
        permissionsHolder.set(permissions);
    }

    public static Set<String> getCurrentUserPermissions() {
        return permissionsHolder.get();
    }

    public static void setCurrentUserRoles(Set<String> roles) {
        rolesHolder.set(roles);
    }

    public static Set<String> getCurrentUserRoles() {
        return rolesHolder.get();
    }

    public static void clear() {
        permissionsHolder.remove();
        rolesHolder.remove();
    }

}
