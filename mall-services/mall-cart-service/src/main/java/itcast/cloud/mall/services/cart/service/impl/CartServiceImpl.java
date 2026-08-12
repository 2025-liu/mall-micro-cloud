package itcast.cloud.mall.services.cart.service.impl;

import com.baomidou.mybatisplus.extension.plugins.pagination.Page;
import itcast.cloud.mall.api.cart.dto.CartCreateDTO;
import itcast.cloud.mall.api.cart.dto.CartDTO;
import itcast.cloud.mall.api.cart.dto.CartQueryDTO;
import itcast.cloud.mall.api.cart.dto.CartUpdateDTO;
import itcast.cloud.mall.common.util.JsonUtils;
import itcast.cloud.mall.services.cart.domain.entity.Cart;
import itcast.cloud.mall.services.cart.service.ICartService;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.data.domain.Sort;
import org.springframework.data.mongodb.core.MongoTemplate;
import org.springframework.data.mongodb.core.query.Criteria;
import org.springframework.data.mongodb.core.query.Query;
import org.springframework.stereotype.Service;

import java.time.LocalDateTime;
import java.util.List;

/**
 * @author Yjson
 * @date 2026/7/24 9:21
 */
@Service
public class CartServiceImpl implements ICartService {

    @Autowired
    private MongoTemplate mongoTemplate;

    /**
     * 添加到购物车
     *
     * @param cartCreateDTO
     */
    @Override
    public void addToCart(CartCreateDTO cartCreateDTO) {
        // 将 DTO 转换为实体，确保 MongoDB @Field 注解生效
        Cart cart = new Cart();
        // 购物车ID由userId+skuId生成
        cart.setId(cartCreateDTO.getUserId()+"-"+cartCreateDTO.getSkuId());
        cart.setUserId(cartCreateDTO.getUserId());
        cart.setSkuId(cartCreateDTO.getSkuId());
        cart.setSkuName(cartCreateDTO.getSkuName());
        cart.setPrice(cartCreateDTO.getPrice());
        cart.setImage(cartCreateDTO.getImage());
        cart.setCreateTime(LocalDateTime.now());
        // 若本次加入未指定数量，则默认1件
        if(cartCreateDTO.getQuantity() == null){
            cart.setQuantity(1);
        } else {
            cart.setQuantity(cartCreateDTO.getQuantity());
        }
        // 查询购物车中是否存在该用户商品，如果存在，则更新数量
        Cart old = mongoTemplate.findById(cart.getId(), Cart.class);
        if(old != null){
            // 兼容历史数据 quantity 为 null 的情况，避免 NPE
            int oldQty = old.getQuantity() == null ? 0 : old.getQuantity();
            cart.setQuantity(oldQty + cart.getQuantity());
        }
        mongoTemplate.save(cart);
    }

    /**
     * 更新购物车数量
     *
     * @param cart 仅含 id 与 quantity
     */
    @Override
    public void updateQuantity(CartUpdateDTO cart) {
        Cart old = mongoTemplate.findById(cart.getId(), Cart.class);
        if(old == null){
            return;
        }
        // 下限保护：数量不能小于1
        Integer qty = cart.getQuantity();
        if(qty == null || qty < 0){
            qty = 0;
        }
        old.setQuantity(qty);
        mongoTemplate.save(old);
    }

    /**
     * 批量添加到购物车
     *
     * @param cartCreateDTOs
     */
    @Override
    public void addToCart(List<CartCreateDTO> cartCreateDTOs) {
        // 将 DTO 列表转换为 Cart 实体列表
        List<Cart> cartList = cartCreateDTOs.stream().map(dto -> {
            Cart cart = new Cart();
            cart.setId(dto.getUserId()+"-"+dto.getSkuId());
            cart.setUserId(dto.getUserId());
            cart.setSkuId(dto.getSkuId());
            cart.setSkuName(dto.getSkuName());
            cart.setPrice(dto.getPrice());
            cart.setImage(dto.getImage());
            cart.setCreateTime(LocalDateTime.now());
            if(dto.getQuantity() != null){
                cart.setQuantity(dto.getQuantity());
            }
            Cart old = mongoTemplate.findById(cart.getId(), Cart.class);
            if(old != null && old.getQuantity() != null && old.getQuantity()>0){
                cart.setQuantity(old.getQuantity() + (dto.getQuantity() != null ? dto.getQuantity() : 1));
            }
            return cart;
        }).collect(java.util.stream.Collectors.toList());

        // 先删除原有购物车商品，再保存
        mongoTemplate.remove(Query.query(Criteria.where("id").in(
                cartList.stream().map(Cart::getId).toArray()
        )), Cart.class);

        mongoTemplate.insertAll(cartList);
    }

    /**
     * 获取购物车列表
     *
     * @param cartQueryDTO
     * @return
     */
    @Override
    public Page<CartDTO> page(CartQueryDTO cartQueryDTO) {
        // 1. 创建条件构造器
        Criteria criteria = new Criteria();
        // 2. 拼接筛选条件
        if(cartQueryDTO.getUserId()!=null){
            criteria.and("user_id").is(cartQueryDTO.getUserId());
        }
        if(cartQueryDTO.getSkuName()!=null){
            criteria.and("sku_name").regex(cartQueryDTO.getSkuName());
        }
        if(cartQueryDTO.getMinPrice()!=null){
            criteria.and("price").gt(cartQueryDTO.getMinPrice());
        }
        if(cartQueryDTO.getMaxPrice()!=null){
            criteria.and("price").lt(cartQueryDTO.getMaxPrice());
        }
        // 3. 查询满足条件的总文档数（必与分页参数分离）
        long total = mongoTemplate.count(Query.query(criteria), Cart.class);
        // 4. 执行查询
        // 4.1 创建查询对象
        Query query = Query.query(criteria)
                .skip((long) (cartQueryDTO.getPageNum() - 1) * cartQueryDTO.getPageSize())
                .limit(cartQueryDTO.getPageSize())
                .with(Sort.by(Sort.Direction.DESC, "createTime"));
        // 4.2 执行查询
        List<Cart> carts = mongoTemplate.find(query, Cart.class);

        // 5. 创建分页对象
        Page<CartDTO> pageResult = new Page<>(cartQueryDTO.getPageNum(), cartQueryDTO.getPageSize(),total);
        List<CartDTO> cartDTOs = JsonUtils.toList(JsonUtils.toJson(carts), CartDTO.class);
        pageResult.setRecords(cartDTOs);

        return pageResult;
    }

    /**
     * 获取用户购物车列表
     *
     * @param userId
     */
    @Override
    public List<CartDTO> list(String userId) {
        Query query = Query.query(Criteria.where("user_id").is(userId));
        List<Cart> carts = mongoTemplate.find(query, Cart.class);
        List<CartDTO> cartDTOS = JsonUtils.toList(JsonUtils.toJson(carts), CartDTO.class);
        return cartDTOS;
    }

    /**
     * 删除购物车
     *
     * @param id
     */
    @Override
    public void removeCart(String id) {
        Query query = Query.query(Criteria.where("id").is(id));
        mongoTemplate.remove(query, Cart.class);
    }

    /**
     * 批量删除购物车
     *
     * @param ids
     */
    @Override
    public void removeCart(List<String> ids) {
        Query query = Query.query(Criteria.where("id").in(ids));
        mongoTemplate.remove(query, Cart.class);
    }
}
