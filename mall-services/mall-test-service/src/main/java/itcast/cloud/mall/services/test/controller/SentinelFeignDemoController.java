package itcast.cloud.mall.services.test.controller;

import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.tags.Tag;
import itcast.cloud.mall.api.user.ShippingAddressFeignClient;
import itcast.cloud.mall.api.user.dto.ShippingAddressDTO;
import itcast.cloud.mall.common.util.JsonUtils;
import itcast.cloud.mall.common.vo.Result;
import lombok.extern.slf4j.Slf4j;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

import java.util.Collections;
import java.util.List;

/**
 * 场景 5: Sentinel Feign 远程调用熔断降级演示
 *
 * 测试方法:
 * 1. 正常测试（mall-user-service 在线）:
 *    GET http://localhost:9000/api/test/sentinel-feign/address/116
 *    → 正常返回用户地址列表
 *
 * 2. 降级测试（停止 mall-user-service）:
 *    GET http://localhost:9000/api/test/sentinel-feign/address/116
 *    → 返回降级兜底数据: "地址服务暂不可用，请稍后重试"
 *
 * 3. 配合 Sentinel Dashboard 限流:
 *    在控制台为 "listByUserId" 资源配置 QPS=1
 *    → 快速刷新触发限流 + 降级
 *
 * 架构说明:
 * - 直接注入 mall-api 模块的 ShippingAddressFeignClient（已配置 fallbackFactory）
 * - 不需要 mall-test-service 自己再定义 Feign 接口
 * - Feign 客户端和降级逻辑统一在 mall-api 中管理
 */
@Slf4j
@Tag(name = "Sentinel Feign 熔断演示")
@RestController
@RequestMapping("/sentinel-feign")
public class SentinelFeignDemoController {

    @Autowired
    private ShippingAddressFeignClient shippingAddressFeignClient;

    @Operation(summary = "场景5: Feign 远程调用熔断降级 — 查询用户地址")
    @GetMapping("/address/{userId}")
    public List<ShippingAddressDTO> getAddress(
            @PathVariable String userId) {
        log.info("【Sentinel Feign】查询用户地址: userId={}", userId);

        Result<List<ShippingAddressDTO>> result = shippingAddressFeignClient.listByUserId(userId);

        if (result == null || result.getData() == null) {
            return Collections.emptyList();
        }
        // 注意: result.getData() 运行时可能是 ArrayList<LinkedHashMap>
        // 因为 Feign 反序列化后需要 JSON 转换
        return JsonUtils.toList(JsonUtils.toJson(result.getData()), ShippingAddressDTO.class);
    }
}
