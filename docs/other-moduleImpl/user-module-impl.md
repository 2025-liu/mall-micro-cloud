# 用户模块实战指南

> 基于Spring Boot 3.3.2 + MyBatis-Plus 的电商用户系统设计与实现

---

## 模块概述

用户模块是电商系统的基础模块，负责用户注册登录、身份认证、个人信息管理、收货地址管理、权限控制等核心功能。用户模块的设计直接关系到系统的安全性和用户体验。

### 用户模块核心流程图

```
┌─────────────────────────────────────────────────────────────────────────────┐
│                           用户模块核心业务流程                                  │
├─────────────────────────────────────────────────────────────────────────────┤
│                                                                             │
│  注册流程:                                                                   │
│  ┌──────────┐    ┌──────────┐    ┌──────────┐    ┌──────────┐              │
│  │ 输入手机号 │───▶│ 发送验证码 │───▶│ 验证验证码 │───▶│ 设置密码  │              │
│  └──────────┘    └──────────┘    └──────────┘    └──────────┘              │
│                                                         │                  │
│                                                         ▼                  │
│                                                  ┌──────────┐              │
│                                                  │ 注册成功  │              │
│                                                  └──────────┘              │
│                                                                             │
│  登录流程:                                                                   │
│  ┌──────────┐    ┌──────────┐    ┌──────────┐    ┌──────────┐              │
│  │ 输入账号  │───▶│ 验证密码  │───▶│ 生成Token │───▶│ 返回Token │              │
│  └──────────┘    └──────────┘    └──────────┘    └──────────┘              │
│                                                                             │
│  认证流程:                                                                   │
│  ┌──────────┐    ┌──────────┐    ┌──────────┐    ┌──────────┐              │
│  │ 请求携带  │───▶│ 解析Token │───▶│ 验证Token │───▶│ 获取用户  │              │
│  │ Token    │    └──────────┘    └──────────┘    │ 信息     │              │
│  └──────────┘                                     └──────────┘              │
│                                                                             │
└─────────────────────────────────────────────────────────────────────────────┘
```

### 认证授权架构

```
┌─────────────────────────────────────────────────────────────────────────────┐
│                        认证授权架构                                          │
├─────────────────────────────────────────────────────────────────────────────┤
│                                                                             │
│  ┌─────────────┐                                                            │
│  │  客户端请求   │                                                            │
│  └──────┬──────┘                                                            │
│         │                                                                   │
│         ▼                                                                   │
│  ┌─────────────┐     ┌─────────────┐     ┌─────────────┐                    │
│  │ JWT Filter  │────▶│ Spring      │────▶│ 业务接口    │                    │
│  │ 解析Token   │     │ Security    │     │ @PreAuthorize│                    │
│  └─────────────┘     │ 权限校验    │     └─────────────┘                    │
│                      └─────────────┘                                        │
│                                                                             │
│  Token刷新机制:                                                              │
│  ┌─────────────┐     ┌─────────────┐     ┌─────────────┐                    │
│  │ AccessToken │────▶│ 过期检测    │────▶│ RefreshToken│                    │
│  │ (30分钟)    │     │            │     │ (7天)       │                    │
│  └─────────────┘     └─────────────┘     └─────────────┘                    │
│                                                                             │
└─────────────────────────────────────────────────────────────────────────────┘
```

---

## 题目列表

| 序号 | 场景分类 | 题目名称 | 难度 |
|------|----------|----------|------|
| 1 | 基础场景 | 用户注册（手机号+验证码） | ⭐⭐ |
| 2 | 基础场景 | 用户登录（JWT Token） | ⭐⭐ |
| 3 | 基础场景 | Token刷新机制 | ⭐⭐⭐ |
| 4 | 基础场景 | 用户信息查询与修改 | ⭐⭐ |
| 5 | 基础场景 | 收货地址管理（CRUD） | ⭐⭐ |
| 6 | 进阶场景 | 手机验证码发送与校验 | ⭐⭐⭐ |
| 7 | 进阶场景 | 密码加密与安全策略 | ⭐⭐⭐ |
| 8 | 进阶场景 | 用户权限与角色管理 | ⭐⭐⭐⭐ |
| 9 | 进阶场景 | 第三方登录（微信/支付宝） | ⭐⭐⭐⭐ |
| 10 | 进阶场景 | 用户收藏管理 | ⭐⭐ |
| 11 | 复杂场景 | 单点登录（SSO） | ⭐⭐⭐⭐⭐ |
| 12 | 复杂场景 | 用户行为记录与审计 | ⭐⭐⭐ |
| 13 | 复杂场景 | 用户积分系统 | ⭐⭐⭐ |
| 14 | 复杂场景 | 用户等级与会员体系 | ⭐⭐⭐⭐ |
| 15 | 复杂场景 | 用户风控与黑名单 | ⭐⭐⭐⭐ |
| 16 | 异常场景 | 登录限流与防暴力破解 | ⭐⭐⭐⭐ |
| 17 | 异常场景 | Token被盗用检测 | ⭐⭐⭐⭐ |
| 18 | 优化场景 | 用户数据缓存策略 | ⭐⭐⭐ |
| 19 | 优化场景 | 用户数据分库分表 | ⭐⭐⭐⭐⭐ |
| 20 | 扩展场景 | 用户画像与推荐 | ⭐⭐⭐⭐ |

---

## 题目详解

---

### 题目1：用户注册（手机号+验证码）

#### 📝 用户故事

> 作为一个**新用户**，我希望通过手机号和验证码注册账号，快速完成注册流程。

#### 🎯 业务场景描述

用户输入手机号，点击获取验证码，输入验证码后设置密码完成注册。系统需要：
1. 校验手机号格式和唯一性
2. 发送短信验证码
3. 验证验证码正确性
4. 加密存储密码
5. 创建用户记录

#### 🧠 实现思维链路

```
用户提交注册
        │
        ▼
┌───────────────────┐
│ 1. 参数校验        │
│ 手机号格式         │
│ 密码强度           │
│ 验证码格式         │
└───────────────────┘
        │
        ▼
┌───────────────────┐
│ 2. 手机号唯一性检查 │
│ 查询是否已注册     │
└───────────────────┘
        │
        ├─ 已注册 ─▶ 抛出异常
        │
        ▼
┌───────────────────┐
│ 3. 验证码校验      │
│ 从Redis获取验证码  │
│ 比对是否正确       │
└───────────────────┘
        │
        ├─ 错误 ─▶ 抛出异常
        │
        ▼
┌───────────────────┐
│ 4. 密码加密        │
│ BCrypt加密        │
└───────────────────┘
        │
        ▼
┌───────────────────┐
│ 5. 保存用户信息    │
│ 写入数据库         │
└───────────────────┘
        │
        ▼
┌───────────────────┐
│ 6. 删除验证码      │
│ 防止重复使用       │
└───────────────────┘
        │
        ▼
┌───────────────────┐
│ 7. 返回注册成功    │
└───────────────────┘
```

#### 🔗 数据流全链路

```
┌──────────────┐   UserController     UserService       UserMapper
│ 注册请求      │        │                │                │
│ 手机号+验证码 │────────▶                │                │
└──────────────┘        │                │                │
                        ▼                │                │
                 ┌──────────────┐         │                │
                 │ 参数校验      │────────▶                │
                 └──────────────┘         │                │
                                          ▼                │
                                   ┌──────────────┐         │
                                   │ 手机号唯一性  │         │
                                   │ 查询          │────────▶│
                                   └──────────────┘         │
                                          │                │
                                          ▼                │
                                   ┌──────────────┐         │
                                   │ Redis验证码   │         │
                                   │ 校验          │         │
                                   └──────────────┘         │
                                          │                │
                                          ▼                │
                                   ┌──────────────┐         │
                                   │ BCrypt加密    │         │
                                   │ 保存用户      │────────▶│
                                   └──────────────┘         │
                                          │                │
                                          ▼                │
                                   返回注册成功              │
```

#### 💻 具体代码实现

<details>
<summary><b>📁 UserController.java - 用户控制器</b></summary>

