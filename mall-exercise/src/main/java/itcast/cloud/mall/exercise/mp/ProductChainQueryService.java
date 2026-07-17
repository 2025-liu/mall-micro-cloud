package itcast.cloud.mall.exercise.mp;

import com.baomidou.mybatisplus.core.conditions.query.LambdaQueryWrapper;
import com.baomidou.mybatisplus.extension.conditions.query.LambdaQueryChainWrapper;
import com.baomidou.mybatisplus.extension.plugins.pagination.Page;
import itcast.cloud.mall.exercise.entity.SkuInfo;
import itcast.cloud.mall.exercise.mapper.SkuInfoMapper;
import org.springframework.stereotype.Service;

import java.util.List;

/**
 * 链式查询与性能优化
 * 练习重点: LambdaQueryChainWrapper + 性能优化技巧
 * @author Yjson
 * @date 2026/6/17 12:41
 */
@Service
public class ProductChainQueryService {

    private final SkuInfoMapper skuInfoMapper;

    public ProductChainQueryService(SkuInfoMapper skuInfoMapper) {
        this.skuInfoMapper = skuInfoMapper;
    }

    /**
     * 链式查询示例1: 多条件组合
     */
    public List<SkuInfo> chainQuery1() {
        // 【链式调用】创建链式Wrapper
        return new LambdaQueryChainWrapper<>(skuInfoMapper)
                .eq(SkuInfo::getStatus,0)        // 状态=上架
                .ge(SkuInfo::getPrice,1000)        // 价格>=1000
                .like(SkuInfo::getSkuName,"iPhone") // 名称包含iPhone
                .orderByDesc(SkuInfo::getPrice)         // 按价格降序
                .list();                                // 返回列表
    }

    /**
     * 链式查询示例2: 分页查询
     */
    public Page<SkuInfo> chainQuery2(Integer pageNum, Integer pageSize) {
        return new LambdaQueryChainWrapper<>(skuInfoMapper)
                .eq(SkuInfo::getStatus,0)
                .select(                                // 只查必要字段
                        SkuInfo::getId,
                        SkuInfo::getSkuName,
                        SkuInfo::getPrice,
                        SkuInfo::getSkuDefaultImg
                )
                .orderByDesc(SkuInfo::getId)
                .page(new Page<>(pageNum, pageSize));
    }


    /**
     * 链式查询示例3: 查询一条记录
     */
    public SkuInfo chainQuery3(Long id) {
        return new LambdaQueryChainWrapper<>(skuInfoMapper)
                .eq(SkuInfo::getId,id)
                .select(
                        SkuInfo::getId,
                        SkuInfo::getSkuName,
                        SkuInfo::getPrice
                )
                .one(); // 返回单条记录
    }

    /**
     * 性能优化1: 避免SELECT *
     */
    public List<SkuInfo> optimizedSelect() {
        LambdaQueryWrapper<SkuInfo> queryWrapper = new LambdaQueryWrapper<>();
        // 【优化】只查询需要的字段
        queryWrapper.select(
                SkuInfo::getId,
                SkuInfo::getSkuName,
                SkuInfo::getPrice,
                SkuInfo::getSkuDefaultImg
        );

        queryWrapper.eq(SkuInfo::getStatus,0);

        return skuInfoMapper.selectList(queryWrapper);
    }

    /**
     * 性能优化2: 使用索引字段查询
     */
    public List<SkuInfo> queryWithIndex(Long categoryId, Long brandId) {
        LambdaQueryWrapper<SkuInfo> queryWrapper = new LambdaQueryWrapper<>();

        // 【优化】先查索引字段,提高查询效率
        queryWrapper.eq(SkuInfo::getCategoryId, categoryId)  // 分类索引
                .eq(SkuInfo::getBrandId, brandId)         // 品牌索引
                .eq(SkuInfo::getStatus, 0);                // 状态索引

        return skuInfoMapper.selectList(queryWrapper);
    }


    /**
     * 性能优化3: 深分页优化
     * 问题: LIMIT 10000, 10 会扫描10010条记录
     * 解决: 使用ID游标分页
     */
    public List<SkuInfo> deepPaginationOptimized(Long lastId, Integer pageSize) {
        LambdaQueryWrapper<SkuInfo> queryWrapper = new LambdaQueryWrapper<>();

        // 【优化】使用ID游标,避免深分页性能问题
        if(lastId != null && lastId > 0) {
            queryWrapper.lt(SkuInfo::getPrice,lastId);
        }

        queryWrapper.eq(SkuInfo::getStatus,0)
                .orderByDesc(SkuInfo::getId)
                .last("LIMIT " + pageSize);  // 限制返回条数

        return skuInfoMapper.selectList(queryWrapper);
    }

    /**
     * 性能优化4: 批量查询避免N+1问题
     *
     * 错误示例:
     * for (SpuInfo spu : spuList) {
     *     List<SkuInfo> skuList = skuInfoService.listBySpuId(spu.getId()); // N次查询
     * }
     *
     * 正确示例: 使用IN查询
     */
    public List<SkuInfo> batchQueryOptimized(List<Long> spuIds) {
        if(spuIds == null || spuIds.isEmpty()) {
            return List.of();
        }

        // 【优化】一次查询所有SPU下的SKU
        return new LambdaQueryChainWrapper<>(skuInfoMapper)
                .in(SkuInfo::getSpuId,spuIds)
                .eq(SkuInfo::getStatus,0)
                .list();
    }

    /**
     * 性能优化5: 查询字段排除大字段
     */
    public List<SkuInfo> excludeLargeField() {
        LambdaQueryWrapper<SkuInfo> queryWrapper = new LambdaQueryWrapper<>();

        // 【优化】排除images等大字段
        queryWrapper.select(SkuInfo.class,field -> {
            String columnName = field.getColumn();
            // 排除大字段
            return !"images".equals(columnName)
                    && !"sku_attribute".equals(columnName);
        });

        queryWrapper.eq(SkuInfo::getStatus,0);

        return skuInfoMapper.selectList(queryWrapper);
    }

    /**
     * 性能优化6: COUNT查询优化
     */
    public Long countOptimized() {
        // 【优化】COUNT查询不需要SELECT所有字段
        LambdaQueryWrapper<SkuInfo> queryWrapper = new LambdaQueryWrapper<>();
        queryWrapper.eq(SkuInfo::getStatus,0);

        return skuInfoMapper.selectCount(queryWrapper);
    }
}
