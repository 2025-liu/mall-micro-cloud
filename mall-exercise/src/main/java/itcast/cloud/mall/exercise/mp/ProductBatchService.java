package itcast.cloud.mall.exercise.mp;

import com.baomidou.mybatisplus.core.conditions.update.LambdaUpdateWrapper;
import itcast.cloud.mall.exercise.entity.SkuInfo;
import itcast.cloud.mall.exercise.mapper.SkuInfoMapper;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.util.List;

/**
 * 商品批量操作服务
 * 练习重点: LambdaUpdateWrapper批量更新
 * @author Yjson
 * @date 2026/6/16 20:46
 */
@Service
public class ProductBatchService {

    private final SkuInfoMapper skuInfoMapper;

    public ProductBatchService(SkuInfoMapper skuInfoMapper) {
        this.skuInfoMapper = skuInfoMapper;
    }

    /**
     * 批量上架商品
     * @param skuIds 商品ID列表
     * @return 是否成功
     */
    @Transactional(rollbackFor = Exception.class)
    public boolean batchOnline(List<Long> skuIds) {
        if(skuIds == null || skuIds.isEmpty()) {
            return false;
        }

        // 【核心操作】构建更新条件
        LambdaUpdateWrapper<SkuInfo> updateWrapper = new LambdaUpdateWrapper<>();
        updateWrapper.in(SkuInfo::getId, skuIds) // 更新范围
                .set(SkuInfo::getStatus,0);         // 设置状态为上架

        return skuInfoMapper.update(null, updateWrapper) > 0;
    }


    /**
     * 批量下架商品
     * @param skuIds 商品ID列表
     * @return 是否成功
     */
    @Transactional(rollbackFor = Exception.class)
    public boolean batchOffline(List<Long> skuIds) {
        if (skuIds == null || skuIds.isEmpty()) {
            return false;
        }

        // 【核心操作】状态设置为下架(1)
        LambdaUpdateWrapper<SkuInfo> updateWrapper = new LambdaUpdateWrapper<>();
        updateWrapper.in(SkuInfo::getId, skuIds)
                .set(SkuInfo::getStatus, 1);

        return skuInfoMapper.update(null, updateWrapper) > 0;
    }

    /**
     * 批量修改商品价格
     * @param skuIds 商品ID列表
     * @param price 新价格
     * @return 是否成功
     */
    @Transactional(rollbackFor = Exception.class)
    public boolean batchUpdatePrice(List<Long> skuIds, Double price) {
        if (skuIds == null || skuIds.isEmpty()||price == null) {
            return false;
        }

        LambdaUpdateWrapper<SkuInfo> updateWrapper = new LambdaUpdateWrapper<>();
        updateWrapper.in(SkuInfo::getId, skuIds)
                .set(SkuInfo::getPrice, price);

        return skuInfoMapper.update(null, updateWrapper) > 0;
    }


    /**
     * 批量修改商品库存
     * @param skuIds 商品ID列表
     * @param num 库存数量
     * @return 是否成功
     */
    @Transactional(rollbackFor = Exception.class)
    public boolean batchUpdateStock(List<Long> skuIds, Integer num) {
        if (skuIds == null || skuIds.isEmpty() || num == null) {
            return false;
        }

        LambdaUpdateWrapper<SkuInfo> updateWrapper = new LambdaUpdateWrapper<>();
        updateWrapper.in(SkuInfo::getId, skuIds)
                .set(SkuInfo::getNum, num);

        return skuInfoMapper.update(null, updateWrapper) > 0;
    }

    /**
     * 按分类批量下架商品
     * @param categoryId 分类ID
     * @return 是否成功
     */
    @Transactional(rollbackFor = Exception.class)
    public boolean offlineByCategory(Long categoryId) {
        if (categoryId == null) {
            return false;
        }

        LambdaUpdateWrapper<SkuInfo> updateWrapper = new LambdaUpdateWrapper<>();
        updateWrapper.eq(SkuInfo::getCategoryId, categoryId)
                .set(SkuInfo::getStatus, 1);

        return skuInfoMapper.update(null, updateWrapper) > 0;
    }

    /**
     * 批量逻辑删除商品
     * 注意: 需要配置逻辑删除字段
     * @param skuIds 商品ID列表
     * @return 是否成功
     */
    @Transactional(rollbackFor = Exception.class)
    public boolean batchDelete(List<Long> skuIds) {
        if (skuIds == null || skuIds.isEmpty()) {
            return false;
        }

        // 【逻辑删除】配置@TableLogic后,deleteByIds会自动转换为UPDATE
        return skuInfoMapper.deleteBatchIds(skuIds) > 0;
    }

    /**
     * 批量更新:库存+价格组合更新
     * @param skuIds 商品ID列表
     * @param price 价格
     * @param num 库存
     * @return 是否成功
     */
    @Transactional(rollbackFor = Exception.class)
    public boolean batchUpdatePriceAndStock(List<Long> skuIds,
                                            Double price, Integer num) {
        if (skuIds == null || skuIds.isEmpty()) {
            return false;
        }

        // 【高级操作】同时更新多个字段
        LambdaUpdateWrapper<SkuInfo> updateWrapper = new LambdaUpdateWrapper<>();
        updateWrapper.in(SkuInfo::getId, skuIds)
                .set(SkuInfo::getPrice, price)
                .set(SkuInfo::getNum, num);

        return skuInfoMapper.update(null, updateWrapper) > 0;
    }
}
