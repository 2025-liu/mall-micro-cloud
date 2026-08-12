package itcast.cloud.mall.services.es.service.impl;

import itcast.cloud.mall.api.product.SkuInfoFeignClient;
import itcast.cloud.mall.api.es.dto.SkuInfoDTO;
import itcast.cloud.mall.common.constant.ResultCodeEnum;
import itcast.cloud.mall.common.exception.BusinessException;
import itcast.cloud.mall.common.util.JsonUtils;
import itcast.cloud.mall.common.vo.Result;
import itcast.cloud.mall.services.es.domain.entity.SkuInfo;
import itcast.cloud.mall.services.es.domain.mapper.SkuInfoMapper;
import itcast.cloud.mall.services.es.service.ISkuInfoService;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.stereotype.Service;

import java.util.List;
import java.util.Optional;

@Service
public class SkuInfoServiceImpl implements ISkuInfoService {
    @Autowired
    private SkuInfoMapper skuInfoMapper;
    @Autowired
    private SkuInfoFeignClient skuInfoFeignClient;
    @Override
    public void saveAll() {
        Result<List<SkuInfoDTO>> result = skuInfoFeignClient.listAll();
        if(!ResultCodeEnum.SUCCESS.getCode().equals(result.getCode())){
            throw  new BusinessException(result.getCode(),result.getMsg());
        }
        List<SkuInfo> skuInfo = JsonUtils.toList(JsonUtils.toJson(result.getData()), SkuInfo.class);
        skuInfoMapper.saveAll(skuInfo);
    }

    @Override
    public void save(SkuInfoDTO skuInfoDTO) {
        SkuInfo skuInfo = JsonUtils.toObj(JsonUtils.toJson(skuInfoDTO), SkuInfo.class);
        skuInfoMapper.save(skuInfo);
    }

    @Override
    public void deleteById(String id) {
        skuInfoMapper.deleteById(id);
    }

    @Override
    public void updateById(SkuInfoDTO skuInfoDTO) {
        SkuInfo skuInfo = JsonUtils.toObj(JsonUtils.toJson(skuInfoDTO), SkuInfo.class);
        skuInfoMapper.deleteById(skuInfo.getId());
        skuInfoMapper.save(skuInfo);
    }

    @Override
    public SkuInfoDTO findById(String id) {
        Optional<SkuInfo> optional = skuInfoMapper.findById(id);
        if(!optional.isPresent()){
            return null;
        }
        SkuInfoDTO skuInfoDTO = JsonUtils.toObj(JsonUtils.toJson(optional.get()), SkuInfoDTO.class);
        return skuInfoDTO;
    }

    @Override
    public List<SkuInfoDTO> findByCategoryId(Long categoryId) {
        List<SkuInfo> skuInfoList = skuInfoMapper.findByCategoryId(categoryId);
        List<SkuInfoDTO> skuInfoDTOList = JsonUtils.toList(JsonUtils.toJson(skuInfoList), SkuInfoDTO.class);
        return skuInfoDTOList;
    }

    @Override
    public List<SkuInfoDTO> findByPriceBetween(Double min, Double max) {
        List<SkuInfo> skuInfoList = skuInfoMapper.findByPriceBetween(min, max);
        List<SkuInfoDTO> skuInfoDTOList = JsonUtils.toList(JsonUtils.toJson(skuInfoList), SkuInfoDTO.class);
        return skuInfoDTOList;
    }
}
