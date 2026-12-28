package com.RuanPablo2.fleet_document_service.controllers;

import com.RuanPablo2.fleet_document_service.services.DocumentService;
import org.springframework.http.HttpHeaders;
import org.springframework.http.MediaType;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.RequestHeader;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

@RestController
@RequestMapping("/api/v1/documents")
public class DocumentController {

    private final DocumentService documentService;

    public DocumentController(DocumentService documentService) {
        this.documentService = documentService;
    }

    @GetMapping("/quotes/{quoteId}/download")
    public ResponseEntity<byte[]> downloadProposal(
            @PathVariable Long quoteId,
            @RequestHeader("X-Broker-Email") String brokerEmail) {

        byte[] pdfBytes = documentService.getProposalBytes(quoteId, brokerEmail);
        String fileName = "Proposta_FleetRisk_" + quoteId + ".pdf";

        return ResponseEntity.ok()
                .contentType(MediaType.APPLICATION_PDF)
                .header(HttpHeaders.CONTENT_DISPOSITION, "attachment; filename=\"" + fileName + "\"")
                .body(pdfBytes);
    }
}