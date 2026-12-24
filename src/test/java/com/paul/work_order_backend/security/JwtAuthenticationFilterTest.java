package com.paul.work_order_backend.security;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.when;

import com.paul.work_order_backend.common.ApiExceptionHandler;
import com.paul.work_order_backend.entity.UserRole;
import com.paul.work_order_backend.repository.AppUserRepository;
import java.util.List;
import java.util.Optional;
import org.junit.jupiter.api.Test;
import org.springframework.http.converter.json.JacksonJsonHttpMessageConverter;
import org.springframework.mock.web.MockFilterChain;
import org.springframework.mock.web.MockHttpServletRequest;
import org.springframework.mock.web.MockHttpServletResponse;
import org.springframework.transaction.CannotCreateTransactionException;
import org.springframework.web.context.support.StaticWebApplicationContext;
import org.springframework.web.servlet.mvc.method.annotation.ExceptionHandlerExceptionResolver;

class JwtAuthenticationFilterTest {

    /** Clients drop their session on 401, so a database failure must not look like a bad token. */
    @Test
    void databaseFailureWithAValidTokenIs500AndStopsTheRequest() throws Exception {
        JwtService jwt = mock(JwtService.class);
        when(jwt.parseAndVerify("good")).thenReturn(Optional.of(new JwtService.ParsedToken(31L, UserRole.FT, "jti")));
        AppUserRepository users = mock(AppUserRepository.class);
        when(users.findActiveById(31L)).thenThrow(new CannotCreateTransactionException("pool timeout"));

        MockHttpServletRequest request = new MockHttpServletRequest("GET", "/tickets");
        request.addHeader("Authorization", "Bearer good");
        MockHttpServletResponse response = new MockHttpServletResponse();
        MockFilterChain chain = new MockFilterChain();
        new JwtAuthenticationFilter(jwt, users, apiErrors()).doFilter(request, response, chain);

        assertThat(response.getStatus()).isEqualTo(500);
        assertThat(response.getContentAsString()).contains("\"code\":\"INTERNAL_ERROR\"").doesNotContain("pool timeout");
        assertThat(chain.getRequest()).as("the request goes no further").isNull();
    }

    private static ExceptionHandlerExceptionResolver apiErrors() {
        StaticWebApplicationContext context = new StaticWebApplicationContext();
        context.registerSingleton("apiExceptionHandler", ApiExceptionHandler.class);
        context.refresh();
        ExceptionHandlerExceptionResolver resolver = new ExceptionHandlerExceptionResolver();
        resolver.setApplicationContext(context);
        resolver.setMessageConverters(List.of(new JacksonJsonHttpMessageConverter()));
        resolver.afterPropertiesSet();
        return resolver;
    }
}
