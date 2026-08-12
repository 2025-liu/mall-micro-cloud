package itcast.cloud.mall.services.cart.service;

import com.baomidou.mybatisplus.extension.plugins.pagination.Page;
import itcast.cloud.mall.api.cart.dto.CartCreateDTO;
import itcast.cloud.mall.api.cart.dto.CartDTO;
import itcast.cloud.mall.api.cart.dto.CartQueryDTO;
import itcast.cloud.mall.api.cart.dto.CartUpdateDTO;
import itcast.cloud.mall.services.cart.domain.entity.Cart;

import java.util.List;

public interface ICartService {
    /**
     * 添加到购物车
     *
     * @param cartCreateDTO
     */
    void addToCart(CartCreateDTO cartCreateDTO);
    /**
     * 批量添加到购物车
     * @param cartCreateDTOs
     */
    void addToCart(List<CartCreateDTO> cartCreateDTOs);
    /**
     * 获取购物车列表
     *
     * @return
     */
    Page<CartDTO> page(CartQueryDTO cartQueryDTO);
    /**
     * 获取用户购物车列表
     *
     * @param userId
     */
    List<CartDTO> list(String userId);
    /**
     * 删除购物车
     *
     * @param id
     */
    void removeCart(String id);
    /**
     * 批量删除购物车
     *
     * @param ids
     */
    void removeCart(List<String> ids);

    /**
     * 更新购物车数量
     * @param cartDTO 仅含 id 与 quantity
     */
    void updateQuantity(CartUpdateDTO cartDTO);

}