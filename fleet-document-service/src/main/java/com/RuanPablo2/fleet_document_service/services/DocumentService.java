package com.RuanPablo2.fleet_document_service.services;

import com.RuanPablo2.fleet_document_service.dtos.QuoteApprovedEventDTO;
import com.lowagie.text.pdf.BaseFont;
import com.ruanpablo2.fleet_common.dtos.DocumentGeneratedEventDTO;
import com.ruanpablo2.fleet_common.exceptions.ResourceNotFoundException;
import com.ruanpablo2.fleet_common.exceptions.UnauthorizedAccessException;
import org.springframework.amqp.rabbit.core.RabbitTemplate;
import org.springframework.core.io.ClassPathResource;
import org.springframework.stereotype.Service;
import org.thymeleaf.TemplateEngine;
import org.thymeleaf.context.Context;
import org.xhtmlrenderer.pdf.ITextRenderer;

import java.io.ByteArrayOutputStream;
import java.math.BigDecimal;
import java.text.NumberFormat;
import java.time.LocalDate;
import java.time.ZoneId;
import java.time.format.DateTimeFormatter;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.concurrent.ConcurrentHashMap;

@Service
public class DocumentService {

    private static final Locale PT_BR = Locale.of("pt", "BR");
    private static final ZoneId BRASILIA = ZoneId.of("America/Sao_Paulo");
    private static final DateTimeFormatter ISSUE_DATE = DateTimeFormatter.ofPattern("dd 'de' MMMM 'de' yyyy", PT_BR);

    private final TemplateEngine templateEngine;
    private final RabbitTemplate rabbitTemplate;

    private record StoredProposal(String brokerEmail, byte[] content) {}

    private final Map<Long, StoredProposal> pdfCache = new ConcurrentHashMap<>();

    public DocumentService(TemplateEngine templateEngine, RabbitTemplate rabbitTemplate) {
        this.templateEngine = templateEngine;
        this.rabbitTemplate = rabbitTemplate;
    }

    public void generatePdf(QuoteApprovedEventDTO event) {
        System.out.println("⚙️ [DOCUMENT] Starting PDF generation for quotation: " + event.quoteId());

        try {
            NumberFormat currencyFormatter = NumberFormat.getInstance(PT_BR);
            currencyFormatter.setMinimumFractionDigits(2);
            currencyFormatter.setMaximumFractionDigits(2);
            NumberFormat percentageFormatter = NumberFormat.getInstance(PT_BR);
            percentageFormatter.setMaximumFractionDigits(2);

            LocalDate issueDate = LocalDate.now(BRASILIA);

            Context context = new Context();
            context.setVariable("quoteId", formatProposalNumber(event.quoteId(), issueDate));
            context.setVariable("date", formatIssueDate(issueDate));
            context.setVariable("customerName", event.customerName());
            context.setVariable("customerCnpj", event.customerCnpj());
            context.setVariable("brokerName", event.brokerName());
            context.setVariable("totalPremium", currencyFormatter.format(event.totalPremium()));
            context.setVariable("totalFipe", currencyFormatter.format(event.totalFipe()));

            context.setVariable("vehicles", event.vehicles().stream().map(v -> {
                Map<String, Object> vehicleMap = new java.util.HashMap<>();
                vehicleMap.put("modelName", v.modelName());
                vehicleMap.put("year", v.year());
                vehicleMap.put("licensePlate", v.licensePlate());
                vehicleMap.put("fipeValue", currencyFormatter.format(v.fipeValue()));
                vehicleMap.put("calculatedPremium", currencyFormatter.format(v.calculatedPremium()));

                List<Map<String, String>> coveragesMap = v.coverages().stream().map(c -> {
                    Map<String, String> cMap = new java.util.HashMap<>();
                    String coverageName = switch (c.type()) {
                        case "CASCO" -> "Casco (Compreensiva)";
                        case "RCF_DM" -> "RCF - Danos Materiais";
                        case "RCF_DC" -> "RCF - Danos Corporais";
                        case "RCF_DMO" -> "RCF - Danos Morais";
                        case "APP_MORTE" -> "APP - Morte/Invalidez";
                        default -> c.type();
                    };
                    cMap.put("name", coverageName);

                    if (c.fipePercentage() != null && c.fipePercentage().compareTo(BigDecimal.ZERO) > 0) {
                        cMap.put("limit", percentageFormatter.format(c.fipePercentage()) + "% da FIPE");
                    } else if (c.limitAmount() != null) {
                        cMap.put("limit", "R$ " + currencyFormatter.format(c.limitAmount()));
                    } else {
                        cMap.put("limit", "Contratado");
                    }
                    return cMap;
                }).toList();

                vehicleMap.put("coverages", coveragesMap);
                return vehicleMap;
            }).toList());

            String htmlContent = templateEngine.process("proposta", context);

            ByteArrayOutputStream outputStream = new ByteArrayOutputStream();
            ITextRenderer renderer = new ITextRenderer();

            String fontPath = new ClassPathResource("fonts/arial.ttf").getURL().toString();
            renderer.getFontResolver().addFont(fontPath, BaseFont.IDENTITY_H, BaseFont.EMBEDDED);

            renderer.setDocumentFromString(htmlContent);
            renderer.layout();
            renderer.createPDF(outputStream);

            byte[] pdfBytes = outputStream.toByteArray();

            pdfCache.put(event.quoteId(), new StoredProposal(event.brokerEmail(), pdfBytes));

            System.out.println("✅ [DOCUMENT] PDF successfully generated and saved in MEMORY.");

            DocumentGeneratedEventDTO notificationEvent = new DocumentGeneratedEventDTO(
                    event.quoteId(),
                    event.brokerEmail(),
                    event.customerName(),
                    "IN_MEMORY"
            );

            rabbitTemplate.convertAndSend("fleet.document.events", "document.generated.key", notificationEvent);
            System.out.println("📤 [DOCUMENT] Event sent to Notification Service.");

        } catch (Exception e) {
            throw new IllegalStateException("Error generating PDF for quote " + event.quoteId(), e);
        }
    }

    static String formatProposalNumber(Long quoteId, LocalDate issueDate) {
        return String.format("%d-%05d", issueDate.getYear(), quoteId);
    }

    static String formatIssueDate(LocalDate date) {
        return date.format(ISSUE_DATE);
    }

    public byte[] getProposalBytes(Long quoteId, String loggedBrokerEmail) {
        StoredProposal proposal = pdfCache.get(quoteId);

        if (proposal == null) {
            System.err.println("🚨 [DOCUMENT] Download failed: File not found in memory for Quote ID " + quoteId);
            throw new ResourceNotFoundException("Proposal file not found for Quote ID: " + quoteId, "DOC_404");
        }

        if (loggedBrokerEmail == null || !loggedBrokerEmail.equals(proposal.brokerEmail())) {
            throw new UnauthorizedAccessException("Access denied: You do not have permission to download this proposal.", "DOC_403");
        }

        return proposal.content();
    }
}