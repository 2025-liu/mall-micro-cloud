package itcast.cloud.mall.services.product.service.impl;

import com.baomidou.mybatisplus.extension.conditions.query.LambdaQueryChainWrapper;
import com.baomidou.mybatisplus.extension.conditions.update.LambdaUpdateChainWrapper;
import itcast.cloud.mall.api.product.dto.ProductDTO;
import itcast.cloud.mall.common.util.JsonUtils;
import itcast.cloud.mall.services.product.domain.entity.SkuInfo;
import itcast.cloud.mall.services.product.mapper.SkuInfoMapper;
import itcast.cloud.mall.services.product.service.ISkuInfoService;
import com.baomidou.mybatisplus.extension.service.impl.ServiceImpl;
import org.springframework.stereotype.Service;

import java.util.List;

/**
 * <p>
 * 商品表 服务实现类
 * </p>
 *
 * @author Yjson
 * @since 2026-06-11
 */
@Service
public class SkuInfoServiceImpl extends ServiceImpl<SkuInfoMapper, SkuInfo> implements ISkuInfoService {

    /**
     * 根据SPUID获取商品
     *
     * @param spuId SPUID
     * @return 返回商品属性及属性值
     */
    @Override
    public List<ProductDTO> listBySpuId(Long spuId) {
        // 创建条件构造器
        LambdaQueryChainWrapper<SkuInfo> query = new LambdaQueryChainWrapper<>(baseMapper);
        List<SkuInfo> list = query.eq(SkuInfo::getSpuId, spuId)
                .select(SkuInfo::getId, SkuInfo::getSpuId, SkuInfo::getSkuName, SkuInfo::getPrice, SkuInfo::getSkuDefaultImg,SkuInfo::getImages)
                .list();
        return JsonUtils.toList(JsonUtils.toJson(list), ProductDTO.class);
    }

    public void updateBySpuId(Long spuId, String ossUrl) {
        LambdaUpdateChainWrapper<SkuInfo> updateChainWrapper = new LambdaUpdateChainWrapper(baseMapper);
        updateChainWrapper.eq(SkuInfo::getSpuId, spuId)
                .set(SkuInfo::getHtmlUrl, ossUrl)
                .update();
    }
}
