package itcast.cloud.mall.services.user.service.impl;

import com.baomidou.mybatisplus.extension.conditions.query.LambdaQueryChainWrapper;
import itcast.cloud.mall.api.user.dto.UserInfoDTO;
import itcast.cloud.mall.common.constant.ResultCodeEnum;
import itcast.cloud.mall.common.exception.BusinessException;
import itcast.cloud.mall.common.util.JsonUtils;
import itcast.cloud.mall.services.user.domain.entity.UserInfo;
import itcast.cloud.mall.services.user.mapper.UserInfoMapper;
import itcast.cloud.mall.services.user.service.IUserInfoService;
import com.baomidou.mybatisplus.extension.service.impl.ServiceImpl;
import org.mindrot.jbcrypt.BCrypt;
import org.springframework.stereotype.Service;

/**
 * <p>
 * 后台用户表 服务实现类
 * </p>
 *
 * @author Yjson
 * @since 2026-07-08
 */
@Service
public class UserInfoServiceImpl extends ServiceImpl<UserInfoMapper, UserInfo> implements IUserInfoService {

    /**
     * 验证用户名和密码
     *
     * @param username
     * @param password
     * @return
     */
    @Override
    public UserInfoDTO validate(String username, String password) {
        // 创建条件构造器
        LambdaQueryChainWrapper<UserInfo> query = new LambdaQueryChainWrapper<>(getBaseMapper());
        // 查询用户
        UserInfo userInfo = query.eq(UserInfo::getUsername, username)
                .eq(UserInfo::getStatus, 0)
                .one();
        // 验证用户和密码
        if (userInfo != null) {
            if(BCrypt.checkpw(password, userInfo.getPassword())) {
                return JsonUtils.toObj(JsonUtils.toJson(userInfo),UserInfoDTO.class);
            }else{
                throw new BusinessException(ResultCodeEnum.PASSWORD_ERR);
            }
        }else {
            throw new BusinessException(ResultCodeEnum.ACCOUNT_DISABLED);
        }
    }
}
