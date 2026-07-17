package itcast.cloud.mall.exercise.collection;

import lombok.AllArgsConstructor;
import lombok.Data;
import lombok.NoArgsConstructor;

import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.stream.Collectors;

/**
 * 商品属性聚合器
 * 练习重点: Stream的groupingBy + mapping组合操作
 * @author Yjson
 * @date 2026/6/15 20:22
 */
public class ProductAttributeAggregator {


    /**
     * 聚合商品销售属性
     * @param attributeValues 属性值列表
     * @return {属性名: [属性值1, 属性值2]}
     */
    public Map<String, List<String>> aggregateAttributes(
            List<SaleAttributeValue> attributeValues) {

        if (attributeValues == null || attributeValues.isEmpty()) {
            return new HashMap<>();
        }

        // 【核心操作】按属性名分组,并提取属性值
        // groupingBy: 按属性名分组
        // mapping: 提取属性值
        // toList: 收集为List
        return attributeValues.stream()
                .collect(Collectors.groupingBy(
                        SaleAttributeValue::getAttributeName, // 分组键
                        Collectors.mapping(
                            SaleAttributeValue::getAttributeValue,  //提取值
                            Collectors.toList()                     // 收集为List
                        )
                ));
    }

    /**
     * 聚合商品销售属性(去重版本)
     * @param attributeValues 属性值列表
     * @return {属性名: Set<属性值>}
     */
    public Map<String, Set<String>> aggregateAttributesWithSet(
            List<SaleAttributeValue> attributeValues) {

        if (attributeValues == null || attributeValues.isEmpty()) {
            return new HashMap<>();
        }

        // 【进阶操作】使用Set去重
        return attributeValues.stream()
                .collect(Collectors.groupingBy(
                        SaleAttributeValue::getAttributeName,
                        Collectors.mapping(
                                SaleAttributeValue::getAttributeValue,
                                Collectors.toSet()  //使用Set自动去重
                        )
                ));
    }

    /**
     * 聚合并排序
     * @param attributeValues 属性值列表
     * @return {属性名: [排序后的属性值]}
     */
    public Map<String, List<String>> aggregateAndSort(
            List<SaleAttributeValue> attributeValues) {

        if (attributeValues == null || attributeValues.isEmpty()) {
            return new HashMap<>();
        }

        // 【高级操作】分组 + 去重 + 排序
        return attributeValues.stream()
                .collect(Collectors.groupingBy(
                        SaleAttributeValue::getAttributeName,
                        Collectors.collectingAndThen(
                                Collectors.mapping(
                                        SaleAttributeValue::getAttributeValue,
                                        Collectors.toSet()
                                ),
                                set -> set.stream()
                                        .sorted()
                                        .collect(Collectors.toList())
                        )
                ));
    }

    /**
     * 销售属性值实体
     */
    @Data
    @NoArgsConstructor
    @AllArgsConstructor
    public static class SaleAttributeValue {
        private Long id;
        private Long spuId;
        private Long attributeId;
        private String attributeName;
        private String attributeValue;
    }
}