```java
package itcast.cloud.mall.services.user.controller;

import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.tags.Tag;
import itcast.cloud.mall.api.user.dto.UserRegisterDTO;
import itcast.cloud.mall.api.user.dto.UserLoginDTO;
import itcast.cloud.mall.api.user.vo.LoginVO;
import itcast.cloud.mall.common.vo.Result;
import itcast.cloud.mall.services.user.service.IUserService;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.web.bind.annotation.*;

import jakarta.validation.Valid;

/**
 * 用户控制器
 * @author Yjson
 * @date 2026/6/17
 */
@Tag(name = "用户模块", description = "用户相关接口")
@RestController
@RequestMapping("/user")
public class UserController {

    @Autowired
    private IUserService userService;

    @Operation(summary = "用户注册", description = "手机号+验证码注册")
    @PostMapping("/register")
    public Result<Void> register(@Valid @RequestBody UserRegisterDTO registerDTO) {
        userService.register(registerDTO);
        return Result.success();
    }

    @Operation(summary = "用户登录", description = "手机号+密码登录")
    @PostMapping("/login")
    public Result<LoginVO> login(@Valid @RequestBody UserLoginDTO loginDTO) {
        LoginVO loginVO = userService.login(loginDTO);
        return Result.success(loginVO);
    }

    @Operation(summary = "发送验证码", description = "发送手机验证码")
    @PostMapping("/sms/send")
    public Result<Void> sendSms(@RequestParam String phone) {
        userService.sendSmsCode(phone);
        return Result.success();
    }
}
```
</details>

<details>
<summary><b>📁 UserRegisterDTO.java - 注册请求</b></summary>

```java
package itcast.cloud.mall.api.user.dto;

import io.swagger.v3.oas.annotations.media.Schema;
import lombok.Data;

import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.Pattern;
import jakarta.validation.constraints.Size;

/**
 * 用户注册DTO
 * @author Yjson
 */
@Data
@Schema(description = "用户注册请求")
public class UserRegisterDTO {

    @NotBlank(message = "手机号不能为空")
    @Pattern(regexp = "^1[3-9]\\d{9}$", message = "手机号格式不正确")
    @Schema(description = "手机号", example = "13800138000")
    private String phone;

    @NotBlank(message = "验证码不能为空")
    @Size(min = 6, max = 6, message = "验证码为6位数字")
    @Schema(description = "短信验证码", example = "123456")
    private String smsCode;

    @NotBlank(message = "密码不能为空")
    @Size(min = 6, max = 20, message = "密码长度为6-20位")
    @Schema(description = "登录密码", example = "abc123")
    private String password;

    @Schema(description = "昵称", example = "张三")
    private String nickname;
}
```
</details>

<details>
<summary><b>📁 User.java - 用户实体</b></summary>

```java
package itcast.cloud.mall.services.user.domain.entity;

import com.baomidou.mybatisplus.annotation.*;
import lombok.Data;

import java.io.Serializable;
import java.time.LocalDateTime;

/**
 * 用户实体
 * @author Yjson
 */
@Data
@TableName("user_info")
public class User implements Serializable {

    private static final long serialVersionUID = 1L;

    @TableId(value = "id", type = IdType.ASSIGN_ID)
    private Long id;

    /** 手机号 */
    @TableField("phone")
    private String phone;

    /** 密码（加密） */
    @TableField("password")
    private String password;

    /** 昵称 */
    @TableField("nickname")
    private String nickname;

    /** 头像 */
    @TableField("avatar")
    private String avatar;

    /** 性别: 0-未知 1-男 2-女 */
    @TableField("gender")
    private Integer gender;

    /** 生日 */
    @TableField("birthday")
    private LocalDateTime birthday;

    /** 邮箱 */
    @TableField("email")
    private String email;

    /** 状态: 0-正常 1-禁用 */
    @TableField("status")
    private Integer status;

    /** 最后登录时间 */
    @TableField("last_login_time")
    private LocalDateTime lastLoginTime;

    /** 最后登录IP */
    @TableField("last_login_ip")
    private String lastLoginIp;

    @TableField(value = "create_time", fill = FieldFill.INSERT)
    private LocalDateTime createTime;

    @TableField(value = "update_time", fill = FieldFill.INSERT_UPDATE)
    private LocalDateTime updateTime;

    @TableField(value = "deleted", fill = FieldFill.INSERT)
    @TableLogic
    private Integer deleted;
}
```
</details>

<details>
<summary><b>📁 IUserService.java - 用户服务接口</b></summary>

```java
package itcast.cloud.mall.services.user.service;

import itcast.cloud.mall.api.user.dto.UserRegisterDTO;
import itcast.cloud.mall.api.user.dto.UserLoginDTO;
import itcast.cloud.mall.api.user.vo.LoginVO;
import itcast.cloud.mall.api.user.vo.UserVO;

/**
 * 用户服务接口
 * @author Yjson
 */
public interface IUserService {

    /**
     * 用户注册
     */
    void register(UserRegisterDTO registerDTO);

    /**
     * 用户登录
     */
    LoginVO login(UserLoginDTO loginDTO);

    /**
     * 发送短信验证码
     */
    void sendSmsCode(String phone);

    /**
     * 获取用户信息
     */
    UserVO getUserInfo(Long userId);
}
```
</details>

<details>
<summary><b>📁 UserServiceImpl.java - 用户服务实现</b></summary>

