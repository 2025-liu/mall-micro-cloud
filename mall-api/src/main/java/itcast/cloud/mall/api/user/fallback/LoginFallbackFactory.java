package itcast.cloud.mall.api.user.fallback;

import itcast.cloud.mall.api.user.LoginFeignClient;
import itcast.cloud.mall.api.user.dto.LoginDTO;
import itcast.cloud.mall.api.user.dto.UserInfoDTO;
import lombok.extern.slf4j.Slf4j;
import org.springframework.cloud.openfeign.FallbackFactory;
import org.springframework.stereotype.Component;

/**
 * 登录服务 Feign 熔断降级工厂
 *
 * <p>
 * 降级策略：登录失败返回 null，由调用方判断并提示用户"登录服务繁忙"
 * </p>
 *
 * @author Yjson
 * @date 2026/7/17
 */
@Slf4j
@Component
public class LoginFallbackFactory implements FallbackFactory<LoginFeignClient> {

    @Override
    public LoginFeignClient create(Throwable cause) {
        log.error("【熔断降级】登录服务远程调用失败: {}", cause.getMessage(), cause);

        return new LoginFeignClient() {

            @Override
            public UserInfoDTO login(LoginDTO loginDTO) {
                log.warn("【降级】用户登录失败 username={}", loginDTO != null ? loginDTO.getUsername() : "null");
                return null;
            }
        };
    }
}