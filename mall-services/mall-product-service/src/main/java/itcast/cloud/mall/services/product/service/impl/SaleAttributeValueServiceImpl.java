package itcast.cloud.mall.services.product.service.impl;

import com.baomidou.mybatisplus.extension.conditions.query.LambdaQueryChainWrapper;
import itcast.cloud.mall.services.product.domain.entity.SaleAttributeValue;
import itcast.cloud.mall.services.product.mapper.SaleAttributeValueMapper;
import itcast.cloud.mall.services.product.service.ISaleAttributeValueService;
import com.baomidou.mybatisplus.extension.service.impl.ServiceImpl;
import org.springframework.stereotype.Service;

import java.util.*;
import java.util.concurrent.ConcurrentMap;
import java.util.stream.Collectors;

/**
 * <p>
 *  服务实现类
 * </p>
 *
 * @author Yjson
 * @since 2026-06-11
 */
@Service
public class SaleAttributeValueServiceImpl extends ServiceImpl<SaleAttributeValueMapper, SaleAttributeValue> implements ISaleAttributeValueService {

    /**
     * 根据SPUID获取SPU属性及属性值，并封装Map中
     *
     * @param spuId SPUID
     */
    @Override
    public Map<String, List<String>> listBySpuId(Long spuId) {
        // 创建条件构造器
        LambdaQueryChainWrapper<SaleAttributeValue> query = new LambdaQueryChainWrapper<>(baseMapper);
        //1. 获取属性名称
        List<SaleAttributeValue> attributeNames = query.eq(SaleAttributeValue::getSpuId, spuId).list();
        //2. 创建属性名称 -> 属性值列表的映射
//        Map<String, List<String>> attrMap = buildAttrMap(attributeNames,spuId);
        Map<String, List<String>> attrMap = buildAttrMap(attributeNames);
        return attrMap;
    }
    
    /** 创建属性名称 -> 属性值列表的映射，比较SPUID和销售属性ID ,封装成Map<属性名，属性值>*/
    /*private Map<String, List<String>> buildAttrMap(List<SaleAttributeValue> attributeNames, Long spuId) {
        ConcurrentMap<String, List<String>> attrMap = attributeNames.stream()
                .map(attr -> {
                    LambdaQueryChainWrapper<SaleAttributeValue> query = new LambdaQueryChainWrapper<>(baseMapper);
                    List<String> valueList = query.eq(SaleAttributeValue::getSpuId, spuId)
                            .eq(SaleAttributeValue::getBaseSaleAttrId, attr.getBaseSaleAttrId())
                            .select(SaleAttributeValue::getSaleAttrValueName)
                            .list()
                            .stream()
                            .map(SaleAttributeValue::getSaleAttrValueName)
                            .collect(Collectors.toList());
                    return new AbstractMap.SimpleEntry<>(attr.getSaleAttrName(), valueList);
                })
                // 第三个参数：重复key时，新值替换旧值 + 去重
                .collect(Collectors.toConcurrentMap(
                        AbstractMap.SimpleEntry::getKey,
                        AbstractMap.SimpleEntry::getValue,
                        (oldList, newList) -> {
                            oldList = newList;
                            return oldList.stream().distinct().toList();
                        }
                ));
        return attrMap;
    }
    */

    /** 创建属性名称 -> 属性值列表的映射，比较SPUID和销售属性ID ,封装成Map<属性名，属性值>*/
   private Map<String, List<String>> buildAttrMap(List<SaleAttributeValue> attributeNames) {
       return attributeNames.stream().collect(Collectors.groupingBy(
               SaleAttributeValue::getSaleAttrName,
               Collectors.collectingAndThen(
                       Collectors.mapping(SaleAttributeValue::getSaleAttrValueName,Collectors.toSet()),
                               ArrayList::new
                       )
               ));
    }
}
