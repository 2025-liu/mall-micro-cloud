package itcast.cloud.mall.services.user.mapper;

import itcast.cloud.mall.services.user.domain.entity.ShippingAddress;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;

@SpringBootTest
public class ShippingAddressMapperTest {
    @Autowired
    private ShippingAddressMapper shippingAddressMapper;
    @Test
    public void testSelectInsert() {
        ShippingAddress shippingAddress = new ShippingAddress();
        shippingAddress.setUserId("1");
        shippingAddress.setName("张三");
        shippingAddress.setPhoneNumber("13888888888");
        shippingAddress.setDefaultStatus(1);
        shippingAddress.setPostCode("123456");
        shippingAddress.setProvince("广东省");
        shippingAddress.setCity("广州市");
        shippingAddress.setRegion("海珠区");
        shippingAddress.setDetailAddress("花园路101号世纪大厦908室");
        // 测试完成后，查看数据库，确认数据是否加密
        shippingAddressMapper.insert(shippingAddress);

    }
    @Test
    public void testSelectById() {
        // 到数据库去复制刚才插入数据的 id
        ShippingAddress shippingAddress = shippingAddressMapper.selectById(2074742971496321025L);
        // 查询后的数据，查看是否解密
        System.out.println(shippingAddress.getDetailAddress());
    }
}