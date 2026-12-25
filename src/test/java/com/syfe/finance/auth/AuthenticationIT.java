package com.syfe.finance.auth;

import com.syfe.finance.category.CategoryService;
import com.syfe.finance.domain.AppUser;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.test.web.server.LocalServerPort;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.test.context.bean.override.mockito.MockitoSpyBean;
import org.springframework.test.util.AopTestUtils;

import java.io.IOException;
import java.net.URI;
import java.net.http.HttpClient;
import java.net.http.HttpRequest;
import java.net.http.HttpResponse;
import java.util.UUID;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.doAnswer;

/** Run against a disposable PostgreSQL database with ./mvnw -Dtest=AuthenticationIT test. */
@SpringBootTest(webEnvironment = SpringBootTest.WebEnvironment.RANDOM_PORT,
        properties = {"server.address=127.0.0.1", "server.servlet.session.cookie.secure=true"})
class AuthenticationIT {
    @LocalServerPort int port;
    @Autowired JdbcTemplate jdbc;
    @MockitoSpyBean CategoryService categories;
    private final HttpClient client = HttpClient.newHttpClient();
    private final String email = UUID.randomUUID() + "@example.com";
    private final String register = AuthenticationTest.REGISTER.replace("alex@example.com", email);
    private final String login = AuthenticationTest.LOGIN.replace("alex@example.com", email.toUpperCase(java.util.Locale.ROOT));

    @Test
    void verifiesDatabaseAndSessionLifecycle() throws Exception {
        var created = post("register", register, null, 201);
        assertThat(created.headers().firstValue("Set-Cookie")).isEmpty();
        assertThat(jdbc.queryForObject("""
                select count(*) from category c join app_user u on u.id=c.user_id
                where u.username=? and not c.is_custom
                """, Integer.class, email)).isEqualTo(7);
        post("register", register.replace(email, email.toUpperCase(java.util.Locale.ROOT)), null, 409);

        var wrong = post("login", login.replace("ExamplePass123", "incorrect"), null, 401);
        var missing = post("login", login.replace("@EXAMPLE.COM", "@OTHER.EXAMPLE"), null, 401);
        assertThat(wrong.body()).isEqualTo(missing.body());
        String first = session(post("login", login, null, 200));
        String rotated = session(post("login", login, first, 200));
        assertThat(rotated).isNotEqualTo(first);
        post("logout", "", first, 401);
        var loggedOut = post("logout", "", rotated, 200);
        assertThat(loggedOut.headers().allValues("Set-Cookie")).anyMatch(value -> value.contains("Max-Age=0"));
        post("logout", "", rotated, 401);
    }

    @Test
    void failedDefaultInsertRollsBackEntireRegistration() throws Exception {
        CategoryService target = AopTestUtils.getUltimateTargetObject(categories);
        doAnswer(call -> {
            AppUser user = call.getArgument(0);
            jdbc.update("insert into category(user_id,name,type,is_custom) values (?, 'Salary', 'INCOME', false)",
                    user.getId());
            return call.callRealMethod();
        }).when(target).seedDefaults(any());
        post("register", register, null, 409);
        assertThat(jdbc.queryForObject("select count(*) from app_user where username=?", Integer.class, email))
                .isZero();
    }

    private String session(HttpResponse<String> response) {
        String cookie = response.headers().firstValue("Set-Cookie").orElseThrow();
        assertThat(cookie).startsWith("JSESSIONID=").contains("HttpOnly", "Secure", "SameSite=Lax");
        return cookie.split(";", 2)[0];
    }

    private HttpResponse<String> post(String path, String body, String cookie, int expected)
            throws IOException, InterruptedException {
        var request = HttpRequest.newBuilder(URI.create("http://127.0.0.1:" + port + "/api/auth/" + path))
                .header("Content-Type", "application/json")
                .POST(HttpRequest.BodyPublishers.ofString(body));
        if (cookie != null) request.header("Cookie", cookie);
        var response = client.send(request.build(), HttpResponse.BodyHandlers.ofString());
        assertThat(response.statusCode()).as("%s %s", path, response.body()).isEqualTo(expected);
        return response;
    }
}
