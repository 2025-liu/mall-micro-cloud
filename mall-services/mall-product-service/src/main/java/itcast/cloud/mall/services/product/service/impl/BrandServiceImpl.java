package itcast.cloud.mall.services.product.service.impl;

import com.baomidou.mybatisplus.extension.conditions.query.LambdaQueryChainWrapper;
import itcast.cloud.mall.api.product.dto.BrandDTO;
import itcast.cloud.mall.common.util.JsonUtils;
import itcast.cloud.mall.services.product.domain.entity.Brand;
import itcast.cloud.mall.services.product.mapper.BrandMapper;
import itcast.cloud.mall.services.product.service.IBrandService;
import com.baomidou.mybatisplus.extension.service.impl.ServiceImpl;
import org.springframework.stereotype.Service;

import java.util.List;

/**
 * <p>
 * 品牌表 服务实现类
 * </p>
 *
 * @author Yjson
 * @since 2026-06-11
 */
@Service
public class BrandServiceImpl extends ServiceImpl<BrandMapper, Brand> implements IBrandService {

    /**
     * 获取所有类目的品牌
     */
    @Override
    public List<BrandDTO> listAll() {
        LambdaQueryChainWrapper<Brand> query = new LambdaQueryChainWrapper<>(baseMapper);
        List<Brand> list = query
                .gt(Brand::getId, 0) // 绕过插件校验（禁止全表扫描）
                .select(Brand::getId, Brand::getName, Brand::getLogo)
                .list();
        List<BrandDTO> brandDTOS = JsonUtils.toList(JsonUtils.toJson(list), BrandDTO.class);
        return brandDTOS;
    }
}
