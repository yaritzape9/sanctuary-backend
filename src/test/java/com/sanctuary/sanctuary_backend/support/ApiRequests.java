package com.sanctuary.sanctuary_backend.support;

import com.sanctuary.sanctuary_backend.config.JwtUtil;
import com.sanctuary.sanctuary_backend.model.Role;
import org.springframework.http.HttpMethod;
import org.springframework.http.MediaType;
import org.springframework.test.web.servlet.ResultMatcher;
import org.springframework.test.web.servlet.request.MockHttpServletRequestBuilder;

import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.request;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

/** Request and response helpers shared by the controller tests. */
public final class ApiRequests {

    private ApiRequests() {
    }

    /** Authorization header value for a logged-in user. */
    public static String bearer(JwtUtil jwtUtil, String userId) {
        return "Bearer " + jwtUtil.generateToken(userId, Role.USER);
    }

    public static MockHttpServletRequestBuilder postJson(String path, String body) {
        return json(HttpMethod.POST, path, body);
    }

    public static MockHttpServletRequestBuilder json(HttpMethod method, String path, String body) {
        return request(method, path)
            .contentType(MediaType.APPLICATION_JSON)
            .accept(MediaType.APPLICATION_JSON)
            .content(body);
    }

    /** 400 naming exactly these fields, e.g. invalidFields("email, password"). */
    public static ResultMatcher invalidFields(String names) {
        return ResultMatcher.matchAll(
            status().isBadRequest(),
            jsonPath("$.message").value("Invalid fields: " + names));
    }
}
