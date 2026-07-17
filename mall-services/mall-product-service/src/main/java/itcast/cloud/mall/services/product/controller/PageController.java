package itcast.cloud.mall.services.product.controller;

import itcast.cloud.mall.api.product.dto.ProductDetailDTO;
import itcast.cloud.mall.services.product.service.IPageService;
import itcast.cloud.mall.services.product.service.IProductService;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;
import org.thymeleaf.TemplateEngine;
import org.thymeleaf.context.Context;

import java.io.File;
import java.io.PrintWriter;
import java.util.HashMap;
import java.util.Map;

/**
 * @author Yjson
 * @date 2026/6/23 23:37
 */
@RestController
@RequestMapping("/product/page")
public class PageController {
   /* @Autowired
    private IProductService productService;
    @Value("${file.path}")
    private String path ;
    @Autowired
    private TemplateEngine templateEngine;
    @GetMapping("/generate/{spuId}")
    public String generateProductTemplate(@PathVariable Long spuId) throws Exception {
        Map<String,Object> model = new HashMap<>();
        // 1 创建Thymeleaf模版的上下文对象
        Context context = new Context();
        // 2 设置模板数据
        // 2.1 获取商品详情数据
        ProductDetailDTO data = productService.getBySpuId(spuId);
        // 2.2 添加数据
        model.put("productDetail",data);
        context.setVariables(model);
        // 3 指定静态页面保存路径和名称（以spuId命名）
        String fileName = spuId + ".html";
        File file = new File(path,fileName);
        PrintWriter printWriter = new PrintWriter( file, "UTF-8");
        // 4 静态页面生成
        templateEngine.process("item-template",context,printWriter);
        printWriter.flush();
        printWriter.close();
        return path  + "/" + spuId + ".html";
    }*/

    @Autowired
    private IPageService pageService;
    @GetMapping("/generate/{spuId}")
    public String generateProductTemplate(@PathVariable Long spuId) throws Exception {
        String url = pageService.generateProductTemplate(spuId);
        return url;
    }
}
