package com.werkhaus.velvet.gateway;

import static org.assertj.core.api.Assertions.assertThat;

import com.fasterxml.jackson.databind.ObjectMapper;
import com.werkhaus.velvet.gateway.config.PhoneKeyResolver;
import java.lang.reflect.Method;
import org.junit.jupiter.api.Test;

class PhoneKeyResolverTest {

    final PhoneKeyResolver resolver = new PhoneKeyResolver(new ObjectMapper());

    String key(String body) throws Exception {
        Method m = PhoneKeyResolver.class.getDeclaredMethod("keyFor", String.class);
        m.setAccessible(true);
        return (String) m.invoke(resolver, body);
    }

    @Test
    void everyWayOfWritingAnEgyptianNumberSharesOneBucket() throws Exception {
        String a = key("{\"phone\":\"0100 123 4567\"}");
        assertThat(key("{\"phone\":\"+20 100 123 4567\"}")).isEqualTo(a);
        assertThat(key("{\"phone\":\"00201001234567\"}")).isEqualTo(a);
        assertThat(a).isEqualTo("phone:001234567");
    }

    @Test
    void missingOrBrokenBodiesShareAFallbackBucket() throws Exception {
        assertThat(key(null)).isEqualTo("phone:none");
        assertThat(key("{nope")).isEqualTo("phone:none");
        assertThat(key("{\"name\":\"x\"}")).isEqualTo("phone:none");
    }
}
