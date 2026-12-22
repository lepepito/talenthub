package ma.talenthub;

import static org.assertj.core.api.Assertions.assertThat;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.patch;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.cookie;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import jakarta.servlet.http.Cookie;
import java.util.Map;
import ma.talenthub.support.IntegrationTest;
import org.junit.jupiter.api.Test;
import org.springframework.http.MediaType;

class AuthFlowIT extends IntegrationTest {

    @Test
    void registrationOpensASessionAndTheTokenIdentifiesTheUser() throws Exception {
        Tenant acme = registerCompany("Atlas Conseil");

        mvc.perform(as(acme, get("/api/v1/me")))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.user.email").value(acme.email()))
                .andExpect(jsonPath("$.user.role").value("COMPANY_ADMIN"))
                .andExpect(jsonPath("$.company.slug").value(acme.slug()));
    }

    @Test
    void protectedRoutesRequireAValidToken() throws Exception {
        mvc.perform(get("/api/v1/me")).andExpect(status().isUnauthorized())
                .andExpect(jsonPath("$.code").value("auth.required"));
        mvc.perform(get("/api/v1/me").header("Authorization", "Bearer nimporte.quoi.ici"))
                .andExpect(status().isUnauthorized());
    }

    @Test
    void loginRejectsAWrongPasswordThenLocksTheAddressForAMoment() throws Exception {
        Tenant acme = registerCompany("Sahara Tech");
        String wrong = json.writeValueAsString(Map.of("email", acme.email(), "password", "pas-le-bon-mot"));

        for (int attempt = 0; attempt < 5; attempt++) {
            mvc.perform(post("/api/v1/auth/login").contentType(MediaType.APPLICATION_JSON).content(wrong))
                    .andExpect(status().isUnauthorized())
                    .andExpect(jsonPath("$.code").value("auth.invalid_credentials"));
        }
        mvc.perform(post("/api/v1/auth/login").contentType(MediaType.APPLICATION_JSON).content(wrong))
                .andExpect(status().isTooManyRequests())
                .andExpect(jsonPath("$.code").value("rate_limit.exceeded"));
    }

    @Test
    void theSameEmailCannotRegisterTwice() throws Exception {
        Tenant acme = registerCompany("Rif Industrie");

        mvc.perform(post("/api/v1/auth/register").contentType(MediaType.APPLICATION_JSON)
                        .content(json.writeValueAsString(Map.of("companyName", "Autre", "companyType", "AGENCY",
                                "fullName", "Autre Admin", "email", acme.email().toUpperCase(),
                                "password", "motdepasse-456"))))
                .andExpect(status().isConflict())
                .andExpect(jsonPath("$.code").value("auth.email_taken"));
    }

    @Test
    void refreshRotatesTheTokenAndReusingAnOldOneClosesTheSession() throws Exception {
        Tenant acme = registerCompany("Oriental Services");
        Cookie first = new Cookie("th_refresh", acme.refreshCookie());

        var second = mvc.perform(post("/api/v1/auth/refresh").cookie(first).header("X-Requested-With", "talenthub"))
                .andExpect(status().isOk())
                .andExpect(cookie().httpOnly("th_refresh", true))
                .andReturn().getResponse().getCookie("th_refresh");
        assertThat(second.getValue()).isNotEqualTo(first.getValue());

        // L'ancien jeton revient : toute la famille est révoquée, y compris le nouveau.
        mvc.perform(post("/api/v1/auth/refresh").cookie(first).header("X-Requested-With", "talenthub"))
                .andExpect(status().isUnauthorized());
        mvc.perform(post("/api/v1/auth/refresh").cookie(second).header("X-Requested-With", "talenthub"))
                .andExpect(status().isUnauthorized());
    }

    @Test
    void anExpiredAccessTokenDoesNotBlockTheRefresh() throws Exception {
        Tenant acme = registerCompany("Fès Digital");

        mvc.perform(post("/api/v1/auth/refresh").cookie(new Cookie("th_refresh", acme.refreshCookie()))
                        .header("X-Requested-With", "talenthub").header("Authorization", "Bearer perime"))
                .andExpect(status().isOk());
    }

    @Test
    void refreshWithoutTheClientHeaderIsRefused() throws Exception {
        Tenant acme = registerCompany("Gharb Agro");

        mvc.perform(post("/api/v1/auth/refresh").cookie(new Cookie("th_refresh", acme.refreshCookie())))
                .andExpect(status().isForbidden());
    }

    @Test
    void anAdminManagesTheTeamAndDeactivationClosesTheSessions() throws Exception {
        Tenant acme = registerCompany("Souss Logistique");
        String email = "recruteur-" + acme.slug() + "@exemple.ma";

        String created = mvc.perform(as(acme, post("/api/v1/users")).contentType(MediaType.APPLICATION_JSON)
                        .content(json.writeValueAsString(Map.of("email", email, "fullName", "Salma Recruteuse",
                                "role", "RECRUITER", "password", "motdepasse-789"))))
                .andExpect(status().isCreated())
                .andReturn().getResponse().getContentAsString();
        String recruiterId = read(created).path("id").asString();

        var login = mvc.perform(post("/api/v1/auth/login").contentType(MediaType.APPLICATION_JSON)
                        .content(json.writeValueAsString(Map.of("email", email, "password", "motdepasse-789"))))
                .andExpect(status().isOk())
                .andReturn().getResponse();
        String recruiterToken = read(login.getContentAsString()).path("accessToken").asString();

        // Un recruteur ne gère pas l'équipe.
        mvc.perform(post("/api/v1/users").header("Authorization", "Bearer " + recruiterToken)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(json.writeValueAsString(Map.of("email", "x@exemple.ma", "fullName", "X",
                                "role", "RECRUITER", "password", "motdepasse-000"))))
                .andExpect(status().isForbidden());

        mvc.perform(as(acme, patch("/api/v1/users/{id}", recruiterId)).contentType(MediaType.APPLICATION_JSON)
                        .content("{\"active\":false}"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.active").value(false));

        mvc.perform(post("/api/v1/auth/refresh").cookie(login.getCookie("th_refresh"))
                        .header("X-Requested-With", "talenthub"))
                .andExpect(status().isUnauthorized());
    }

    @Test
    void theAdminCannotRemoveTheirOwnRights() throws Exception {
        Tenant acme = registerCompany("Tadla Énergie");

        mvc.perform(as(acme, patch("/api/v1/users/{id}", acme.adminId())).contentType(MediaType.APPLICATION_JSON)
                        .content("{\"role\":\"RECRUITER\"}"))
                .andExpect(status().isConflict())
                .andExpect(jsonPath("$.code").value("user.self_change"));
    }

    @Test
    void sensitiveActionsAreWrittenToTheAuditLog() throws Exception {
        Tenant acme = registerCompany("Draa Mines");

        String page = mvc.perform(as(acme, get("/api/v1/audit-events")))
                .andExpect(status().isOk())
                .andReturn().getResponse().getContentAsString();

        assertThat(read(page).path("items").findValuesAsString("action")).contains("company.registered");
        assertThat(read(page).path("items").path(0).path("actorName").asString()).isEqualTo("Admin Draa Mines");
    }
}
