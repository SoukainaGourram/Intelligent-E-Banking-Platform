package net.gourram.creditservice;

import net.gourram.creditservice.dto.TelegramLinkCodeResponse;
import net.gourram.creditservice.entities.Channel;
import net.gourram.creditservice.entities.CreditRequest;
import net.gourram.creditservice.entities.CreditStatus;
import net.gourram.creditservice.service.CreditMcpTools;
import net.gourram.creditservice.service.TelegramLinkService;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.http.MediaType;
import org.springframework.security.core.authority.SimpleGrantedAuthority;
import org.springframework.security.oauth2.jwt.JwtDecoder;
import org.springframework.test.context.bean.override.mockito.MockitoBean;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.setup.MockMvcBuilders;
import org.springframework.web.context.WebApplicationContext;

import java.math.BigDecimal;
import java.util.List;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.springframework.security.test.web.servlet.request.SecurityMockMvcRequestPostProcessors.jwt;
import static org.springframework.security.test.web.servlet.setup.SecurityMockMvcConfigurers.springSecurity;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.put;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

@SpringBootTest(properties = {
        "eureka.client.enabled=false",
        "spring.cloud.discovery.enabled=false"
})
class CreditServiceAndSecurityTests {

    @MockitoBean
    private JwtDecoder jwtDecoder;

    @Autowired
    private WebApplicationContext context;

    @Autowired
    private TelegramLinkService telegramLinkService;

    @Autowired
    private CreditMcpTools creditMcpTools;

    @Test
    void telegramLinkAndMcpCreditFlowEnforcesOwnership() {
        TelegramLinkCodeResponse codeResp = telegramLinkService.generateCode("client1");
        telegramLinkService.verifyAndLink(codeResp.code(), "tg-999");

        CreditRequest created = creditMcpTools.submitCreditRequest("tg-999", new BigDecimal("50000"), 24);
        assertThat(created.getReference()).startsWith("CR-");
        assertThat(created.getClientId()).isEqualTo("client1");
        assertThat(created.getChannel()).isEqualTo(Channel.TELEGRAM);
        assertThat(created.getStatus()).isEqualTo(CreditStatus.EN_ATTENTE);

        List<CreditRequest> mine = creditMcpTools.getMyCreditRequests("tg-999");
        assertThat(mine).extracting(CreditRequest::getReference).contains(created.getReference());

        TelegramLinkCodeResponse otherCode = telegramLinkService.generateCode("client2");
        telegramLinkService.verifyAndLink(otherCode.code(), "tg-888");
        assertThatThrownBy(() -> creditMcpTools.getMyCreditRequestByReference("tg-888", created.getReference()))
                .isInstanceOf(IllegalArgumentException.class);
    }

    @Test
    void serverSideAuthorizationRestrictsClientsAndAllowsConseiller() throws Exception {
        MockMvc mockMvc = MockMvcBuilders.webAppContextSetup(context)
                .apply(springSecurity())
                .build();

        var client1Jwt = jwt()
                .jwt(j -> j.subject("client1").claim("preferred_username", "client1"))
                .authorities(new SimpleGrantedAuthority("ROLE_CLIENT"));
        var client2Jwt = jwt()
                .jwt(j -> j.subject("client2").claim("preferred_username", "client2"))
                .authorities(new SimpleGrantedAuthority("ROLE_CLIENT"));
        var conseillerJwt = jwt()
                .jwt(j -> j.subject("conseiller1").claim("preferred_username", "conseiller1"))
                .authorities(new SimpleGrantedAuthority("ROLE_CONSEILLER"));

        String response = mockMvc.perform(post("/credits")
                        .with(client1Jwt)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"amount\":25000,\"durationMonths\":12}"))
                .andExpect(status().isCreated())
                .andReturn().getResponse().getContentAsString();

        String ref = response.split("\"reference\":\"")[1].split("\"")[0];

        // client1 cannot access conseiller endpoints
        mockMvc.perform(get("/credits").with(client1Jwt))
                .andExpect(status().isForbidden());
        mockMvc.perform(put("/credits/" + ref + "/decision")
                        .with(client1Jwt)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"accepted\":true,\"reason\":\"ok\"}"))
                .andExpect(status().isForbidden());

        // client2 cannot view client1's credit request
        mockMvc.perform(get("/credits/" + ref).with(client2Jwt))
                .andExpect(status().isForbidden());

        // conseiller can decide
        mockMvc.perform(put("/credits/" + ref + "/decision")
                        .with(conseillerJwt)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"accepted\":true,\"reason\":\"Dossier complet\"}"))
                .andExpect(status().isOk());
    }
}
