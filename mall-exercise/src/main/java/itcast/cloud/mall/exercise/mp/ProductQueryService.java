package itcast.cloud.mall.exercise.mp;

import com.baomidou.mybatisplus.core.conditions.query.LambdaQueryWrapper;
import com.baomidou.mybatisplus.extension.plugins.pagination.Page;
import itcast.cloud.mall.exercise.entity.SkuInfo;
import itcast.cloud.mall.exercise.mapper.SkuInfoMapper;
import lombok.AllArgsConstructor;
import lombok.Data;
import lombok.NoArgsConstructor;
import org.springframework.stereotype.Service;
import org.springframework.util.StringUtils;

/**
 *
 * 商品查询服务
 * 练习重点: LambdaQueryWrapper动态条件拼接
 * @author Yjson
 * @date 2026/6/16 11:05
 */
@Service
public class ProductQueryService {

    private final SkuInfoMapper skuInfoMapper;

    public ProductQueryService(SkuInfoMapper skuInfoMapper) {
        this.skuInfoMapper = skuInfoMapper;
    }

    /**
     * 多条件动态查询商品
     * @param queryDTO 查询参数
     * @return 分页结果
     */
    public Page<SkuInfo> queryProducts(ProductQueryDTO queryDTO) {
        // 【步骤1】创建Lambda条件构造器
        LambdaQueryWrapper<SkuInfo>  queryWrapper = new LambdaQueryWrapper<>();

        // 【步骤2】动态拼接查询条件

        // 2.1 商品名称模糊查询
        if(StringUtils.hasText(queryDTO.getProductName())){
            queryWrapper.like(SkuInfo::getSkuName, queryDTO.getProductName());
        }

        // 2.2 品牌ID精准查询
        if(queryDTO.getBrandId()!=null){
            queryWrapper.eq(SkuInfo::getBrandId, queryDTO.getBrandId());
        }

        // 2.3 分类ID查询
        if(queryDTO.getCategoryId()!=null){
            queryWrapper.eq(SkuInfo::getCategoryId, queryDTO.getCategoryId());
        }

        // 2.4 价格区间查询
        if(queryDTO.getMinPrice()!=null && queryDTO.getMaxPrice()!=null){
            queryWrapper.between(SkuInfo::getPrice, queryDTO.getMinPrice(), queryDTO.getMaxPrice());
        }else if(queryDTO.getMinPrice()!=null){
            queryWrapper.gt(SkuInfo::getPrice, queryDTO.getMinPrice());
        }else if(queryDTO.getMaxPrice()!=null){
            queryWrapper.le(SkuInfo::getPrice, queryDTO.getMaxPrice());
        }

        // 2.5 商品状态(默认查正常商品)
        queryWrapper.eq(SkuInfo::getStatus,0);

        // 【步骤3】排序条件
        if("price_asc".equals(queryDTO.getSort())){
            queryWrapper.orderByAsc(SkuInfo::getPrice);
        }else if("price_desc".equals(queryDTO.getSort())){
            queryWrapper.orderByDesc(SkuInfo::getPrice);
        }else{
            // 默认按ID降序
            queryWrapper.orderByDesc(SkuInfo::getId);
        }


        // 【步骤4】指定查询字段(优化性能)
        queryWrapper.select(
                SkuInfo::getId,
                SkuInfo::getSkuName,
                SkuInfo::getPrice,
                SkuInfo::getSkuDefaultImg,
                SkuInfo::getBrandName
        );

        // 【步骤5】执行分页查询
        Page<SkuInfo> page = new Page<>(
                queryDTO.getPageNum(),
                queryDTO.getPageSize()
        );

        return skuInfoMapper.selectPage(page,queryWrapper);
    }

    /**
     * 查询参数DTO
     */
    @Data
    @NoArgsConstructor
    @AllArgsConstructor
    public static class ProductQueryDTO {
        private String productName;
        private Long brandId;
        private Long categoryId;
        private Double minPrice;
        private Double maxPrice;
        private String sort;
        private Integer pageNum = 1;
        private Integer pageSize = 10;
    }

}