```java
package itcast.cloud.mall.services.user.service.impl;

import com.baomidou.mybatisplus.core.conditions.query.LambdaQueryWrapper;
import itcast.cloud.mall.api.user.dto.UserLoginDTO;
import itcast.cloud.mall.api.user.dto.UserRegisterDTO;
import itcast.cloud.mall.api.user.vo.LoginVO;
import itcast.cloud.mall.api.user.vo.UserVO;
import itcast.cloud.mall.common.exception.BusinessException;
import itcast.cloud.mall.common.util.JwtUtils;
import itcast.cloud.mall.services.user.domain.entity.User;
import itcast.cloud.mall.services.user.mapper.UserMapper;
import itcast.cloud.mall.services.user.service.IUserService;
import lombok.extern.slf4j.Slf4j;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.data.redis.core.StringRedisTemplate;
import org.springframework.security.crypto.bcrypt.BCryptPasswordEncoder;
import org.springframework.stereotype.Service;

import java.time.LocalDateTime;
import java.util.concurrent.TimeUnit;

/**
 * 用户服务实现
 * @author Yjson
 */
@Slf4j
@Service
public class UserServiceImpl implements IUserService {

    @Autowired
    private UserMapper userMapper;

    @Autowired
    private StringRedisTemplate redisTemplate;

    @Autowired
    private BCryptPasswordEncoder passwordEncoder;

    @Autowired
    private JwtUtils jwtUtils;

    private static final String SMS_CODE_PREFIX = "sms:code:";
    private static final String SMS_RATE_PREFIX = "sms:rate:";
    private static final long SMS_CODE_EXPIRE = 5; // 验证码5分钟过期
    private static final long SMS_RATE_LIMIT = 60; // 60秒内不能重复发送

    @Override
    public void register(UserRegisterDTO registerDTO) {
        // ========== 1. 校验手机号是否已注册 ==========
        Long count = userMapper.selectCount(
            new LambdaQueryWrapper<User>()
                .eq(User::getPhone, registerDTO.getPhone())
        );
        if (count > 0) {
            throw new BusinessException("该手机号已注册");
        }

        // ========== 2. 校验验证码 ==========
        String codeKey = SMS_CODE_PREFIX + registerDTO.getPhone();
        String cachedCode = redisTemplate.opsForValue().get(codeKey);

        if (cachedCode == null) {
            throw new BusinessException("验证码已过期，请重新获取");
        }
        if (!cachedCode.equals(registerDTO.getSmsCode())) {
            throw new BusinessException("验证码错误");
        }

        // ========== 3. 密码加密 ==========
        String encodedPassword = passwordEncoder.encode(registerDTO.getPassword());

        // ========== 4. 保存用户 ==========
        User user = new User();
        user.setPhone(registerDTO.getPhone());
        user.setPassword(encodedPassword);
        user.setNickname(registerDTO.getNickname() != null
                ? registerDTO.getNickname()
                : "用户" + registerDTO.getPhone().substring(7));
        user.setStatus(0); // 正常状态

        userMapper.insert(user);

        // ========== 5. 删除验证码 ==========
        redisTemplate.delete(codeKey);

        log.info("用户注册成功, userId: {}, phone: {}", user.getId(), user.getPhone());
    }

    @Override
    public LoginVO login(UserLoginDTO loginDTO) {
        // ========== 1. 查询用户 ==========
        User user = userMapper.selectOne(
            new LambdaQueryWrapper<User>()
                .eq(User::getPhone, loginDTO.getPhone())
        );

        if (user == null) {
            throw new BusinessException("手机号未注册");
        }

        // ========== 2. 检查用户状态 ==========
        if (user.getStatus() == 1) {
            throw new BusinessException("账号已被禁用，请联系客服");
        }

        // ========== 3. 校验密码 ==========
        if (!passwordEncoder.matches(loginDTO.getPassword(), user.getPassword())) {
            throw new BusinessException("密码错误");
        }

        // ========== 4. 生成Token ==========
        String accessToken = jwtUtils.generateAccessToken(user.getId(), user.getPhone());
        String refreshToken = jwtUtils.generateRefreshToken(user.getId(), user.getPhone());

        // ========== 5. 更新最后登录信息 ==========
        user.setLastLoginTime(LocalDateTime.now());
        userMapper.updateById(user);

        // ========== 6. 返回登录信息 ==========
        LoginVO loginVO = new LoginVO();
        loginVO.setUserId(user.getId());
        loginVO.setNickname(user.getNickname());
        loginVO.setAvatar(user.getAvatar());
        loginVO.setAccessToken(accessToken);
        loginVO.setRefreshToken(refreshToken);
        loginVO.setExpiresIn(jwtUtils.getAccessTokenExpire());

        return loginVO;
    }

    @Override
    public void sendSmsCode(String phone) {
        // ========== 1. 频率限制 ==========
        String rateKey = SMS_RATE_PREFIX + phone;
        Boolean canSend = redisTemplate.opsForValue()
                .setIfAbsent(rateKey, "1", SMS_RATE_LIMIT, TimeUnit.SECONDS);

        if (Boolean.FALSE.equals(canSend)) {
            throw new BusinessException("验证码发送过于频繁，请60秒后再试");
        }

        // ========== 2. 生成验证码 ==========
        String code = generateSmsCode();

        // ========== 3. 发送短信（调用短信服务） ==========
        // smsService.send(phone, code);

        // ========== 4. 存储验证码到Redis ==========
        String codeKey = SMS_CODE_PREFIX + phone;
        redisTemplate.opsForValue().set(codeKey, code, SMS_CODE_EXPIRE, TimeUnit.MINUTES);

        log.info("验证码已发送, phone: {}, code: {}", phone, code);
    }

    @Override
    public UserVO getUserInfo(Long userId) {
        User user = userMapper.selectById(userId);
        if (user == null) {
            throw new BusinessException("用户不存在");
        }

        UserVO vo = new UserVO();
        vo.setId(user.getId());
        vo.setPhone(maskPhone(user.getPhone())); // 手机号脱敏
        vo.setNickname(user.getNickname());
        vo.setAvatar(user.getAvatar());
        vo.setGender(user.getGender());
        vo.setBirthday(user.getBirthday());
        vo.setEmail(user.getEmail());

        return vo;
    }

    /**
     * 生成6位数字验证码
     */
    private String generateSmsCode() {
        return String.format("%06d", (int)(Math.random() * 1000000));
    }

    /**
     * 手机号脱敏
     */
    private String maskPhone(String phone) {
        if (phone == null || phone.length() != 11) {
            return phone;
        }
        return phone.substring(0, 3) + "****" + phone.substring(7);
    }
}
```
</details>

<details>
<summary><b>📁 UserMapper.java - 用户Mapper</b></summary>

```java
package itcast.cloud.mall.services.user.mapper;

import com.baomidou.mybatisplus.core.mapper.BaseMapper;
import itcast.cloud.mall.services.user.domain.entity.User;

/**
 * 用户Mapper
 * @author Yjson
 */
public interface UserMapper extends BaseMapper<User> {
}
```
</details>

<details>
<summary><b>📁 LoginVO.java - 登录返回</b></summary>

```java
package itcast.cloud.mall.api.user.vo;

import io.swagger.v3.oas.annotations.media.Schema;
import lombok.Data;

/**
 * 登录返回VO
 * @author Yjson
 */
@Data
@Schema(description = "登录返回信息")
public class LoginVO {

    @Schema(description = "用户ID")
    private Long userId;

    @Schema(description = "昵称")
    private String nickname;

    @Schema(description = "头像")
    private String avatar;

    @Schema(description = "访问令牌")
    private String accessToken;

    @Schema(description = "刷新令牌")
    private String refreshToken;

    @Schema(description = "过期时间（秒）")
    private Long expiresIn;
}
```
</details>

#### 🧪 单元测试

<details>
<summary><b>📁 UserServiceTest.java</b></summary>

```java
package itcast.cloud.mall.services.user.service;

import itcast.cloud.mall.api.user.dto.UserRegisterDTO;
import itcast.cloud.mall.api.user.dto.UserLoginDTO;
import itcast.cloud.mall.api.user.vo.LoginVO;
import itcast.cloud.mall.common.exception.BusinessException;
import itcast.cloud.mall.services.user.domain.entity.User;
import itcast.cloud.mall.services.user.mapper.UserMapper;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.mockito.InjectMocks;
import org.mockito.Mock;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.data.redis.core.StringRedisTemplate;
import org.springframework.data.redis.core.ValueOperations;
import org.springframework.security.crypto.bcrypt.BCryptPasswordEncoder;

import static org.junit.jupiter.api.Assertions.*;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.*;

/**
 * 用户服务测试
 */
@SpringBootTest
class UserServiceTest {

    @Mock
    private UserMapper userMapper;

    @Mock
    private StringRedisTemplate redisTemplate;

    @Mock
    private ValueOperations<String, String> valueOps;

    @Mock
    private BCryptPasswordEncoder passwordEncoder;

    @Mock
    private JwtUtils jwtUtils;

    @InjectMocks
    private UserServiceImpl userService;

    @BeforeEach
    void setUp() {
        when(redisTemplate.opsForValue()).thenReturn(valueOps);
    }

    @Test
    @DisplayName("注册成功")
    void testRegister_Success() {
        // Given
        UserRegisterDTO dto = new UserRegisterDTO();
        dto.setPhone("13800138000");
        dto.setSmsCode("123456");
        dto.setPassword("abc123");

        when(userMapper.selectCount(any())).thenReturn(0L);
        when(valueOps.get("sms:code:13800138000")).thenReturn("123456");
        when(passwordEncoder.encode("abc123")).thenReturn("$2a$10$...");
        when(userMapper.insert(any())).thenReturn(1);

        // When
        userService.register(dto);

        // Then
        verify(userMapper).insert(any(User.class));
        verify(redisTemplate).delete("sms:code:13800138000");
    }

    @Test
    @DisplayName("注册失败 - 手机号已注册")
    void testRegister_PhoneExists() {
        // Given
        UserRegisterDTO dto = new UserRegisterDTO();
        dto.setPhone("13800138000");

        when(userMapper.selectCount(any())).thenReturn(1L);

        // When & Then
        assertThrows(BusinessException.class, () -> userService.register(dto));
    }

    @Test
    @DisplayName("注册失败 - 验证码错误")
    void testRegister_WrongCode() {
        // Given
        UserRegisterDTO dto = new UserRegisterDTO();
        dto.setPhone("13800138000");
        dto.setSmsCode("654321");

        when(userMapper.selectCount(any())).thenReturn(0L);
        when(valueOps.get("sms:code:13800138000")).thenReturn("123456");

        // When & Then
        assertThrows(BusinessException.class, () -> userService.register(dto));
    }

    @Test
    @DisplayName("登录成功")
    void testLogin_Success() {
        // Given
        UserLoginDTO dto = new UserLoginDTO();
        dto.setPhone("13800138000");
        dto.setPassword("abc123");

        User user = new User();
        user.setId(1L);
        user.setPhone("13800138000");
        user.setPassword("$2a$10$...");
        user.setNickname("张三");
        user.setStatus(0);

        when(userMapper.selectOne(any())).thenReturn(user);
        when(passwordEncoder.matches("abc123", "$2a$10$...")).thenReturn(true);
        when(jwtUtils.generateAccessToken(any(), any())).thenReturn("access_token_xxx");
        when(jwtUtils.generateRefreshToken(any(), any())).thenReturn("refresh_token_xxx");
        when(jwtUtils.getAccessTokenExpire()).thenReturn(1800L);

        // When
        LoginVO loginVO = userService.login(dto);

        // Then
        assertNotNull(loginVO);
        assertEquals(1L, loginVO.getUserId());
        assertEquals("张三", loginVO.getNickname());
        assertEquals("access_token_xxx", loginVO.getAccessToken());
    }

    @Test
    @DisplayName("登录失败 - 密码错误")
    void testLogin_WrongPassword() {
        // Given
        UserLoginDTO dto = new UserLoginDTO();
        dto.setPhone("13800138000");
        dto.setPassword("wrong");

        User user = new User();
        user.setPassword("$2a$10$...");
        user.setStatus(0);

        when(userMapper.selectOne(any())).thenReturn(user);
        when(passwordEncoder.matches("wrong", "$2a$10$...")).thenReturn(false);

        // When & Then
        assertThrows(BusinessException.class, () -> userService.login(dto));
    }
}
```
</details>

