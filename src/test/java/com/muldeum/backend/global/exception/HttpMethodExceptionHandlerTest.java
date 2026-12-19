package com.muldeum.backend.global.exception;

import org.junit.jupiter.api.Test;
import org.springframework.http.HttpHeaders;
import org.springframework.test.web.servlet.setup.MockMvcBuilders;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RestController;

import static org.hamcrest.Matchers.containsString;
import static org.hamcrest.Matchers.not;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.*;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.*;

class HttpMethodExceptionHandlerTest {
    @Test
    void unsupportedMethodPreservesAllowHeaderAndCommonErrorBody() throws Exception {
        var mvc = MockMvcBuilders.standaloneSetup(new MethodController())
                .setControllerAdvice(new GlobalExceptionHandler()).build();

        mvc.perform(delete("/method-test"))
                .andExpect(status().isMethodNotAllowed())
                .andExpect(header().string(HttpHeaders.ALLOW, containsString("GET")))
                .andExpect(header().string(HttpHeaders.ALLOW, containsString("POST")))
                .andExpect(header().string(HttpHeaders.ALLOW, not(containsString("DELETE"))))
                .andExpect(jsonPath("$.isSuccess").value(false))
                .andExpect(jsonPath("$.code").value("COMMON405"))
                .andExpect(jsonPath("$.result").isEmpty());

        mvc.perform(get("/method-test")).andExpect(status().isOk());
        mvc.perform(post("/method-test")).andExpect(status().isOk());
    }

    @RestController
    static class MethodController {
        @GetMapping("/method-test") String get() { return "ok"; }
        @PostMapping("/method-test") String post() { return "ok"; }
    }
}
