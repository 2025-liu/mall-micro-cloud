package itcast.cloud.mall.services.test.service.impl;

import com.alibaba.csp.sentinel.annotation.SentinelResource;
import itcast.cloud.mall.services.test.service.IProductService;
import lombok.extern.slf4j.Slf4j;
import org.springframework.stereotype.Service;

/**
 * @author Yjson
 * @date 2026/7/22 10:46
 */
@Slf4j
@Service
public class ProductServiceImpl implements IProductService {

    @SentinelResource("stockCheck") // ★ 关键：将方法注册为 Sentinel 资源
    @Override
    public void stockCheck(String type) {
        log.info("库存校验：{}", type);
    }
}
