package itcast.cloud.mall.services.product.controller;

import org.springframework.stereotype.Controller;
import org.springframework.ui.ModelMap;
import org.springframework.web.bind.annotation.GetMapping;

/**
 * @author Yjson
 * @date 2026/6/23 23:33
 */
@Controller
public class ThymeleafController {
    @GetMapping("/th/demo")
    public String demo(ModelMap model){
        // 用于封装模板引擎的数据
        model.put("name","张三");
        model.put("age",18);
        // 跳转到demo.html
        return "demo";
    }
}
