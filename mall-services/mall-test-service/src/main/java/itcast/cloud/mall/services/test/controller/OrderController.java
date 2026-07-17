package itcast.cloud.mall.services.test.controller;

import lombok.extern.slf4j.Slf4j;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

@Slf4j
@RestController
@RequestMapping("/order")
public class OrderController {

    @GetMapping("/query")
    public String queryInfo() {
        log.info("查询订单数据");
        return "正常查询订单数据";
    }
}