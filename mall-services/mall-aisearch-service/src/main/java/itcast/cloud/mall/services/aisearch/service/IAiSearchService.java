package itcast.cloud.mall.services.aisearch.service;

import itcast.cloud.mall.api.aisearch.dto.ProductRecommendDTO;
import itcast.cloud.mall.api.aisearch.dto.SearchConditionDTO;

public interface IAiSearchService {
    /**
     * 智能搜索
     * @param query
     * @param threadId
     * @return
     */
    ProductRecommendDTO recommend(String query, String threadId);
    /**
     * 智能拆解
     * @param query
     * @return
     */
    SearchConditionDTO extract(String query);
}
