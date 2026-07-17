package itcast.cloud.mall.services.user.util;

import org.junit.jupiter.api.Test;
import org.mindrot.jbcrypt.BCrypt;
import org.springframework.boot.test.context.SpringBootTest;

public class BCryptTest {
    @Test
    public void encrypt(){
        // 生成密码
        String hashpw = BCrypt.hashpw("123456",BCrypt.gensalt());
        System.out.println(hashpw);
    }
    @Test
    public void verify(){
        String hashpw = BCrypt.hashpw("123456", BCrypt.gensalt());
        // 验证密码
        boolean checkpw = BCrypt.checkpw("123456", hashpw);
        System.out.println(checkpw);
    }
}