#### ❓ 面试官提问

<details>
<summary><b>点击展开面试问答</b></summary>

**Q1: 为什么密码要用BCrypt而不是MD5？**

> **答**：
> 1. **BCrypt自带盐值**：每次加密生成随机盐，相同密码产生不同密文
> 2. **计算速度慢**：BCrypt设计为计算密集型，暴力破解成本高
> 3. **MD5不安全**：MD5已被破解，彩虹表可快速反查
> 4. **BCrypt可调节**：可设置cost factor调节计算强度

**Q2: 验证码为什么存Redis而不是MySQL？**

> **答**：
> 1. **时效性**：验证码有5分钟有效期，Redis TTL天然支持
> 2. **性能**：验证码校验高频操作，Redis内存读写更快
> 3. **清理方便**：过期自动删除，无需额外清理逻辑
> 4. **避免数据库膨胀**：验证码是临时数据，不需要持久化

**Q3: 如何防止验证码被恶意请求？**

> **答**：
> 1. **频率限制**：同一手机号60秒内只能发送一次
> 2. **IP限制**：同一IP每天最多发送N次
> 3. **图形验证码**：发送前先验证图形验证码
> 4. **风控检测**：异常行为触发人机验证

</details>

#### 🔬 技术原理深挖

<details>
<summary><b>BCrypt加密原理</b></summary>

```
┌─────────────────────────────────────────────────────────────────────────────┐
│                       BCrypt加密原理                                         │
├─────────────────────────────────────────────────────────────────────────────┤
│                                                                             │
│  BCrypt密文格式:                                                             │
│  $2a$10$N9qo8uLOickgx2ZMRZoMyeIjZAgcfl7p92ldGxad68LJZdL17lhWy              │
│  │  │  │                     │                                             │
│  │  │  │                     └─ 31字符密文 (184位)                          │
│  │  │  └─ 22字符盐值                                                        │
│  │  └─ Cost Factor (10 = 2^10 = 1024次迭代)                                 │
│  └─ 算法版本 ($2a$)                                                         │
│                                                                             │
│  加密过程:                                                                   │
│  1. 生成随机盐值 (128位)                                                     │
│  2. 将盐值与密码组合                                                         │
│  3. 使用Blowfish算法加密 (2^cost次迭代)                                      │
│  4. 输出包含盐值的密文                                                       │
│                                                                             │
│  验证过程:                                                                   │
│  1. 从密文中提取盐值                                                         │
│  2. 使用相同盐值和cost加密输入密码                                           │
│  3. 比对密文是否一致                                                         │
│                                                                             │
│  Cost Factor选择:                                                            │
│  ┌────────┬──────────────┬──────────────────────┐                           │
│  │ Cost   │ 迭代次数      │ 单次耗时(现代CPU)     │                           │
│  ├────────┼──────────────┼──────────────────────┤                           │
│  │ 10     │ 1,024        │ ~100ms               │                           │
│  │ 12     │ 4,096        │ ~400ms               │                           │
│  │ 14     │ 16,384       │ ~1.6s                │                           │
│  └────────┴──────────────┴──────────────────────┘                           │
│  推荐使用cost=10，平衡安全性和性能                                            │
│                                                                             │
└─────────────────────────────────────────────────────────────────────────────┘
```
</details>

---

### 题目2：用户登录（JWT Token）

#### 💻 具体代码实现

<details>
<summary><b>📁 JwtUtils.java - JWT工具类</b></summary>

```java
package itcast.cloud.mall.common.util;

import io.jsonwebtoken.*;
import io.jsonwebtoken.security.Keys;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.stereotype.Component;

import javax.crypto.SecretKey;
import java.nio.charset.StandardCharsets;
import java.util.Date;
import java.util.HashMap;
import java.util.Map;

/**
 * JWT工具类
 * @author Yjson
 */
@Component
public class JwtUtils {

    @Value("${jwt.secret:mall-micro-cloud-secret-key-2024-very-long-key}")
    private String secret;

    @Value("${jwt.access-token-expire:1800}") // 30分钟
    private Long accessTokenExpire;

    @Value("${jwt.refresh-token-expire:604800}") // 7天
    private Long refreshTokenExpire;

    /**
     * 生成访问令牌
     */
    public String generateAccessToken(Long userId, String phone) {
        return generateToken(userId, phone, accessTokenExpire, "access");
    }

    /**
     * 生成刷新令牌
     */
    public String generateRefreshToken(Long userId, String phone) {
        return generateToken(userId, phone, refreshTokenExpire, "refresh");
    }

    /**
     * 生成JWT Token
     */
    private String generateToken(Long userId, String phone, Long expire, String type) {
        Map<String, Object> claims = new HashMap<>();
        claims.put("userId", userId);
        claims.put("phone", phone);
        claims.put("type", type);

        Date now = new Date();
        Date expiration = new Date(now.getTime() + expire * 1000);

        SecretKey key = Keys.hmacShaKeyFor(secret.getBytes(StandardCharsets.UTF_8));

        return Jwts.builder()
                .setClaims(claims)
                .setSubject(userId.toString())
                .setIssuedAt(now)
                .setExpiration(expiration)
                .setId(java.util.UUID.randomUUID().toString()) // JWT ID
                .signWith(key)
                .compact();
    }

    /**
     * 解析Token
     */
    public Claims parseToken(String token) {
        try {
            SecretKey key = Keys.hmacShaKeyFor(secret.getBytes(StandardCharsets.UTF_8));
            return Jwts.parserBuilder()
                    .setSigningKey(key)
                    .build()
                    .parseClaimsJws(token)
                    .getBody();
        } catch (ExpiredJwtException e) {
            throw new BusinessException("Token已过期");
        } catch (JwtException e) {
            throw new BusinessException("Token无效");
        }
    }

    /**
     * 从Token中获取用户ID
     */
    public Long getUserId(String token) {
        Claims claims = parseToken(token);
        return claims.get("userId", Long.class);
    }

    /**
     * 验证Token是否有效
     */
    public boolean validateToken(String token) {
        try {
            parseToken(token);
            return true;
        } catch (Exception e) {
            return false;
        }
    }

    /**
     * 获取Token剩余有效时间（秒）
     */
    public long getTokenRemainingTime(String token) {
        Claims claims = parseToken(token);
        Date expiration = claims.getExpiration();
        long remaining = (expiration.getTime() - System.currentTimeMillis()) / 1000;
        return Math.max(remaining, 0);
    }

    public Long getAccessTokenExpire() {
        return accessTokenExpire;
    }
}
```
</details>

<details>
<summary><b>📁 JwtAuthenticationFilter.java - JWT认证过滤器</b></summary>

