package itcast.cloud.mall.exercise.reflection;

import lombok.Data;
import org.junit.jupiter.api.Test;

import static org.junit.jupiter.api.Assertions.*;

/**
 * @author Yjson
 * @date 2026/6/17 22:17
 */
class DataPermissionProxyTest {
    @Test
    void testPermissionCheck() {
        // 创建原始服务
        UserServiceImpl userService = new UserServiceImpl();

        // 创建代理(admin用户)
        UserService proxy = DataPermissionProxy.createProxy(userService, "admin");

        // 调用需要权限的方法
        String result = proxy.deleteUser(1L);
        assertEquals("删除用户成功: 1", result);
    }

    @Test
    void testPermissionDenied() {
        UserServiceImpl userService = new UserServiceImpl();
        UserService proxy = DataPermissionProxy.createProxy(userService, "guest");

        // 调用需要admin权限的方法,应该抛出异常
        assertThrows(SecurityException.class, () -> {
            proxy.deleteUser(1L);
        });
    }

    @Test
    void testDesensitization() {
        UserServiceImpl userService = new UserServiceImpl();
        UserService proxy = DataPermissionProxy.createProxy(userService, "admin");

        // 调用返回用户信息的方法
        UserDTO user = proxy.getUser(1L);

        // 验证脱敏效果
        assertEquals("张**", user.getName());
        assertEquals("138****5678", user.getPhone());
        assertEquals("t***@example.com", user.getEmail());
    }

    // 测试接口
    interface UserService {
        UserDTO getUser(Long id);
        String deleteUser(Long id);
    }

    // 测试实现类
    static class UserServiceImpl implements UserService {

        @Override
        public UserDTO getUser(Long id) {
            UserDTO user = new UserDTO();
            user.setId(id);
            user.setName("张三");
            user.setPhone("13812345678");
            user.setEmail("test@example.com");
            return user;
        }

        @Override
        @DataPermissionProxy.PermissionRequired(role = "admin")
        public String deleteUser(Long id) {
            return "删除用户成功: " + id;
        }
    }

    // 测试DTO
    @Data
    static class UserDTO {
        private Long id;

        @DataPermissionProxy.Desensitize(type = DataPermissionProxy.DesensitizeType.NAME)
        private String name;

        @DataPermissionProxy.Desensitize(type = DataPermissionProxy.DesensitizeType.PHONE)
        private String phone;

        @DataPermissionProxy.Desensitize(type = DataPermissionProxy.DesensitizeType.EMAIL)
        private String email;
    }
}