package itcast.cloud.mall.services.es.service;

import itcast.cloud.mall.api.es.dto.SkuInfoDTO;

import java.util.List;

public interface ISkuInfoService {
    void saveAll();

    void save(SkuInfoDTO skuInfoDTO);

    void  deleteById (String id);

    void updateById (SkuInfoDTO skuInfoDTO);

    SkuInfoDTO findById (String id);

    List<SkuInfoDTO> findByCategoryId (Long categoryId);

    List<SkuInfoDTO> findByPriceBetween(Double min, Double max);

}