```java
package itcast.cloud.mall.services.user.config;

import itcast.cloud.mall.common.util.JwtUtils;
import jakarta.servlet.FilterChain;
import jakarta.servlet.ServletException;
import jakarta.servlet.http.HttpServletRequest;
import jakarta.servlet.http.HttpServletResponse;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.security.authentication.UsernamePasswordAuthenticationToken;
import org.springframework.security.core.context.SecurityContextHolder;
import org.springframework.stereotype.Component;
import org.springframework.web.filter.OncePerRequestFilter;

import java.io.IOException;
import java.util.Collections;

/**
 * JWT认证过滤器
 * @author Yjson
 */
@Component
public class JwtAuthenticationFilter extends OncePerRequestFilter {

    @Autowired
    private JwtUtils jwtUtils;

    private static final String TOKEN_HEADER = "Authorization";
    private static final String TOKEN_PREFIX = "Bearer ";

    @Override
    protected void doFilterInternal(HttpServletRequest request,
                                     HttpServletResponse response,
                                     FilterChain filterChain)
            throws ServletException, IOException {

        // 1. 从请求头获取Token
        String authHeader = request.getHeader(TOKEN_HEADER);

        if (authHeader != null && authHeader.startsWith(TOKEN_PREFIX)) {
            String token = authHeader.substring(TOKEN_PREFIX.length());

            try {
                // 2. 解析Token
                if (jwtUtils.validateToken(token)) {
                    Long userId = jwtUtils.getUserId(token);

                    // 3. 设置认证信息到Security上下文
                    UsernamePasswordAuthenticationToken authentication =
                            new UsernamePasswordAuthenticationToken(
                                    userId, null, Collections.emptyList()
                            );

                    SecurityContextHolder.getContext().setAuthentication(authentication);
                }
            } catch (Exception e) {
                // Token无效，清空认证信息
                SecurityContextHolder.clearContext();
            }
        }

        filterChain.doFilter(request, response);
    }
}
```
</details>

<details>
<summary><b>📁 SecurityConfig.java - Spring Security配置</b></summary>

```java
package itcast.cloud.mall.services.user.config;

import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;
import org.springframework.security.config.annotation.method.configuration.EnableMethodSecurity;
import org.springframework.security.config.annotation.web.builders.HttpSecurity;
import org.springframework.security.config.annotation.web.configuration.EnableWebSecurity;
import org.springframework.security.config.http.SessionCreationPolicy;
import org.springframework.security.crypto.bcrypt.BCryptPasswordEncoder;
import org.springframework.security.web.SecurityFilterChain;
import org.springframework.security.web.authentication.UsernamePasswordAuthenticationFilter;

/**
 * Spring Security配置
 * @author Yjson
 */
@Configuration
@EnableWebSecurity
@EnableMethodSecurity
public class SecurityConfig {

    @Autowired
    private JwtAuthenticationFilter jwtAuthenticationFilter;

    @Bean
    public SecurityFilterChain filterChain(HttpSecurity http) throws Exception {
        http
            // 关闭CSRF（前后端分离）
            .csrf(csrf -> csrf.disable())

            // 无状态会话
            .sessionManagement(session ->
                session.sessionCreationPolicy(SessionCreationPolicy.STATELESS))

            // 请求权限配置
            .authorizeHttpRequests(auth -> auth
                // 公开接口
                .requestMatchers(
                    "/user/register",
                    "/user/login",
                    "/user/sms/send",
                    "/swagger-ui/**",
                    "/v3/api-docs/**",
                    "/doc.html"
                ).permitAll()
                // 需要用户权限
                .requestMatchers("/user/**").hasAuthority("ROLE_USER")
                // 其他请求需要认证
                .anyRequest().authenticated()
            )

            // 添加JWT过滤器
            .addFilterBefore(jwtAuthenticationFilter,
                    UsernamePasswordAuthenticationFilter.class);

        return http.build();
    }

    @Bean
    public BCryptPasswordEncoder passwordEncoder() {
        return new BCryptPasswordEncoder();
    }
}
```
</details>

---

### 题目3：Token刷新机制

#### 📝 用户故事

> 作为一个**用户**，我希望在Token过期后能自动刷新，不需要频繁重新登录。

#### 💻 具体代码实现

<details>
<summary><b>📁 Token刷新实现</b></summary>

```java
@Operation(summary = "刷新Token")
@PostMapping("/token/refresh")
public Result<LoginVO> refreshToken(@RequestParam String refreshToken) {
    LoginVO loginVO = userService.refreshToken(refreshToken);
    return Result.success(loginVO);
}

@Override
public LoginVO refreshToken(String refreshToken) {
    // 1. 解析RefreshToken
    Claims claims;
    try {
        claims = jwtUtils.parseToken(refreshToken);
    } catch (Exception e) {
        throw new BusinessException("刷新令牌无效或已过期");
    }

    // 2. 校验Token类型
    if (!"refresh".equals(claims.get("type"))) {
        throw new BusinessException("无效的刷新令牌");
    }

    Long userId = claims.get("userId", Long.class);
    String phone = claims.get("phone", String.class);

    // 3. 检查用户状态
    User user = userMapper.selectById(userId);
    if (user == null || user.getStatus() == 1) {
        throw new BusinessException("用户不存在或已被禁用");
    }

    // 4. 生成新的Token对
    String newAccessToken = jwtUtils.generateAccessToken(userId, phone);
    String newRefreshToken = jwtUtils.generateRefreshToken(userId, phone);

    // 5. 将旧RefreshToken加入黑名单
    addToBlacklist(refreshToken, jwtUtils.getTokenRemainingTime(refreshToken));

    // 6. 返回新Token
    LoginVO loginVO = new LoginVO();
    loginVO.setUserId(userId);
    loginVO.setAccessToken(newAccessToken);
    loginVO.setRefreshToken(newRefreshToken);
    loginVO.setExpiresIn(jwtUtils.getAccessTokenExpire());

    return loginVO;
}

/**
 * 将Token加入黑名单
 */
private void addToBlacklist(String token, long ttl) {
    if (ttl > 0) {
        redisTemplate.opsForValue().set(
            "token:blacklist:" + token,
            "1",
            ttl,
            TimeUnit.SECONDS
        );
    }
}
```
</details>

<details>
<summary><b>📁 黑名单校验增强</b></summary>

```java
/**
 * 增强JWT过滤器，增加黑名单校验
 */
@Component
public class JwtAuthenticationFilter extends OncePerRequestFilter {

    @Autowired
    private StringRedisTemplate redisTemplate;

    @Override
    protected void doFilterInternal(HttpServletRequest request,
                                     HttpServletResponse response,
                                     FilterChain filterChain)
            throws ServletException, IOException {

        String authHeader = request.getHeader(TOKEN_HEADER);

        if (authHeader != null && authHeader.startsWith(TOKEN_PREFIX)) {
            String token = authHeader.substring(TOKEN_PREFIX.length());

            // 检查Token是否在黑名单中
            String blacklisted = redisTemplate.opsForValue()
                    .get("token:blacklist:" + token);
            if (blacklisted != null) {
                response.setStatus(HttpServletResponse.SC_UNAUTHORIZED);
                return;
            }

            try {
                if (jwtUtils.validateToken(token)) {
                    Long userId = jwtUtils.getUserId(token);
                    UsernamePasswordAuthenticationToken authentication =
                            new UsernamePasswordAuthenticationToken(
                                    userId, null, Collections.emptyList()
                            );
                    SecurityContextHolder.getContext().setAuthentication(authentication);
                }
            } catch (Exception e) {
                SecurityContextHolder.clearContext();
            }
        }

        filterChain.doFilter(request, response);
    }
}
```
</details>

---

### 题目4-5：用户信息与收货地址

<details>
<summary><b>题目4：用户信息查询与修改</b></summary>

