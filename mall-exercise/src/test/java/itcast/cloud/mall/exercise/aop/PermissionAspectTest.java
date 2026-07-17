package itcast.cloud.mall.exercise.aop;

import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.stereotype.Service;

import java.util.HashSet;
import java.util.Set;

import static org.junit.jupiter.api.Assertions.*;

/**
 * @author Yjson
 * @date 2026/6/19 16:52
 */
@SpringBootTest
class PermissionAspectTest {
    @Autowired
    private PermissionTestService testService;

    @BeforeEach
    void setUp() {
        SecurityContext.clear();
    }

    @Test
    void testHasPermission() {
        // 设置用户权限
        Set<String> permissions = new HashSet<>();
        permissions.add("product:view");
        permissions.add("product:edit");
        SecurityContext.setCurrentUserPermissions(permissions);

        // 调用需要权限的方法
        String result = testService.viewProduct(1L);
        assertEquals("查看商品: 1", result);
    }

    @Test
    void testNoPermission() {
        // 设置用户权限(不包含所需权限)
        Set<String> permissions = new HashSet<>();
        permissions.add("order:view");
        SecurityContext.setCurrentUserPermissions(permissions);

        // 调用需要权限的方法,应抛出异常
        assertThrows(PermissionDeniedException.class, () -> {
            testService.viewProduct(1L);
        });
    }

    @Test
    void testRequireAllPermissions() {
        // 设置用户权限(包含所有所需权限)
        Set<String> permissions = new HashSet<>();
        permissions.add("product:view");
        permissions.add("product:edit");
        SecurityContext.setCurrentUserPermissions(permissions);

        String result = testService.editProduct(1L);
        assertEquals("编辑商品: 1", result);
    }

    @Test
    void testRoleCheck() {
        // 设置用户角色
        Set<String> roles = new HashSet<>();
        roles.add("admin");
        SecurityContext.setCurrentUserRoles(roles);

        String result = testService.adminOperation();
        assertEquals("管理员操作", result);
    }

    @Test
    void testRoleDenied() {
        // 设置用户角色(非管理员)
        Set<String> roles = new HashSet<>();
        roles.add("user");
        SecurityContext.setCurrentUserRoles(roles);

        assertThrows(PermissionDeniedException.class, () -> {
            testService.adminOperation();
        });
    }


}