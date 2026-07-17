package itcast.cloud.mall.services.user.service.impl;

import itcast.cloud.mall.services.user.domain.entity.LoginLog;
import itcast.cloud.mall.services.user.mapper.LoginLogMapper;
import itcast.cloud.mall.services.user.service.ILoginLogService;
import com.baomidou.mybatisplus.extension.service.impl.ServiceImpl;
import org.springframework.stereotype.Service;

/**
 * <p>
 * 用户登录日志表 服务实现类
 * </p>
 *
 * @author Yjson
 * @since 2026-07-08
 */
@Service
public class LoginLogServiceImpl extends ServiceImpl<LoginLogMapper, LoginLog> implements ILoginLogService {

}
