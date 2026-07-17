package itcast.cloud.mall.services.product.service;

import itcast.cloud.mall.api.product.dto.BrandDTO;
import itcast.cloud.mall.services.product.domain.entity.Brand;
import com.baomidou.mybatisplus.extension.service.IService;

import java.util.List;

/**
 * <p>
 * 品牌表 服务类
 * </p>
 *
 * @author Yjson
 * @since 2026-06-11
 */
public interface IBrandService extends IService<Brand> {
    /**
     * 获取所有类目的品牌
     */
    List<BrandDTO> listAll();
}