```java
@Operation(summary = "获取用户信息")
@GetMapping("/info")
@PreAuthorize("hasAuthority('ROLE_USER')")
public Result<UserVO> getUserInfo(@AuthenticationPrincipal Long userId) {
    return Result.success(userService.getUserInfo(userId));
}

@Operation(summary = "修改用户信息")
@PutMapping("/info")
@PreAuthorize("hasAuthority('ROLE_USER')")
public Result<Void> updateUserInfo(
        @AuthenticationPrincipal Long userId,
        @Valid @RequestBody UserUpdateDTO updateDTO) {

    userService.updateUserInfo(userId, updateDTO);
    return Result.success();
}

@Override
public void updateUserInfo(Long userId, UserUpdateDTO updateDTO) {
    User user = userMapper.selectById(userId);
    if (user == null) {
        throw new BusinessException("用户不存在");
    }

    // 只更新允许修改的字段
    if (updateDTO.getNickname() != null) {
        user.setNickname(updateDTO.getNickname());
    }
    if (updateDTO.getAvatar() != null) {
        user.setAvatar(updateDTO.getAvatar());
    }
    if (updateDTO.getGender() != null) {
        user.setGender(updateDTO.getGender());
    }
    if (updateDTO.getBirthday() != null) {
        user.setBirthday(updateDTO.getBirthday());
    }
    if (updateDTO.getEmail() != null) {
        user.setEmail(updateDTO.getEmail());
    }

    userMapper.updateById(user);
}
```
</details>

<details>
<summary><b>题目5：收货地址管理</b></summary>

```java
/**
 * 收货地址实体
 */
@Data
@TableName("user_address")
public class UserAddress implements Serializable {

    @TableId(type = IdType.AUTO)
    private Long id;

    @TableField("user_id")
    private Long userId;

    @TableField("receiver_name")
    private String receiverName;

    @TableField("receiver_phone")
    private String receiverPhone;

    @TableField("province")
    private String province;

    @TableField("city")
    private String city;

    @TableField("district")
    private String district;

    @TableField("detail")
    private String detail;

    @TableField("is_default")
    private Boolean isDefault;

    @TableField("post_code")
    private String postCode;

    @TableField(value = "create_time", fill = FieldFill.INSERT)
    private LocalDateTime createTime;

    @TableField(value = "update_time", fill = FieldFill.INSERT_UPDATE)
    private LocalDateTime updateTime;
}

/**
 * 收货地址服务
 */
@Service
public class AddressServiceImpl implements IAddressService {

    @Autowired
    private UserAddressMapper addressMapper;

    private static final int MAX_ADDRESS_COUNT = 20; // 最多20个地址

    @Override
    public List<AddressVO> listAddresses(Long userId) {
        List<UserAddress> addresses = addressMapper.selectList(
            new LambdaQueryWrapper<UserAddress>()
                .eq(UserAddress::getUserId, userId)
                .orderByDesc(UserAddress::getIsDefault)
                .orderByDesc(UserAddress::getUpdateTime)
        );

        return addresses.stream().map(this::convertToVO).collect(Collectors.toList());
    }

    @Override
    @Transactional
    public void addAddress(Long userId, AddressSaveDTO saveDTO) {
        // 1. 检查地址数量
        Long count = addressMapper.selectCount(
            new LambdaQueryWrapper<UserAddress>()
                .eq(UserAddress::getUserId, userId)
        );
        if (count >= MAX_ADDRESS_COUNT) {
            throw new BusinessException("收货地址最多20个");
        }

        // 2. 保存地址
        UserAddress address = new UserAddress();
        address.setUserId(userId);
        BeanUtils.copyProperties(saveDTO, address);

        // 3. 如果设置为默认地址，取消其他默认地址
        if (Boolean.TRUE.equals(saveDTO.getIsDefault())) {
            addressMapper.clearDefault(userId);
        }

        addressMapper.insert(address);
    }

    @Override
    @Transactional
    public void setDefault(Long userId, Long addressId) {
        // 1. 取消所有默认
        addressMapper.clearDefault(userId);

        // 2. 设置新的默认
        UserAddress address = new UserAddress();
        address.setId(addressId);
        address.setIsDefault(true);
        addressMapper.updateById(address);
    }
}
```
</details>

---

### 题目6-10：进阶场景实现

<details>
<summary><b>题目6：手机验证码发送与校验</b></summary>

```java
/**
 * 验证码服务（增强版）
 */
@Service
public class SmsCodeServiceImpl {

    @Autowired
    private StringRedisTemplate redisTemplate;

    private static final String SMS_CODE_PREFIX = "sms:code:";
    private static final String SMS_RATE_PREFIX = "sms:rate:";
    private static final String SMS_IP_PREFIX = "sms:ip:";
    private static final String SMS_DAILY_PREFIX = "sms:daily:";

    private static final int DAILY_MAX = 10; // 每天最多10条
    private static final int IP_MAX = 50; // 每IP每天最多50条

    /**
     * 发送验证码（带多重限制）
     */
    public void sendSmsCode(String phone, String clientIp) {
        // 1. 手机号频率限制（60秒）
        checkPhoneRate(phone);

        // 2. IP频率限制
        checkIpRate(clientIp);

        // 3. 手机号每日限制
        checkPhoneDaily(phone);

        // 4. IP每日限制
        checkIpDaily(clientIp);

        // 5. 生成并发送验证码
        String code = generateCode();
        sendSms(phone, code);

        // 6. 存储验证码
        storeCode(phone, code);

        // 7. 增加计数器
        incrementCounters(phone, clientIp);
    }

    private void checkPhoneRate(String phone) {
        String key = SMS_RATE_PREFIX + phone;
        if (Boolean.TRUE.equals(redisTemplate.hasKey(key))) {
            throw new BusinessException("验证码发送过于频繁，请60秒后再试");
        }
    }

    private void checkIpRate(String clientIp) {
        String key = SMS_RATE_PREFIX + "ip:" + clientIp;
        if (Boolean.TRUE.equals(redisTemplate.hasKey(key))) {
            throw new BusinessException("操作过于频繁，请稍后再试");
        }
    }

    private void checkPhoneDaily(String phone) {
        String key = SMS_DAILY_PREFIX + phone;
        String count = redisTemplate.opsForValue().get(key);
        if (count != null && Integer.parseInt(count) >= DAILY_MAX) {
            throw new BusinessException("今日验证码发送次数已达上限");
        }
    }

    private void checkIpDaily(String clientIp) {
        String key = SMS_DAILY_PREFIX + "ip:" + clientIp;
        String count = redisTemplate.opsForValue().get(key);
        if (count != null && Integer.parseInt(count) >= IP_MAX) {
            throw new BusinessException("操作次数已达上限");
        }
    }

    private void incrementCounters(String phone, String clientIp) {
        // 增加手机号每日计数
        redisTemplate.opsForValue().increment(SMS_DAILY_PREFIX + phone);
        redisTemplate.expire(SMS_DAILY_PREFIX + phone, getSecondsUntilMidnight(), TimeUnit.SECONDS);

        // 增加IP每日计数
        redisTemplate.opsForValue().increment(SMS_DAILY_PREFIX + "ip:" + clientIp);
        redisTemplate.expire(SMS_DAILY_PREFIX + "ip:" + clientIp, getSecondsUntilMidnight(), TimeUnit.SECONDS);
    }

    private long getSecondsUntilMidnight() {
        LocalDateTime now = LocalDateTime.now();
        LocalDateTime midnight = now.toLocalDate().plusDays(1).atStartOfDay();
        return ChronoUnit.SECONDS.between(now, midnight);
    }
}
```
</details>

<details>
<summary><b>题目7：密码加密与安全策略</b></summary>

