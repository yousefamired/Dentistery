package com.dentistry;

import static org.assertj.core.api.Assertions.assertThat;

import com.jayway.jsonpath.JsonPath;
import com.jayway.jsonpath.PathNotFoundException;
import java.math.BigDecimal;
import java.nio.charset.StandardCharsets;
import org.springframework.mock.web.MockHttpServletResponse;

/** What the server answered, with short ways to check it. Paths look like "$.lines[0].price". */
public record Answer(MockHttpServletResponse response) {

    public int status() {
        return response.getStatus();
    }

    public String body() {
        return new String(response.getContentAsByteArray(), StandardCharsets.UTF_8);
    }

    /** Any 2xx. Shows the whole answer when it is something else. */
    public Answer ok() {
        assertThat(status()).as(body()).isBetween(200, 299);
        return this;
    }

    /** The expected refusal: a status, and the code the screen translates. */
    public Answer refused(int status, String code) {
        assertThat(status()).as(body()).isEqualTo(status);
        assertThat(this.<String>at("$.code")).isEqualTo(code);
        return this;
    }

    public <T> T at(String path) {
        return JsonPath.read(body(), path);
    }

    public boolean has(String path) {
        try {
            JsonPath.read(body(), path);
            return true;
        } catch (PathNotFoundException e) {
            return false;
        }
    }

    public long id() {
        return number("$.id").longValue();
    }

    /** For money: {@code assertThat(answer.number("$.total")).isEqualByComparingTo("2052")}. */
    public BigDecimal number(String path) {
        Object value = at(path);
        return value == null ? null : new BigDecimal(value.toString());
    }
}
