package com.ruanpablo2.fleet_quote_service.repositories;

import com.ruanpablo2.fleet_quote_service.entities.Quote;
import com.ruanpablo2.fleet_quote_service.entities.enums.QuoteStatus;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.data.jpa.test.autoconfigure.DataJpaTest;
import org.springframework.data.domain.PageRequest;

import static org.junit.jupiter.api.Assertions.assertEquals;

@DataJpaTest
class QuoteRepositoryTest {

    @Autowired
    private QuoteRepository repository;

    @Test
    void listingAndCounts_ShouldOnlyIncludeQuotesOfTheBrokerEmail() {
        Quote own = repository.save(quoteOf("dono@example.com"));
        repository.save(quoteOf("intruso@example.com"));

        var page = repository.findQuotesWithFilters("dono@example.com", null, null, PageRequest.of(0, 10));

        assertEquals(1, page.getTotalElements());
        assertEquals(own.getId(), page.getContent().get(0).getId());
        assertEquals(1, repository.countByBrokerEmailAndStatus("dono@example.com", QuoteStatus.PENDING));
    }

    private Quote quoteOf(String brokerEmail) {
        Quote quote = new Quote();
        quote.setCustomerName("Viação Estrela");
        quote.setCustomerCnpj("32.508.514/0001-49");
        quote.setBrokerName("Mesma Corretora");
        quote.setBrokerEmail(brokerEmail);
        quote.setStatus(QuoteStatus.PENDING);
        return quote;
    }
}
