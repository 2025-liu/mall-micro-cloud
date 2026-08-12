package itcast.cloud.mall.services.user.controller;

import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.tags.Tag;
import itcast.cloud.mall.api.user.dto.LoginDTO;
import itcast.cloud.mall.api.user.dto.UserInfoDTO;
import itcast.cloud.mall.common.annotation.Login4j;
import itcast.cloud.mall.common.util.JwtUtil;
import itcast.cloud.mall.common.vo.Result;
import itcast.cloud.mall.services.user.domain.entity.UserInfo;
import itcast.cloud.mall.services.user.service.IUserInfoService;
import jakarta.annotation.Resource;
import jakarta.servlet.http.HttpServletResponse;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.web.bind.annotation.*;

import java.util.HashMap;
import java.util.Map;

@Tag(name = "登录模块")
@RestController
@RequestMapping("/user")
public class LoginController {

    @Autowired
    private IUserInfoService userInfoService;
    @Autowired
    private JwtUtil jwtUtil;


    @Operation(summary = "用户登录")
    @PostMapping("/login")
    @Login4j // 切面识别
    public UserInfoDTO login(@RequestBody LoginDTO loginDTO, HttpServletResponse response) {
        // 验证用户名和密码
        UserInfoDTO userInfoDTO = userInfoService.validate(loginDTO.getUsername(), loginDTO.getPassword());
        // 创建 token
        // 自定义载荷数据
        Map<String, Object> claims = new HashMap<>();
        claims.put("userId", userInfoDTO.getId());
        claims.put("username", userInfoDTO.getUsername());
        claims.put("email", userInfoDTO.getEmail());
        // 生成Token
//        String token = jwtUtil.createToken(Long.parseLong(userInfoDTO.getId()), claims);
        String token = jwtUtil.login(Long.parseLong(userInfoDTO.getId()), claims);
        // 将token写入响应头，带加到前端
        response.setHeader("Authorization", token);
        return userInfoDTO;
    }

    @Operation(summary = "用户登出")
    @PostMapping("/logout")
    public Result logout(Long userId) {
        jwtUtil.logout(userId);
        return Result.success();
    }


}