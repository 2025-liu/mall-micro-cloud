package itcast.cloud.mall.services.aisearch.controller;

import itcast.cloud.mall.api.aisearch.dto.ProductRecommendDTO;
import itcast.cloud.mall.api.aisearch.dto.SearchConditionDTO;
import itcast.cloud.mall.common.vo.Result;
import itcast.cloud.mall.services.aisearch.service.IAiSearchService;
import lombok.RequiredArgsConstructor;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

@RestController
@RequestMapping("/search")
@RequiredArgsConstructor
public class AiSearchController {
    @Autowired
    private IAiSearchService aiSearchService;

    @GetMapping("/recommend")
    public Result<ProductRecommendDTO> recommend(String query, String threadId){
        ProductRecommendDTO dto = aiSearchService.recommend(query, threadId);
        return Result.success(dto);
    }
    @GetMapping("/extract")
    public Result<SearchConditionDTO> extract(String query){
        SearchConditionDTO dto = aiSearchService.extract(query);
        return Result.success(dto);
    }
}
