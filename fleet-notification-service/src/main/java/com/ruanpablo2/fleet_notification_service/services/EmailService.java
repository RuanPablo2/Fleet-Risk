package com.ruanpablo2.fleet_notification_service.services;

import jakarta.mail.internet.MimeMessage;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.core.io.ByteArrayResource;
import org.springframework.http.HttpEntity;
import org.springframework.http.HttpHeaders;
import org.springframework.http.HttpMethod;
import org.springframework.mail.javamail.JavaMailSender;
import org.springframework.mail.javamail.MimeMessageHelper;
import org.springframework.stereotype.Service;
import org.springframework.web.client.RestTemplate;
import org.thymeleaf.TemplateEngine;
import org.thymeleaf.context.Context;

import java.time.Year;
import java.time.ZoneId;

@Service
public class EmailService {

    private static final ZoneId BRASILIA = ZoneId.of("America/Sao_Paulo");

    private final JavaMailSender mailSender;
    private final TemplateEngine templateEngine;
    private final RestTemplate restTemplate;

    @Value("${spring.mail.username}")
    private String fromEmail;

    public EmailService(JavaMailSender mailSender, TemplateEngine templateEngine) {
        this.mailSender = mailSender;
        this.templateEngine = templateEngine;
        this.restTemplate = new RestTemplate();
    }

    public void sendProposalEmail(String to, String customerName, Long quoteId, String filePath) {
        try {
            MimeMessage message = mailSender.createMimeMessage();
            MimeMessageHelper helper = new MimeMessageHelper(message, true, "UTF-8");

            Context thymeleafContext = new Context();
            thymeleafContext.setVariable("customerName", customerName);
            thymeleafContext.setVariable("quoteId", quoteId);
            thymeleafContext.setVariable("year", Year.now(BRASILIA).getValue());

            String htmlBody = templateEngine.process("email-proposal", thymeleafContext);

            helper.setFrom(fromEmail);
            helper.setTo(to);
            helper.setSubject("📄 Proposta Comercial Disponível - FleetRisk Seguros");
            helper.setText(htmlBody, true);

            String documentServiceUrl = "http://fleet-document-service:8084/api/v1/documents/quotes/" + quoteId + "/download";

            HttpHeaders headers = new HttpHeaders();
            headers.set("X-Broker-Email", to);
            byte[] pdfBytes = restTemplate.exchange(documentServiceUrl, HttpMethod.GET, new HttpEntity<>(headers), byte[].class).getBody();

            if (pdfBytes != null) {
                ByteArrayResource pdfAttachment = new ByteArrayResource(pdfBytes);
                helper.addAttachment("Proposta_FleetRisk_" + quoteId + ".pdf", pdfAttachment);
            } else {
                System.err.println("🚨 Warning: Could not fetch PDF bytes from Document Service.");
            }

            mailSender.send(message);
            System.out.println("📧 Commercial Proposal email sent successfully via Thymeleaf to: " + to);

        } catch (Exception e) {
            throw new IllegalStateException("Error sending proposal email for quote " + quoteId, e);
        }
    }
}