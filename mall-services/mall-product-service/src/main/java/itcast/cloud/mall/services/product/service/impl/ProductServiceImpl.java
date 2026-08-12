package itcast.cloud.mall.services.product.service.impl;

import com.baomidou.mybatisplus.core.conditions.query.LambdaQueryWrapper;
import com.baomidou.mybatisplus.core.conditions.query.QueryWrapper;
import com.baomidou.mybatisplus.core.metadata.IPage;
import com.baomidou.mybatisplus.extension.conditions.query.LambdaQueryChainWrapper;
import com.baomidou.mybatisplus.extension.plugins.pagination.Page;
import itcast.cloud.mall.api.product.dto.CategoryDTO;
import itcast.cloud.mall.api.product.dto.ProductDTO;
import itcast.cloud.mall.api.product.dto.ProductDetailDTO;
import itcast.cloud.mall.api.product.dto.ProductQueryDTO;
import itcast.cloud.mall.common.util.JsonUtils;
import itcast.cloud.mall.services.product.domain.entity.SkuInfo;
import itcast.cloud.mall.services.product.domain.entity.SpuInfo;
import itcast.cloud.mall.services.product.service.*;
import lombok.extern.slf4j.Slf4j;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.stereotype.Service;

import java.util.List;
import java.util.Map;
import java.util.stream.Collectors;

/**
 * @author Yjson
 * @date 2026/6/15 15:27
 */
@Slf4j
@Service
public class ProductServiceImpl implements IProductService {

    @Autowired
    private ISkuInfoService skuInfoService;

    @Autowired
    private ICategoryService categoryService;

    @Autowired
    private ISpuInfoService spuInfoService;

    @Autowired
    private ISaleAttributeValueService saleAttributeValueService;
    /**
     * 分页查询商品
     *
     * @param queryDTO 查询参数
     */
    @Override
    public IPage page(ProductQueryDTO queryDTO) {
        log.info("商品分页查询: productName={}, brandId={}, firstCategoryId={}, secondCategoryId={}, thirdCategoryId={}, minPrice={}, maxPrice={}, pageNum={}, pageSize={}",
                queryDTO.getProductName(), queryDTO.getBrandId(), queryDTO.getFirstCategoryId(),
                queryDTO.getSecondCategoryId(), queryDTO.getThirdCategoryId(),
                queryDTO.getMinPrice(), queryDTO.getMaxPrice(),
                queryDTO.getPageNum(), queryDTO.getPageSize());
        //1. 创建条件构造器
        LambdaQueryChainWrapper<SkuInfo> query = new LambdaQueryChainWrapper<>(skuInfoService.getBaseMapper());

        //2.拼接查询条件
        // 2.1 商品名称（模糊）
        buildNameCondition(query, queryDTO);
        // 2.2 品牌
        buildBrandCondition(query, queryDTO);
        /*
         * 2.3 三级分类
         * 如果有三级分类，则只查三级分类下的商品，否则
         * 如果有二级分类，则查二级分类下的所有商品，否则
         * 查一级分类下的所有商品
         *
         */
        if(queryDTO.getThirdCategoryId() != null){// 2.3.1 三级分类
            buildThirdCatCondition(query, queryDTO);
        }else if(queryDTO.getSecondCategoryId() != null){// 2.3.2 二级分类
            buildSecondCatCondition(query, queryDTO);
        }else{
            buildFirstCatCondition(query, queryDTO);
        }
        // 2.4 价格区间
        buildPriceCondition(query, queryDTO);
        // 2.5 状态（商品状态：0正常，1下架）
        buildStatusCondition(query);
        // 2.6 筛选字段
        query.select(SkuInfo::getId,SkuInfo::getSpuId,SkuInfo::getSkuName,SkuInfo::getPrice,SkuInfo::getSkuDefaultImg, SkuInfo::getHtmlUrl, SkuInfo::getBrandId, SkuInfo::getBrandName);
        // 2.7 排序：按ID降序
        query.orderByDesc(SkuInfo::getId);
        //3.分页查询
        long pageNum = queryDTO.getPageNum() != null ? queryDTO.getPageNum() : 1L;
        long pageSize = queryDTO.getPageSize() != null ? queryDTO.getPageSize() : 10L;
        Page page = new Page<>(pageNum, pageSize);
        Page<ProductDTO> pageResult  = query.page(page);
        //4.转换为DTO
        List<ProductDTO> listDTO = JsonUtils.toList(JsonUtils.toJson(page.getRecords()), ProductDTO.class);
        pageResult.setRecords(listDTO);

        log.info("商品分页查询结果: total={}, currentPageRecords={}", pageResult.getTotal(), listDTO.size());
        return pageResult;
    }

