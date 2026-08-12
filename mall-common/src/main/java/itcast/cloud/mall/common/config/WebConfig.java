package itcast.cloud.mall.common.config;

import itcast.cloud.mall.common.interceptor.AuthorizationInterceptor;
import itcast.cloud.mall.common.interceptor.LoginInterceptor;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.context.annotation.Configuration;
import org.springframework.web.servlet.config.annotation.CorsRegistry;
import org.springframework.web.servlet.config.annotation.InterceptorRegistry;
import org.springframework.web.servlet.config.annotation.WebMvcConfigurer;

@Configuration
public class WebConfig implements WebMvcConfigurer {

   /* @Autowired
    private LoginInterceptor loginInterceptor;*/

    @Autowired
    private AuthorizationInterceptor authorizationInterceptor;
    /**
     * 注册拦截器，可以注册多个拦截器
     * @param registry
     */
    @Override
    public void addInterceptors(InterceptorRegistry registry) {
       /* registry.addInterceptor(loginInterceptor)
                .addPathPatterns("/**") // 拦截所有地址（需要登录就能访问）
                // 放行swagger（不需要登录就能访问）
                .excludePathPatterns("/swagger-ui/**", "/v3/api-docs/**", "/doc.html", "/webjars/**")
                // 放行接口（不需要登录就能访问）
                .excludePathPatterns("/login","/user/userInfo/register","/product/**","/test/**");*/

        registry.addInterceptor(authorizationInterceptor)
                .addPathPatterns("/**") // 拦截所有地址（需要登录就能访问）
                // 放行swagger（不需要登录就能访问）
                .excludePathPatterns("/swagger-ui/**", "/v3/api-docs/**", "/doc.html", "/webjars/**")
                // 放行接口（不需要登录就能访问）
                .excludePathPatterns("/user/login","/user/userInfo/register",
                        "/product/**","category/**","/brand/**",
                        "/page/**","/th/**","/feign/**","/connect/**","/test/**",
                        "/order/**",  // 订单测试接口，经过网关鉴权即可
                        "/product2/**",  // 商品测试接口，经过网关鉴权即可
                        "/oss/**","/skuInfo/**","/search/importAll");  // OSS 文件上传下载等接口，经过网关鉴权即可
    }

    // ===== CORS 配置已统一由 Gateway 处理 =====
    // 注意：Gateway 和微服务端不能同时配置 CORS，否则会出现
    // "Access-Control-Allow-Origin header contains multiple values" 错误
    // 如果需要在微服务端单独开启 CORS（如调试时不经过网关），请确保 Gateway 的 globalcors 关闭
    // @Override
    // public void addCorsMappings(CorsRegistry registry) {
    //     registry.addMapping("/**")
    //             .allowCredentials(true)
    //             .allowedOriginPatterns("*")
    //             .allowedMethods("GET","POST","PUT","DELETE","OPTIONS")
    //             .maxAge(3600)
    //             .allowedHeaders("*")
    //             .exposedHeaders("*");
    // }
}