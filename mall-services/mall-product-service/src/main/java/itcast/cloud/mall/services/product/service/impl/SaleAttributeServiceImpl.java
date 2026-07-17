package itcast.cloud.mall.services.product.service.impl;

import com.baomidou.mybatisplus.extension.conditions.query.LambdaQueryChainWrapper;
import itcast.cloud.mall.services.product.domain.entity.SaleAttribute;
import itcast.cloud.mall.services.product.domain.entity.SaleAttributeValue;
import itcast.cloud.mall.services.product.mapper.SaleAttributeMapper;
import itcast.cloud.mall.services.product.service.ISaleAttributeService;
import com.baomidou.mybatisplus.extension.service.impl.ServiceImpl;
import org.springframework.stereotype.Service;

import java.util.List;
import java.util.Map;

/**
 * <p>
 *  服务实现类
 * </p>
 *
 * @author Yjson
 * @since 2026-06-11
 */
@Service
public class SaleAttributeServiceImpl extends ServiceImpl<SaleAttributeMapper, SaleAttribute> implements ISaleAttributeService {

}
