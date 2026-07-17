package itcast.cloud.mall.api.user;

import io.swagger.v3.oas.annotations.Operation;
import itcast.cloud.mall.api.interceptor.HeaderInterceptor;
import itcast.cloud.mall.api.user.dto.LoginDTO;
import itcast.cloud.mall.api.user.dto.UserInfoDTO;
import itcast.cloud.mall.api.user.fallback.LoginFallbackFactory;
import org.springframework.cloud.openfeign.FeignClient;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;

/**
 * 用户登录远程调用 Feign 客户端
 *
 * <p>
 * 注意：登录接口返回的 token 写入响应头 Authorization 中，
 * Feign 调用方如需获取 token，需要在调用后从 HTTP 响应头读取。
 * </p>
 *
 * @author Yjson
 * @date 2026/7/17
 */
@FeignClient(
        name = "mall-user-service",
        contextId = "login-feign",
        configuration = HeaderInterceptor.class,
        fallbackFactory = LoginFallbackFactory.class
)
public interface LoginFeignClient {

    @Operation(summary = "用户登录", description = "验证用户名密码并返回用户信息，token写入响应头Authorization")
    @PostMapping("/login")
    UserInfoDTO login(@RequestBody LoginDTO loginDTO);
}
