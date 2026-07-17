package itcast.cloud.mall.services.product.service;

public interface IPageService {
    /**
     * 生成静态页面
     * @param spuId
     * @return
     */
    String generateProductTemplate(Long spuId) throws Exception;
}