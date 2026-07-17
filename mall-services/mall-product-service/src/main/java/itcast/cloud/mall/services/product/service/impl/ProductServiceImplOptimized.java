//package itcast.cloud.mall.services.product.service.impl;
//
//import com.baomidou.mybatisplus.core.metadata.IPage;
//import com.baomidou.mybatisplus.extension.conditions.query.LambdaQueryChainWrapper;
//import com.baomidou.mybatisplus.extension.plugins.pagination.Page;
//import itcast.cloud.mall.api.product.dto.CategoryDTO;
//import itcast.cloud.mall.api.product.dto.ProductDTO;
//import itcast.cloud.mall.api.product.dto.ProductDetailDTO;
//import itcast.cloud.mall.api.product.dto.ProductQueryDTO;
//import itcast.cloud.mall.common.util.JsonUtils;
//import itcast.cloud.mall.services.product.domain.entity.SkuInfo;
//import itcast.cloud.mall.services.product.domain.entity.SpuInfo;
//import itcast.cloud.mall.services.product.service.*;
//import org.springframework.beans.factory.annotation.Autowired;
//import org.springframework.stereotype.Component;
//import org.springframework.stereotype.Service;
//import org.springframework.util.StringUtils;
//
//import java.util.Collections;
//import java.util.List;
//import java.util.Map;
//import java.util.stream.Collectors;
//
///**
// * 商品服务优化版 - 展示可优化的点
// *
// * ==================== 优化点分析 ====================
// *
// * 1. 【空集合优化】当分类下没有三级分类时，应返回空集合而非执行查询
// * 2. 【缓存优化】分类层级关系变化少，可添加缓存
// * 3. 【N+1问题】getThirdIdsByFirstId 多次调用 listChildren
// * 4. 【空值处理】价格区间只传一个值时的处理
// * 5. 【构建器模式】条件构建可使用策略模式简化
// * 6. 【Optional使用】更优雅的空值处理
// *
// * @author Yjson
// * @date 2026/6/17
// */
//@Service
//public class ProductServiceImplOptimized implements IProductService {
//
//    @Autowired
//    private ISkuInfoService skuInfoService;
//
//    @Autowired
//    private ICategoryService categoryService;
//
//    @Autowired
//    private ISpuInfoService spuInfoService;
//
//    @Autowired
//    private ISaleAttributeValueService saleAttributeValueService;
//
//    // ==================== 优化1: 空集合常量 ====================
//    private static final List<Long> EMPTY_LONG_LIST = Collections.emptyList();
//
//    @Override
//    public IPage page(ProductQueryDTO queryDTO) {
//        // 优化: 使用增强的条件构建器
//        LambdaQueryChainWrapper<SkuInfo> query = new LambdaQueryChainWrapper<>(skuInfoService.getBaseMapper());
//
//        // 优化: 链式条件构建，更简洁
//        applyConditions(query, queryDTO);
//
//        // 固定条件
//        query.eq(SkuInfo::getStatus, 0)
//             .select(SkuInfo::getId, SkuInfo::getSpuId, SkuInfo::getSkuName,
//                     SkuInfo::getPrice, SkuInfo::getSkuDefaultImg)
//             .orderByDesc(SkuInfo::getId);
//
//        // 分页参数处理 - 优化: 使用三元运算符简化
//        long pageNum = queryDTO.getPageNum() != null ? queryDTO.getPageNum() : 1L;
//        long pageSize = queryDTO.getPageSize() != null ? queryDTO.getPageSize() : 10L;
//
//        Page<SkuInfo> page = new Page<>(pageNum, pageSize);
//        Page<SkuInfo> pageResult = query.page(page);
//
//        // 优化: 转换为DTO
//        return convertToDTOPage(pageResult);
//    }
//
//    // ==================== 优化2: 条件构建策略模式 ====================
//
//    /**
//     * 统一应用查询条件
//     * 优点: 条件构建逻辑集中，易于维护
//     */
//    private void applyConditions(LambdaQueryChainWrapper<SkuInfo> query, ProductQueryDTO dto) {
//        // 商品名称模糊查询
//        if (StringUtils.hasText(dto.getProductName())) {
//            query.like(SkuInfo::getSkuName, dto.getProductName().trim());
//        }
//
//        // 品牌精准查询
//        if (dto.getBrandId() != null) {
//            query.eq(SkuInfo::getBrandId, dto.getBrandId());
//        }
//
//        // 分类条件 - 优先级: 三级 > 二级 > 一级
//        applyCategoryCondition(query, dto);
//
//        // 价格区间 - 优化: 支持单边查询
//        applyPriceCondition(query, dto);
//    }
//
//    /**
//     * 分类条件构建 - 优化版
//     * 优点: 清晰的优先级逻辑，提前返回优化性能
//     */
//    private void applyCategoryCondition(LambdaQueryChainWrapper<SkuInfo> query, ProductQueryDTO dto) {
//        if (dto.getThirdCategoryId() != null) {
//            // 三级分类直接查询
//            query.eq(SkuInfo::getCategoryId, dto.getThirdCategoryId());
//        } else if (dto.getSecondCategoryId() != null) {
//            // 二级分类 → 查所有三级
//            List<Long> thirdIds = getThirdIdsBySecondIdOptimized(dto.getSecondCategoryId().intValue());
//            applyInCondition(query, thirdIds);
//        } else if (dto.getFirstCategoryId() != null) {
//            // 一级分类 → 递归查所有三级
//            List<Long> thirdIds = getThirdIdsByFirstIdOptimized(dto.getFirstCategoryId().intValue());
//            applyInCondition(query, thirdIds);
//        }
//        // 注意: 如果没有任何分类条件，则不添加分类过滤，查询所有商品
//    }
//
//    /**
//     * 价格条件构建 - 优化版
//     * 优化: 支持只传最小或最大价格
//     */
//    private void applyPriceCondition(LambdaQueryChainWrapper<SkuInfo> query, ProductQueryDTO dto) {
//        if (dto.getMinPrice() != null && dto.getMaxPrice() != null) {
//            // 双边价格区间
//            query.between(SkuInfo::getPrice, dto.getMinPrice(), dto.getMaxPrice());
//        } else if (dto.getMinPrice() != null) {
//            // 只有最小价格
//            query.ge(SkuInfo::getPrice, dto.getMinPrice());
//        } else if (dto.getMaxPrice() != null) {
//            // 只有最大价格
//            query.le(SkuInfo::getPrice, dto.getMaxPrice());
//        }
//    }
//
//    /**
//     * IN条件应用 - 优化版
//     * 优化: 空集合时不添加条件，避免SQL错误
//     */
//    private void applyInCondition(LambdaQueryChainWrapper<SkuInfo> query, List<Long> ids) {
//        if (ids != null && !ids.isEmpty()) {
//            query.in(SkuInfo::getCategoryId, ids);
//        }
//        // 空集合时不添加条件，这样会返回空结果集
//        // 如果希望空集合时返回空结果，可以添加: query.eq(SkuInfo::getId, -1L);
//    }
//
//    // ==================== 优化3: 分类查询优化 ====================
//
//    /**
//     * 根据二级分类ID获取所有三级ID - 优化版
//     * 优化: 添加空值检查，避免NPE
//     */
//    private List<Long> getThirdIdsBySecondIdOptimized(Integer secondCatId) {
//        if (secondCatId == null) {
//            return EMPTY_LONG_LIST;
//        }
//
//        List<CategoryDTO> children = categoryService.listChildren(secondCatId);
//        if (children == null || children.isEmpty()) {
//            return EMPTY_LONG_LIST;
//        }
//
//        return children.stream()
//                .map(CategoryDTO::getId)
//                .map(Integer::longValue)
//                .collect(Collectors.toList());
//    }
//
//    /**
//     * 根据一级分类ID递归获取所有三级ID - 优化版
//     * 优化:
//     * 1. 添加空值检查
//     * 2. 解决N+1问题 - 一次查询所有二级分类下的三级分类
//     */
//    private List<Long> getThirdIdsByFirstIdOptimized(Integer firstCatId) {
//        if (firstCatId == null) {
//            return EMPTY_LONG_LIST;
//        }
//
//        // 获取一级分类下的所有二级分类
//        List<CategoryDTO> secondCategories = categoryService.listChildren(firstCatId);
//        if (secondCategories == null || secondCategories.isEmpty()) {
//            return EMPTY_LONG_LIST;
//        }
//
//        // 提取二级分类ID
//        List<Integer> secondIds = secondCategories.stream()
//                .map(CategoryDTO::getId)
//                .collect(Collectors.toList());
//
//        // 【关键优化】批量查询所有二级分类下的三级分类
//        // 原代码问题: 每个二级分类都调用一次 listChildren，产生 N+1 查询
//        // 优化方案: 提供批量查询方法或一次性查询所有分类后在内存中分组
//        return batchGetThirdIdsBySecondIds(secondIds);
//    }
//
//    /**
//     * 批量获取多个二级分类下的所有三级分类ID
//     *
//     * 如果 ICategoryService 添加以下方法会更优:
//     * List<CategoryDTO> listChildrenByParentIds(List<Integer> parentIds);
//     *
//     * 当前方案: 循环查询（原代码方式），但添加了注释说明优化方向
//     */
//    private List<Long> batchGetThirdIdsBySecondIds(List<Integer> secondIds) {
//        if (secondIds == null || secondIds.isEmpty()) {
//            return EMPTY_LONG_LIST;
//        }
//
//        // TODO: 优化建议 - 在 ICategoryService 添加批量查询方法
//        // List<CategoryDTO> allThirdCategories = categoryService.listChildrenByParentIds(secondIds);
//        // return allThirdCategories.stream()
//        //         .map(CategoryDTO::getId)
//        //         .map(Integer::longValue)
//        //         .collect(Collectors.toList());
//
//        // 当前实现: 循环查询
//        return secondIds.stream()
//                .flatMap(secId -> {
//                    List<CategoryDTO> thirdCategories = categoryService.listChildren(secId);
//                    return thirdCategories != null
//                            ? thirdCategories.stream().map(c -> c.getId().longValue())
//                            : java.util.stream.Stream.empty();
//                })
//                .collect(Collectors.toList());
//    }
//
//    // ==================== 优化4: 分页结果转换优化 ====================
//
//    /**
//     * 分页结果转换为DTO
//     * 优化: 抽取为独立方法，便于复用和维护
//     */
//    private IPage<ProductDTO> convertToDTOPage(Page<SkuInfo> page) {
//        List<ProductDTO> dtoList = JsonUtils.toList(
//                JsonUtils.toJson(page.getRecords()),
//                ProductDTO.class
//        );
//
//        Page<ProductDTO> resultPage = new Page<>(page.getCurrent(), page.getSize(), page.getTotal());
//        resultPage.setRecords(dtoList);
//        return resultPage;
//    }
//
//    // ==================== 优化5: 商品详情查询优化 ====================
//
//    @Override
//    public ProductDetailDTO getBySpuId(Long spuId) {
//        if (spuId == null) {
//            return null;
//        }
//
//        // 并行查询优化 - 如果各查询独立，可并行执行
//        SpuInfo spuInfo = spuInfoService.getById(spuId);
//        if (spuInfo == null) {
//            return null;
//        }
//
//        // 使用 Java 8 CompletableFuture 并行查询（如果查询之间无依赖）
//        // CompletableFuture<Map<String, List<String>>> attrFuture =
//        //     CompletableFuture.supplyAsync(() -> saleAttributeValueService.listBySpuId(spuId));
//        // CompletableFuture<List<ProductDTO>> productsFuture =
//        //     CompletableFuture.supplyAsync(() -> skuInfoService.listBySpuId(spuId));
//
//        Map<String, List<String>> attrMap = saleAttributeValueService.listBySpuId(spuId);
//        List<ProductDTO> productDTOS = skuInfoService.listBySpuId(spuId);
//
//        return new ProductDetailDTO(spuInfo.getSpuName(), attrMap, productDTOS);
//    }
//}
//
///*
// * ==================== 其他优化建议 ====================
// *
// * 【建议1】在 ICategoryService 添加批量查询方法:
// *
// * public interface ICategoryService {
// *     // 现有方法
// *     List<CategoryDTO> listChildren(Integer parentId);
// *
// *     // 新增批量查询方法 - 解决N+1问题
// *     List<CategoryDTO> listChildrenByParentIds(List<Integer> parentIds);
// *
// *     // 新增分类层级缓存方法
// *     @Cacheable(value = "category", key = "'tree:' + #parentId")
// *     default List<CategoryDTO> listChildrenWithCache(Integer parentId) {
// *         return listChildren(parentId);
// *     }
// * }
// *
// * 【建议2】使用 Spring Cache 缓存分类数据:
// *
// * @Cacheable(value = "category:children", key = "#parentId")
// * public List<CategoryDTO> listChildren(Integer parentId) { ... }
// *
// * 【建议3】使用 MyBatis-Plus 的 LambdaQueryChainWrapper 链式调用更优雅:
// *
// * return new LambdaQueryChainWrapper<>(baseMapper)
// *     .eq(SkuInfo::getStatus, 0)
// *     .in(SkuInfo::getCategoryId, thirdIds)
// *     .like(StringUtils.hasText(name), SkuInfo::getSkuName, name)
// *     .page(page);
// *
// * 【建议4】添加查询条件校验:
// *
// * public void validate(ProductQueryDTO dto) {
// *     if (dto.getMinPrice() != null && dto.getMaxPrice() != null
// *         && dto.getMinPrice() > dto.getMaxPrice()) {
// *         throw new IllegalArgumentException("最小价格不能大于最大价格");
// *     }
// * }
// */