```java
/**
 * 密码安全策略
 */
@Service
public class PasswordPolicyService {

    @Autowired
    private BCryptPasswordEncoder passwordEncoder;

    /**
     * 密码强度校验
     */
    public void validatePasswordStrength(String password) {
        if (password.length() < 6 || password.length() > 20) {
            throw new BusinessException("密码长度必须为6-20位");
        }

        int strength = 0;
        if (password.matches(".*[a-z].*")) strength++;
        if (password.matches(".*[A-Z].*")) strength++;
        if (password.matches(".*\\d.*")) strength++;
        if (password.matches(".*[!@#$%^&*()].*")) strength++;

        if (strength < 2) {
            throw new BusinessException("密码必须包含至少两种字符类型（大小写字母、数字、特殊字符）");
        }
    }

    /**
     * 修改密码
     */
    @Transactional
    public void changePassword(Long userId, String oldPassword, String newPassword) {
        // 1. 查询用户
        User user = userMapper.selectById(userId);

        // 2. 验证旧密码
        if (!passwordEncoder.matches(oldPassword, user.getPassword())) {
            throw new BusinessException("原密码错误");
        }

        // 3. 新密码强度校验
        validatePasswordStrength(newPassword);

        // 4. 新密码不能与旧密码相同
        if (passwordEncoder.matches(newPassword, user.getPassword())) {
            throw new BusinessException("新密码不能与原密码相同");
        }

        // 5. 更新密码
        user.setPassword(passwordEncoder.encode(newPassword));
        userMapper.updateById(user);

        // 6. 使所有Token失效
        invalidateAllTokens(userId);
    }

    /**
     * 重置密码（忘记密码）
     */
    @Transactional
    public void resetPassword(String phone, String smsCode, String newPassword) {
        // 1. 验证验证码
        String codeKey = "sms:code:" + phone;
        String cachedCode = redisTemplate.opsForValue().get(codeKey);
        if (cachedCode == null || !cachedCode.equals(smsCode)) {
            throw new BusinessException("验证码错误或已过期");
        }

        // 2. 查询用户
        User user = userMapper.selectOne(
            new LambdaQueryWrapper<User>().eq(User::getPhone, phone)
        );
        if (user == null) {
            throw new BusinessException("该手机号未注册");
        }

        // 3. 更新密码
        user.setPassword(passwordEncoder.encode(newPassword));
        userMapper.updateById(user);

        // 4. 清除验证码
        redisTemplate.delete(codeKey);

        // 5. 使所有Token失效
        invalidateAllTokens(user.getId());
    }
}
```
</details>

<details>
<summary><b>题目8-10：更多实现</b></summary>

**题目8：用户权限与角色管理**
- RBAC权限模型设计
- 角色-权限关联
- 接口级别权限控制

**题目9：第三方登录**
- OAuth2.0协议
- 微信/支付宝登录对接
- 账号绑定与解绑

**题目10：用户收藏管理**
- 收藏商品列表
- 收藏夹管理
- 收藏商品状态同步

</details>

---

### 题目11-20：复杂场景与优化

<details>
<summary><b>题目11：单点登录（SSO）</b></summary>

```
┌─────────────────────────────────────────────────────────────────────────────┐
│                        SSO单点登录架构                                        │
├─────────────────────────────────────────────────────────────────────────────┤
│                                                                             │
│                        ┌─────────────────────┐                             │
│                        │    SSO认证中心       │                             │
│                        │   (sso.mall.com)    │                             │
│                        └──────────┬──────────┘                             │
│                                   │                                         │
│              ┌────────────────────┼────────────────────┐                    │
│              │                    │                    │                    │
│              ▼                    ▼                    ▼                    │
│     ┌──────────────┐    ┌──────────────┐    ┌──────────────┐              │
│     │  商城前台     │    │  商家后台     │    │  管理后台     │              │
│     │ (mall.com)   │    │ (seller.com) │    │ (admin.com)  │              │
│     └──────────────┘    └──────────────┘    └──────────────┘              │
│                                                                             │
│  登录流程:                                                                   │
│  1. 用户访问 mall.com，未登录跳转到 sso.mall.com                             │
│  2. 用户在SSO中心登录成功，生成全局Session                                    │
│  3. SSO中心生成ST(Service Ticket)重定向回 mall.com                           │
│  4. mall.com用ST向SSO验证，获取用户信息                                       │
│  5. 用户访问 seller.com，已登录直接跳转                                      │
│                                                                             │
└─────────────────────────────────────────────────────────────────────────────┘
```

```java
/**
 * SSO认证服务
 */
@Service
public class SsoAuthService {

    @Autowired
    private StringRedisTemplate redisTemplate;

    private static final String TGT_PREFIX = "sso:tgt:";   // Ticket Granting Ticket
    private static final String ST_PREFIX = "sso:st:";     // Service Ticket

    /**
     * SSO登录 - 生成TGT
     */
    public String generateTGT(Long userId) {
        String tgt = UUID.randomUUID().toString().replace("-", "");
        String key = TGT_PREFIX + tgt;

        // 存储用户信息
        redisTemplate.opsForValue().set(key, userId.toString(), 30, TimeUnit.MINUTES);

        return tgt;
    }

    /**
     * 生成ST（Service Ticket）
     */
    public String generateST(String tgt, String serviceUrl) {
        // 1. 验证TGT
        String key = TGT_PREFIX + tgt;
        String userId = redisTemplate.opsForValue().get(key);
        if (userId == null) {
            throw new BusinessException("TGT无效或已过期");
        }

        // 2. 生成ST
        String st = UUID.randomUUID().toString().replace("-", "");
        String stKey = ST_PREFIX + st;

        // 3. 存储ST（包含用户ID和服务URL）
        Map<String, String> stInfo = new HashMap<>();
        stInfo.put("userId", userId);
        stInfo.put("service", serviceUrl);

        redisTemplate.opsForValue().set(stKey, JSON.toJSONString(stInfo), 5, TimeUnit.MINUTES);

        return st;
    }

    /**
     * 验证ST并返回用户信息
     */
    public Long validateST(String st, String serviceUrl) {
        String stKey = ST_PREFIX + st;
        String stInfoJson = redisTemplate.opsForValue().get(stKey);

        if (stInfoJson == null) {
            throw new BusinessException("ST无效或已过期");
        }

        Map<String, String> stInfo = JSON.parseObject(stInfoJson, Map.class);

        // 验证服务URL
        if (!serviceUrl.equals(stInfo.get("service"))) {
            throw new BusinessException("ST与服务不匹配");
        }

        // 删除ST（一次性使用）
        redisTemplate.delete(stKey);

        return Long.parseLong(stInfo.get("userId"));
    }
}
```
</details>

<details>
<summary><b>题目12-15：更多场景实现</b></summary>

**题目12：用户行为记录与审计**
```java
/**
 * 用户操作日志
 */
@Aspect
@Component
public class UserOperationLogAspect {

    @Autowired
    private OperationLogMapper logMapper;

    @Around("@annotation(operationLog)")
    public Object around(ProceedingJoinPoint point, OperationLog operationLog) throws Throwable {
        long start = System.currentTimeMillis();
        Object result = point.proceed();
        long cost = System.currentTimeMillis() - start;

        // 异步保存日志
        saveLog(point, operationLog, cost);

        return result;
    }
}
```

**题目13：用户积分系统**
- 积分获取规则（注册、下单、评价）
- 积分消费（抵扣、兑换）
- 积分过期策略

**题目14：用户等级与会员体系**
- 等级划分（普通、银卡、金卡、钻石）
- 升级条件（消费金额、次数）
- 等级权益（折扣、免邮、专属客服）

**题目15：用户风控与黑名单**
- 异常行为检测
- 黑名单管理
- 风险评分

</details>

<details>
<summary><b>题目16：登录限流与防暴力破解</b></summary>

```java
/**
 * 登录限流服务
 */
@Service
public class LoginRateLimitService {

    @Autowired
    private StringRedisTemplate redisTemplate;

    private static final String LOGIN_FAIL_PREFIX = "login:fail:";
    private static final String LOGIN_LOCK_PREFIX = "login:lock:";
    private static final int MAX_FAIL_COUNT = 5;    // 最大失败次数
    private static final int LOCK_DURATION = 30;     // 锁定30分钟

    /**
     * 登录失败处理
     */
    public void handleLoginFail(String phone, String ip) {
        // 1. 增加失败计数
        String failKey = LOGIN_FAIL_PREFIX + phone;
        Long failCount = redisTemplate.opsForValue().increment(failKey);

        // 2. 设置过期时间（30分钟窗口）
        if (failCount == 1) {
            redisTemplate.expire(failKey, LOCK_DURATION, TimeUnit.MINUTES);
        }

        // 3. 达到最大失败次数，锁定账号
        if (failCount >= MAX_FAIL_COUNT) {
            String lockKey = LOGIN_LOCK_PREFIX + phone;
            redisTemplate.opsForValue().set(lockKey, "1", LOCK_DURATION, TimeUnit.MINUTES);

            // 发送告警通知
            alertService.sendAlert("账号锁定告警", "手机号 " + phone + " 因多次登录失败被锁定");
        }
    }

    /**
     * 检查是否被锁定
     */
    public void checkLoginLock(String phone) {
        String lockKey = LOGIN_LOCK_PREFIX + phone;
        if (Boolean.TRUE.equals(redisTemplate.hasKey(lockKey))) {
            Long ttl = redisTemplate.getExpire(lockKey);
            throw new BusinessException("账号已被锁定，请" + ttl / 60 + "分钟后再试");
        }
    }

    /**
     * 登录成功，清除失败记录
     */
    public void handleLoginSuccess(String phone) {
        redisTemplate.delete(LOGIN_FAIL_PREFIX + phone);
        redisTemplate.delete(LOGIN_LOCK_PREFIX + phone);
    }
}
```
</details>

