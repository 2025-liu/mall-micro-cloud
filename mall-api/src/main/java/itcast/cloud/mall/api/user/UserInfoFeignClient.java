package itcast.cloud.mall.api.user;

import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.security.SecurityRequirement;
import itcast.cloud.mall.api.interceptor.HeaderInterceptor;
import itcast.cloud.mall.api.user.dto.RegisterDTO;
import itcast.cloud.mall.api.user.fallback.UserInfoFallbackFactory;
import org.springframework.http.HttpHeaders;
import org.springframework.cloud.openfeign.FeignClient;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.PutMapping;
import org.springframework.web.bind.annotation.RequestBody;

/**
 * 用户信息远程调用 Feign 客户端
 *
 * @author Yjson
 * @date 2026/7/17
 */
@FeignClient(
        name = "mall-user-service",
        contextId = "user-info-feign",
        configuration = HeaderInterceptor.class,
        fallbackFactory = UserInfoFallbackFactory.class
)
public interface UserInfoFeignClient {

    @Operation(summary = "用户注册")
    @PostMapping("/user/userInfo/register")
    Boolean register(@RequestBody RegisterDTO registerDTO);

    @Operation(summary = "用户信息修改")
    @SecurityRequirement(name = HttpHeaders.AUTHORIZATION)
    @PutMapping("/user/userInfo/update")
    Boolean update(@RequestBody RegisterDTO registerDTO);
}
