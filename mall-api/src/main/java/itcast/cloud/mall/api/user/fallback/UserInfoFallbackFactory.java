package itcast.cloud.mall.api.user.fallback;

import itcast.cloud.mall.api.user.UserInfoFeignClient;
import itcast.cloud.mall.api.user.dto.RegisterDTO;
import lombok.extern.slf4j.Slf4j;
import org.springframework.cloud.openfeign.FallbackFactory;
import org.springframework.stereotype.Component;

/**
 * 用户信息 Feign 熔断降级工厂
 *
 * <p>
 * 降级策略：
 * - 注册/修改：返回 false，由调用方提示用户操作失败
 * </p>
 *
 * @author Yjson
 * @date 2026/7/17
 */
@Slf4j
@Component
public class UserInfoFallbackFactory implements FallbackFactory<UserInfoFeignClient> {

    @Override
    public UserInfoFeignClient create(Throwable cause) {
        log.error("【熔断降级】用户信息服务远程调用失败: {}", cause.getMessage(), cause);

        return new UserInfoFeignClient() {

            @Override
            public Boolean register(RegisterDTO registerDTO) {
                log.warn("【降级】用户注册失败 username={}", registerDTO != null ? registerDTO.getUsername() : "null");
                return false;
            }

            @Override
            public Boolean update(RegisterDTO registerDTO) {
                log.warn("【降级】用户信息修改失败 username={}", registerDTO != null ? registerDTO.getUsername() : "null");
                return false;
            }
        };
    }
}