<details>
<summary><b>题目17：Token被盗用检测</b></summary>

```java
/**
 * Token安全检测
 */
@Service
public class TokenSecurityService {

    @Autowired
    private StringRedisTemplate redisTemplate;

    /**
     * 检测Token是否异常
     */
    public boolean isTokenAbnormal(Long userId, String token, String requestIp) {
        // 1. 获取用户最近使用的IP
        String lastIpKey = "user:last_ip:" + userId;
        String lastIp = redisTemplate.opsForValue().get(lastIpKey);

        // 2. IP变化检测
        if (lastIp != null && !lastIp.equals(requestIp)) {
            // IP发生变化，可能是Token被盗
            log.warn("用户 {} Token IP变化: {} -> {}", userId, lastIp, requestIp);

            // 通知用户
            notifyService.sendSecurityAlert(userId, "您的账号在异地登录");

            return true;
        }

        // 3. 更新最后IP
        redisTemplate.opsForValue().set(lastIpKey, requestIp, 1, TimeUnit.HOURS);

        return false;
    }

    /**
     * 设备指纹检测
     */
    public boolean isDeviceChanged(Long userId, String deviceFingerprint) {
        String deviceKey = "user:device:" + userId;
        String storedFingerprint = redisTemplate.opsForValue().get(deviceKey);

        if (storedFingerprint != null && !storedFingerprint.equals(deviceFingerprint)) {
            // 设备变化
            return true;
        }

        redisTemplate.opsForValue().set(deviceKey, deviceFingerprint, 7, TimeUnit.DAYS);
        return false;
    }
}
```
</details>

<details>
<summary><b>题目18-20：优化与扩展场景</b></summary>

**题目18：用户数据缓存策略**
```java
/**
 * 用户信息缓存
 */
@Service
public class UserCacheService {

    @Autowired
    private StringRedisTemplate redisTemplate;

    @Autowired
    private UserMapper userMapper;

    private static final String USER_CACHE_PREFIX = "user:info:";
    private static final long CACHE_EXPIRE = 30; // 30分钟

    /**
     * 获取用户信息（带缓存）
     */
    public User getUserWithCache(Long userId) {
        String key = USER_CACHE_PREFIX + userId;

        // 1. 尝试从缓存获取
        String cached = redisTemplate.opsForValue().get(key);
        if (cached != null) {
            return JSON.parseObject(cached, User.class);
        }

        // 2. 从数据库查询
        User user = userMapper.selectById(userId);
        if (user != null) {
            // 3. 写入缓存
            redisTemplate.opsForValue().set(key, JSON.toJSONString(user),
                    CACHE_EXPIRE, TimeUnit.MINUTES);
        }

        return user;
    }

    /**
     * 更新用户信息（清除缓存）
     */
    public void updateUserWithCacheEvict(User user) {
        userMapper.updateById(user);
        redisTemplate.delete(USER_CACHE_PREFIX + user.getId());
    }
}
```

**题目19：用户数据分库分表**
```
分库分表策略：
- 按user_id取模分库（4库）
- 每库按user_id取模分表（16表）
- 路由算法：db_index = user_id % 4, table_index = user_id % 16

使用ShardingSphere实现：
spring.shardingsphere.rules.sharding.tables.user_info:
  actual-data-nodes: ds$->{0..3}.user_info_$->{0..15}
  database-strategy:
    standard:
      sharding-column: user_id
      sharding-algorithm-name: db-inline
  table-strategy:
    standard:
      sharding-column: user_id
      sharding-algorithm-name: table-inline
```

**题目20：用户画像与推荐**
- 用户标签体系
- 行为数据采集
- 推荐算法集成

</details>

---

## 附录

### A. 核心数据库设计

```sql
-- 用户表
CREATE TABLE `user_info` (
  `id` bigint NOT NULL,
  `phone` varchar(11) NOT NULL COMMENT '手机号',
  `password` varchar(100) NOT NULL COMMENT '密码（BCrypt加密）',
  `nickname` varchar(50) DEFAULT NULL COMMENT '昵称',
  `avatar` varchar(255) DEFAULT NULL COMMENT '头像URL',
  `gender` tinyint DEFAULT '0' COMMENT '0-未知 1-男 2-女',
  `birthday` datetime DEFAULT NULL COMMENT '生日',
  `email` varchar(100) DEFAULT NULL COMMENT '邮箱',
  `status` tinyint DEFAULT '0' COMMENT '0-正常 1-禁用',
  `last_login_time` datetime DEFAULT NULL COMMENT '最后登录时间',
  `last_login_ip` varchar(50) DEFAULT NULL COMMENT '最后登录IP',
  `create_time` datetime DEFAULT CURRENT_TIMESTAMP,
  `update_time` datetime DEFAULT CURRENT_TIMESTAMP ON UPDATE CURRENT_TIMESTAMP,
  `deleted` tinyint DEFAULT '0',
  PRIMARY KEY (`id`),
  UNIQUE KEY `uk_phone` (`phone`)
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4 COMMENT='用户表';

-- 收货地址表
CREATE TABLE `user_address` (
  `id` bigint NOT NULL AUTO_INCREMENT,
  `user_id` bigint NOT NULL,
  `receiver_name` varchar(50) NOT NULL,
  `receiver_phone` varchar(20) NOT NULL,
  `province` varchar(50) NOT NULL,
  `city` varchar(50) NOT NULL,
  `district` varchar(50) NOT NULL,
  `detail` varchar(255) NOT NULL,
  `is_default` tinyint(1) DEFAULT '0',
  `post_code` varchar(10) DEFAULT NULL,
  `create_time` datetime DEFAULT CURRENT_TIMESTAMP,
  `update_time` datetime DEFAULT CURRENT_TIMESTAMP ON UPDATE CURRENT_TIMESTAMP,
  PRIMARY KEY (`id`),
  KEY `idx_user_id` (`user_id`)
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4 COMMENT='收货地址表';
```

### B. Redis Key设计规范

| Key Pattern | 说明 | 过期时间 |
|-------------|------|----------|
| `sms:code:{phone}` | 短信验证码 | 5分钟 |
| `sms:rate:{phone}` | 发送频率限制 | 60秒 |
| `sms:daily:{phone}` | 每日发送限制 | 到当天结束 |
| `user:info:{userId}` | 用户信息缓存 | 30分钟 |
| `token:blacklist:{token}` | Token黑名单 | Token剩余时间 |
| `login:fail:{phone}` | 登录失败计数 | 30分钟 |
| `login:lock:{phone}` | 登录锁定 | 30分钟 |
| `sso:tgt:{tgt}` | SSO TGT | 30分钟 |
| `sso:st:{st}` | SSO ST | 5分钟 |

### C. 安全最佳实践

<details>
<summary><b>安全清单</b></summary>

1. **密码安全**
   - 使用BCrypt加密存储
   - 密码强度校验
   - 密码修改需验证旧密码

2. **Token安全**
   - AccessToken短期有效（30分钟）
   - RefreshToken长期有效（7天）
   - Token黑名单机制
   - HTTPS传输

3. **接口安全**
   - 验证码防刷机制
   - 登录限流
   - IP异常检测
   - 接口权限控制

4. **数据安全**
   - 手机号脱敏展示
   - 敏感数据加密
   - 操作日志审计

</details>

---

## 参考资料

- [Spring Security官方文档](https://spring.io/projects/spring-security)
- [JWT官方文档](https://jwt.io/)
- [BCrypt算法说明](https://en.wikipedia.org/wiki/Bcrypt)
- [OAuth2.0协议](https://oauth.net/2/)
- [CAS单点登录](https://apereo.github.io/cas/)

---

*文档版本: v1.0*
*最后更新: 2026-06-17*
