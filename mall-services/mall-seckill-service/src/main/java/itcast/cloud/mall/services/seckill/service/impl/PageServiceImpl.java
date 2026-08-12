package itcast.cloud.mall.services.seckill.service.impl;

import itcast.cloud.mall.api.seckill.dto.SeckillActivityDTO;
import itcast.cloud.mall.api.seckill.dto.SeckillGoodsDTO;
import itcast.cloud.mall.services.seckill.service.IPageService;
import itcast.cloud.mall.services.seckill.service.ISeckillActivityService;
import itcast.cloud.mall.services.seckill.service.ISeckillGoodsService;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.data.redis.core.RedisTemplate;
import org.springframework.stereotype.Service;
import org.thymeleaf.TemplateEngine;
import org.thymeleaf.context.Context;

import java.io.File;
import java.io.PrintWriter;
import java.util.ArrayList;
import java.util.List;
import java.util.concurrent.TimeUnit;
import java.util.stream.Collectors;

/**
 * @author Yjson
 * @date 2026/8/12 11:27
 */
@Service
public class PageServiceImpl implements IPageService {
    @Value("${file.path}")
    private String path;
    @Autowired
    private ISeckillGoodsService seckillGoodsService;
    @Autowired
    private TemplateEngine templateEngine;

    @Override
    public List<String> generateProductTemplate(Integer activityId) throws Exception {
        // 1.创建 Thymeleaf 模版的上下文对象
        Context context = new Context();
        // 2.设置模版数据
        // 2.1 获取活动商品详情数据
        List<SeckillGoodsDTO> list = seckillGoodsService.listByActivityId(activityId);
        // 2.2 添加数据
        // 存储生成的静态页面的URL
        List<String> urls = new ArrayList<>();
        // 确保目标目录存在
        File dir = new File(path);
        if (!dir.exists() && !dir.mkdirs()) {
            throw new IllegalStateException("创建静态页面目录失败: " + path);
        }
        for (SeckillGoodsDTO data : list) {
            context.setVariable("product",data);
            // 3.指定静态页面保存路径和名称（以activityId-skuId命名）
            String fileName = activityId + "-" + data.getSkuId() + ".html";
            File file = new File(dir, fileName);
            // 使用 try-with-resources 确保流关闭
            try (PrintWriter pw = new PrintWriter(file, "UTF-8")) {
                // 4.静态页面生成
                templateEngine.process("seckill-item-template", context, pw);
            }
            urls.add(file.getAbsolutePath());
        }
        return urls;
    }


}
