package itcast.cloud.mall.api.cart.dto;

import lombok.Data;

import java.io.Serializable;

/**
 * @author Yjson
 * @date 2026/7/24 15:23
 */
@Data
public class CartUpdateDTO  implements Serializable {
    private static final long serialVersionUID = 1L;

    private String id;

    private Integer quantity;

}
