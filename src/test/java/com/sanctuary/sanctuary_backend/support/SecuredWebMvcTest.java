package com.sanctuary.sanctuary_backend.support;

import com.sanctuary.sanctuary_backend.config.JwtUtil;
import com.sanctuary.sanctuary_backend.config.SecurityConfig;
import com.sanctuary.sanctuary_backend.service.IdempotencyStore;
import org.springframework.boot.test.autoconfigure.web.servlet.WebMvcTest;
import org.springframework.context.annotation.Import;
import org.springframework.core.annotation.AliasFor;
import org.springframework.test.context.TestPropertySource;

import java.lang.annotation.ElementType;
import java.lang.annotation.Retention;
import java.lang.annotation.RetentionPolicy;
import java.lang.annotation.Target;

/**
 * A controller test that runs through the app's real security filter, JSON handling and error
 * handler, with no database. Use it instead of a bare @WebMvcTest:
 *
 * <pre>
 * &#64;SecuredWebMvcTest(ContactController.class)   // no argument loads every controller
 * class ContactWebMvcTest { ... }
 * </pre>
 *
 * Mock the controller's service with @MockBean, and log a user in with ApiRequests.bearer.
 */
@Target(ElementType.TYPE)
@Retention(RetentionPolicy.RUNTIME)
@WebMvcTest
@Import({SecurityConfig.class, JwtUtil.class, IdempotencyStore.class})
@TestPropertySource(properties = "jwt.secret=" + SecuredWebMvcTest.JWT_SECRET)
public @interface SecuredWebMvcTest {

    /** Signs tokens in tests only. */
    String JWT_SECRET = "webmvc-test-secret-long-enough-for-hs256";

    @AliasFor(annotation = WebMvcTest.class, attribute = "controllers")
    Class<?>[] value() default {};
}
