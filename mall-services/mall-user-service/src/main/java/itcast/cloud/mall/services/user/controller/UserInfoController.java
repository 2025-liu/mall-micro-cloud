package itcast.cloud.mall.services.user.controller;

import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.security.SecurityRequirement;
import io.swagger.v3.oas.annotations.tags.Tag;
import itcast.cloud.mall.api.user.dto.RegisterDTO;
import itcast.cloud.mall.services.user.domain.entity.UserInfo;
import itcast.cloud.mall.services.user.service.IUserInfoService;
import org.mindrot.jbcrypt.BCrypt;
import org.springframework.beans.BeanUtils;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.http.HttpHeaders;
import org.springframework.web.bind.annotation.*;

@Tag(name = "用户模块")
@RestController
@RequestMapping("/user/userInfo")
public class UserInfoController {
    @Autowired
    private IUserInfoService userInfoService;
    @Operation(summary = "用户注册")
    @PostMapping("/register")
    public Boolean register(@RequestBody RegisterDTO registerDTO){
        UserInfo userInfo = new UserInfo();
        BeanUtils.copyProperties(registerDTO, userInfo);
        String hashpw = BCrypt.hashpw(userInfo.getPassword(),BCrypt.gensalt());
        userInfo.setPassword(hashpw);
        return userInfoService.save(userInfo);
    }

    @Operation(summary = "用户信息修改")
    @SecurityRequirement(name = HttpHeaders.AUTHORIZATION)  // ← 加这一行
    @PutMapping("/update")
    public Boolean update(@RequestBody UserInfo userInfo){
        // 密码加密
        if (userInfo.getPassword() != null){
            String hashpw = BCrypt.hashpw(userInfo.getPassword(),BCrypt.gensalt());
            userInfo.setPassword(hashpw);
        }
        return userInfoService.updateById(userInfo);
    }
}