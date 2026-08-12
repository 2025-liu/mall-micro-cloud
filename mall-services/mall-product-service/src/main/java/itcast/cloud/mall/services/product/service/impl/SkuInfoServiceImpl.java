package itcast.cloud.mall.services.product.service.impl;

import com.baomidou.mybatisplus.extension.conditions.query.LambdaQueryChainWrapper;
import com.baomidou.mybatisplus.extension.conditions.update.LambdaUpdateChainWrapper;
import itcast.cloud.mall.api.product.SkuInfoFeignClient;
import itcast.cloud.mall.api.product.dto.DeductStockDTO;
import itcast.cloud.mall.api.product.dto.ProductDTO;
import itcast.cloud.mall.common.constant.ResultCodeEnum;
import itcast.cloud.mall.common.exception.BusinessException;
import itcast.cloud.mall.common.util.JsonUtils;
import itcast.cloud.mall.services.product.domain.entity.SkuInfo;
import itcast.cloud.mall.services.product.mapper.SkuInfoMapper;
import itcast.cloud.mall.services.product.service.ISkuInfoService;
import com.baomidou.mybatisplus.extension.service.impl.ServiceImpl;
import lombok.extern.slf4j.Slf4j;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.stereotype.Service;

import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import java.util.stream.Collectors;

/**
 * <p>
 * 商品表 服务实现类
 * </p>
 *
 * @author Yjson
 * @since 2026-06-11
 */
@Service
@Slf4j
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

    /**
     * 库存扣减
     *
     * @param deductMap Map<商品ID,销售数量>
     */
    @Override
    public void decreaseStock(DeductStockDTO deductMap) throws InterruptedException {
        // 模拟 60% 概率慢调用（耗时 800ms），40% 概率正常（耗时 100ms）
        int rand = (int) (Math.random() * 10);
        if (rand < 6) {
            Thread.sleep(800);  // 超过 500ms 阈值 → 慢调用
            log.info("慢查询：耗时 800ms");
        } else {
            Thread.sleep(100);  // 不超过 500ms → 正常
            log.info("正常查询：耗时 100ms");
        }
        // 安全检查
        if(deductMap == null || deductMap.isEmpty()){
            // 建议5002错误用枚举表示，方便后续扩展
            throw new BusinessException(ResultCodeEnum.NO_VALID_PRODUCT_FASTENER_DATA);
        }
        // 提取key(商品ID)
        List<Long> skuIds = deductMap.keySet().stream().collect(Collectors.toList());
        // 查询商品库存信息
        List<SkuInfo> skuInfos = baseMapper.selectBatchIds(skuIds);
        // 提取更新数据
        List<SkuInfo> updateList = new ArrayList<>();
        for (SkuInfo skuInfo : skuInfos) {
            // 判断库存是否充足
            if (skuInfo.getNum() < deductMap.get(skuInfo.getId())) {
                throw new BusinessException(ResultCodeEnum.STOCK_SHORTAGE);
            }
            // 扣减库存
            skuInfo.setNum(skuInfo.getNum() - deductMap.get(skuInfo.getId()));
            // 添加更新数据
            updateList.add(skuInfo);
        }
        // 批量更新（使用 ServiceImpl 的 updateBatchById）
        boolean updated = this.updateBatchById(updateList);
        if (!updated) {
            throw new BusinessException(ResultCodeEnum.FAIL.getCode(), "库存扣减失败");
        }
    }


}
