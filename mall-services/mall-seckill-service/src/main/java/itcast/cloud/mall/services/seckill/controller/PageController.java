package itcast.cloud.mall.services.seckill.controller;

import itcast.cloud.mall.common.vo.Result;
import itcast.cloud.mall.services.seckill.service.IPageService;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

import java.util.List;

/**
 * @author Yjson
 * @date 2026/8/12 11:37
 */
@RestController
@RequestMapping("/page")
public class PageController {

    @Autowired
    private IPageService pageService;

    @GetMapping("/generate/{activityId}")
    public Result<List<String>> generateProductTemplate(@PathVariable Integer activityId) throws Exception {
        List<String> urls = pageService.generateProductTemplate(activityId);
        return Result.success(urls);
    }

}