    /** 商品名称模糊 */
    private void buildNameCondition(LambdaQueryChainWrapper<SkuInfo> wrapper,ProductQueryDTO dto) {
        String name = dto.getProductName();
        if (name != null && !name.trim().isEmpty()) {
            wrapper.like(SkuInfo::getSkuName, name.trim());
        }
    }

    /** 品牌精准 */
    private void buildBrandCondition(LambdaQueryChainWrapper<SkuInfo> wrapper,ProductQueryDTO dto) {
        if (dto.getBrandId() != null) {
            wrapper.eq(SkuInfo::getBrandId, dto.getBrandId());
        }
    }

    /** 三级分类 */
    private void buildThirdCatCondition(LambdaQueryChainWrapper<SkuInfo> wrapper,ProductQueryDTO dto) {
        if (dto.getThirdCategoryId() != null) {
            wrapper.eq(SkuInfo::getCategoryId, dto.getThirdCategoryId());
        }
    }

    /** 二级分类 → 查下级所有三级ID in */
    private void buildSecondCatCondition(LambdaQueryChainWrapper<SkuInfo> wrapper,ProductQueryDTO dto) {
        Long secondId = dto.getSecondCategoryId();
        if (secondId == null) return;
        List<Long> thirdIds = getThirdIdsBySecondId(secondId.intValue()); // 获取三级分类ID
        if (!thirdIds.isEmpty()) {
            wrapper.in(SkuInfo::getCategoryId, thirdIds);
        }
    }

    /** 一级分类 → 查全下级二、三级ID in */
    private void buildFirstCatCondition(LambdaQueryChainWrapper<SkuInfo> wrapper,ProductQueryDTO dto) {
        Long firstId = dto.getFirstCategoryId();
        if (firstId == null) return;
        List<Long> thirdIds = getThirdIdsByFirstId(firstId.intValue()); // 获取三级分类ID
        if (!thirdIds.isEmpty()) {
            wrapper.in(SkuInfo::getCategoryId, thirdIds);
        }
    }


    /** 价格区间 */
    private void buildPriceCondition(LambdaQueryChainWrapper<SkuInfo> wrapper,ProductQueryDTO dto) {
        if (dto.getMinPrice() != null && dto.getMaxPrice() != null) {
            wrapper.between(SkuInfo::getPrice, dto.getMinPrice(), dto.getMaxPrice());
        }
    }

    /** 固定状态：正常上架 */
    private void buildStatusCondition(LambdaQueryChainWrapper<SkuInfo> wrapper) {
        wrapper.eq(SkuInfo::getStatus, 0);
    }

    /** 根据二级分类ID → 所有三级ID */
    private List<Long> getThirdIdsBySecondId(Integer secondCatId) {
        return categoryService.listChildren(secondCatId).stream()
                .map(CategoryDTO::getId)
                .map(Integer::longValue)
                .collect(Collectors.toList());
    }

    /** 根据一级分类ID → 递归查出所有三级ID */
    private List<Long> getThirdIdsByFirstId(Integer firstCatId) {
        // 一级下所有二级
        List<Integer> secondIds = categoryService.listChildren(firstCatId).stream()
                .map(CategoryDTO::getId)
                .collect(Collectors.toList());
        // 所有二级汇总下级三级
        return secondIds.stream()
                .flatMap(secId -> categoryService.listChildren(secId).stream()
                        .map(CategoryDTO::getId)
                        .map(Integer::longValue))
                .collect(Collectors.toList());
    }

    /**
     * 获取商品详情
     *
     * @param spuId SPUID
     */
    @Override
    public ProductDetailDTO getBySpuId(Long spuId) {
        // 1. 获取SPU信息
        SpuInfo spuInfo = spuInfoService.getById(spuId);
        // 2. 获取SPU销售属性
        Map<String,List<String>> attrMap = saleAttributeValueService.listBySpuId(spuId);
        // 3. 获取SPU 商品列表
        List<ProductDTO> productDTOS = skuInfoService.listBySpuId(spuId);
        // 4. 封装返回
        return new ProductDetailDTO(spuInfo.getSpuName(),attrMap,productDTOS);
    }
}
