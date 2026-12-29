package com.ruanpablo2.fleet_notification_service.services;

import jakarta.mail.Session;
import jakarta.mail.internet.MimeMessage;
import org.junit.jupiter.api.Test;
import org.springframework.http.MediaType;
import org.springframework.mail.javamail.JavaMailSender;
import org.springframework.test.util.ReflectionTestUtils;
import org.springframework.test.web.client.MockRestServiceServer;
import org.springframework.web.client.RestTemplate;
import org.thymeleaf.TemplateEngine;
import org.thymeleaf.context.IContext;

import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyString;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;
import static org.springframework.test.web.client.match.MockRestRequestMatchers.header;
import static org.springframework.test.web.client.match.MockRestRequestMatchers.requestTo;
import static org.springframework.test.web.client.response.MockRestResponseCreators.withSuccess;

class EmailServiceTest {

    @Test
    void sendProposalEmail_ShouldFetchPdfAsTheOwnerBroker() {
        JavaMailSender mailSender = mock(JavaMailSender.class);
        TemplateEngine templateEngine = mock(TemplateEngine.class);
        MimeMessage message = new MimeMessage((Session) null);
        when(mailSender.createMimeMessage()).thenReturn(message);
        when(templateEngine.process(anyString(), any(IContext.class))).thenReturn("<p>Proposta</p>");

        EmailService emailService = new EmailService(mailSender, templateEngine);
        ReflectionTestUtils.setField(emailService, "fromEmail", "noreply@example.com");
        RestTemplate restTemplate = (RestTemplate) ReflectionTestUtils.getField(emailService, "restTemplate");
        MockRestServiceServer server = MockRestServiceServer.createServer(restTemplate);
        server.expect(requestTo("http://fleet-document-service:8084/api/v1/documents/quotes/1/download"))
                .andExpect(header("X-Broker-Email", "dono@example.com"))
                .andRespond(withSuccess(new byte[]{1, 2, 3}, MediaType.APPLICATION_PDF));

        emailService.sendProposalEmail("dono@example.com", "Viação Estrela", 1L, "IN_MEMORY");

        server.verify();
        verify(mailSender).send(message);
    }

    @Test
    void sendProposalEmail_ShouldPropagateFailures() {
        JavaMailSender mailSender = mock(JavaMailSender.class);
        when(mailSender.createMimeMessage()).thenThrow(new RuntimeException("smtp offline"));
        EmailService emailService = new EmailService(mailSender, mock(TemplateEngine.class));

        assertThrows(IllegalStateException.class,
                () -> emailService.sendProposalEmail("dono@example.com", "Viação Estrela", 1L, "IN_MEMORY"));
    }
}
