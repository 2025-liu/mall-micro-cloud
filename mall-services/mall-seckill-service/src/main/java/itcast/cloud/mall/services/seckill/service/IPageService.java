package itcast.cloud.mall.services.seckill.service;

import itcast.cloud.mall.api.seckill.dto.SeckillGoodsDTO;

import java.util.List;

public interface IPageService {
    List<String> generateProductTemplate(Integer activityId) throws Exception;

}
