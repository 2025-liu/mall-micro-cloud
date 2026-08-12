package itcast.cloud.mall.services.cart.service;

import com.baomidou.mybatisplus.extension.plugins.pagination.Page;
import itcast.cloud.mall.api.cart.dto.CartCreateDTO;
import itcast.cloud.mall.api.cart.dto.CartDTO;
import itcast.cloud.mall.api.cart.dto.CartQueryDTO;
import itcast.cloud.mall.services.cart.domain.entity.Cart;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;

import java.time.LocalDateTime;
import java.util.List;

import static org.junit.jupiter.api.Assertions.*;

/**
 * @author Yjson
 * @date 2026/7/24 9:54
 */
@SpringBootTest
class ICartServiceTest {
    @Autowired
    private ICartService cartService;
    @Test
    public void testAddToCart() {
        CartCreateDTO cart = new CartCreateDTO();
        cart.setUserId("1");
        cart.setSkuName("测试商品");
        cart.setPrice(10.0);
        cart.setImage("https://example.com/image.jpg");
        cart.setSkuId("1");
        cart.setQuantity(2);
        cart.setCreateTime(LocalDateTime.now());
        cartService.addToCart(cart);
        // 批量添加
        CartCreateDTO cart2 = new CartCreateDTO();
        cart2.setUserId("1");
        cart2.setSkuName("测试商品2");
        cart2.setPrice(20.0);
        cart2.setImage("https://example.com/image2.jpg");
        cart2.setSkuId("2");
        cart2.setQuantity(1);
        cart2.setCreateTime(LocalDateTime.now());
        CartCreateDTO cart3 = new CartCreateDTO();
        cart3.setUserId("1");
        cart3.setSkuName("测试商品3");
        cart3.setPrice(30.0);
        cart3.setImage("https://example.com/image3.jpg");
        cart3.setSkuId("3");
        cart3.setQuantity(1);
        cart3.setCreateTime(LocalDateTime.now());
        cartService.addToCart(List.of(cart2, cart3));
    }
    @Test
    public void testPage() {
        CartQueryDTO cartQueryDTO = new CartQueryDTO();
        cartQueryDTO.setUserId("1");
        cartQueryDTO.setSkuName("测试");
        cartQueryDTO.setPageNum(1);
        cartQueryDTO.setPageSize(2);
        Page<CartDTO> page = cartService.page(cartQueryDTO);
        System.out.println(page);
    }
    @Test
    public void testRemoveCart() {
        cartService. removeCart("1-1");
        // 批量删除
        cartService. removeCart(List.of("1-2", "1-3"));
    }
}