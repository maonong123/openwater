package com.water.supply.security;

import com.fasterxml.jackson.databind.ObjectMapper;
import com.water.supply.feign.UserClient;
import io.jsonwebtoken.Claims;
import jakarta.servlet.http.HttpServletRequest;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.ObjectProvider;
import org.springframework.mock.web.MockHttpServletRequest;
import org.springframework.mock.web.MockHttpServletResponse;
import org.springframework.web.method.HandlerMethod;

import java.lang.reflect.Field;
import java.util.function.Supplier;

import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.mockito.Mockito.mock;

class AuthInterceptorTest {

    private static final String INTERNAL = "internal-test-secret-which-is-long-enough-256";

    @Test
    void internalApiRejectsUserJwtWithoutInternalSecret() throws Exception {
        AuthInterceptor interceptor = interceptor();
        MockHttpServletRequest request = new MockHttpServletRequest("POST", "/payment/create");
        request.addHeader("Authorization", "Bearer user-jwt");
        MockHttpServletResponse response = new MockHttpServletResponse();
        HandlerMethod handler = new HandlerMethod(new Endpoint(),
                Endpoint.class.getDeclaredMethod("internalOperation"));

        assertFalse(interceptor.preHandle(request, response, handler));
        assertEquals(403, response.getStatus());
    }

    @Test
    void internalApiAcceptsOnlyMatchingInternalSecret() throws Exception {
        AuthInterceptor interceptor = interceptor();
        MockHttpServletRequest request = new MockHttpServletRequest("POST", "/payment/create");
        request.addHeader("X-Internal-Secret", INTERNAL);
        MockHttpServletResponse response = new MockHttpServletResponse();
        HandlerMethod handler = new HandlerMethod(new Endpoint(),
                Endpoint.class.getDeclaredMethod("internalOperation"));

        assertEquals(true, interceptor.preHandle(request, response, handler));
    }

    private AuthInterceptor interceptor() throws Exception {
        ObjectProvider<UserClient> provider = mock(ObjectProvider.class);
        AuthInterceptor interceptor = new AuthInterceptor(new ObjectMapper(), mock(JwtUtil.class), provider);
        Field field = AuthInterceptor.class.getDeclaredField("internalSecret");
        field.setAccessible(true);
        field.set(interceptor, INTERNAL);
        return interceptor;
    }

    static class Endpoint {
        @InternalApi
        public void internalOperation() {
        }
    }
}
