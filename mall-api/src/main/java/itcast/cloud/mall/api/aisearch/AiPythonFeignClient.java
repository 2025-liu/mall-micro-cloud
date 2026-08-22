package itcast.cloud.mall.api.aisearch;

import itcast.cloud.mall.common.vo.Result;
import org.springframework.cloud.openfeign.FeignClient;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.RequestParam;

/**
 * @author Yjson
 * @date 2026/8/21 21:54
 */
@FeignClient(contextId = "ai-python-feign",name = "python-ai-server",
url = "http://127.0.0.1:9010") // TODO 后续将当前硬编码更新
public interface AiPythonFeignClient {

    /**
     * 调用python智能搜索接口 /api/v1/recommend
     */
    @GetMapping("/api/v1/recommend")
    Result recommend(@RequestParam("query") String query,
                     @RequestParam("thread_id") String threadId);

    /**
     * 调用python商品查询条件智能拆解接口 /api/v1/extract
     */
    @GetMapping("/api/v1/extract")
    Result extract(@RequestParam("query") String query);

}
