package com.lianpayhub;

import com.fasterxml.jackson.databind.ObjectMapper;
import com.lianpayhub.domain.ai.AceCreditRate;
import com.lianpayhub.domain.ai.AceModelPrice;
import com.lianpayhub.repository.AceCreditRateRepository;
import com.lianpayhub.repository.AceModelPriceRepository;
import com.lianpayhub.service.ai.AcePricingCatalogService;
import java.util.Collections;
import java.util.Optional;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.http.MediaType;
import org.springframework.test.util.ReflectionTestUtils;
import org.springframework.test.web.client.MockRestServiceServer;
import org.springframework.web.client.RestTemplate;
import static org.junit.jupiter.api.Assertions.*;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.*;
import static org.springframework.test.web.client.match.MockRestRequestMatchers.requestTo;
import static org.springframework.test.web.client.response.MockRestResponseCreators.withSuccess;

class AcePricingCatalogServiceTest {
    private AceModelPriceRepository models;
    private AceCreditRateRepository rates;
    private AcePricingCatalogService service;
    private MockRestServiceServer upstream;

    @BeforeEach void setUp() {
        models = mock(AceModelPriceRepository.class);
        rates = mock(AceCreditRateRepository.class);
        service = new AcePricingCatalogService(new ObjectMapper(), models, rates);
        RestTemplate client = (RestTemplate) ReflectionTestUtils.getField(service, "client");
        upstream = MockRestServiceServer.bindTo(client).build();
        when(models.findByModelKey(any())).thenReturn(Optional.empty());
        when(models.findAll()).thenReturn(Collections.emptyList());
        when(models.save(any(AceModelPrice.class))).thenAnswer(call -> call.getArgument(0));
        when(rates.findBySourceId(any())).thenReturn(Optional.empty());
        when(rates.save(any(AceCreditRate.class))).thenAnswer(call -> call.getArgument(0));
    }

    @Test void refreshStoresTokenUnitAndMeteredPricingAsAceCatalogValues() {
        upstream.expect(requestTo(AcePricingCatalogService.CATALOG_URL)).andRespond(withSuccess(
                "{\"items\":[" +
                        "{\"key\":\"chat:gpt-x\",\"id\":\"gpt-x\",\"name\":\"gpt-x\",\"provider\":\"OpenAI\",\"modality\":\"chat\",\"unit\":\"1M tokens\",\"pricing\":{\"kind\":\"tokens\",\"input_credits\":2,\"output_credits\":4}}," +
                        "{\"key\":\"image:img-x\",\"id\":\"img-x\",\"name\":\"img-x\",\"provider\":\"Image Lab\",\"modality\":\"image\",\"unit\":\"per image\",\"pricing\":{\"kind\":\"unit\",\"min_credits\":1,\"max_credits\":1}}," +
                        "{\"key\":\"video:vid-x\",\"id\":\"vid-x\",\"name\":\"vid-x\",\"provider\":\"Video Lab\",\"modality\":\"video\",\"unit\":\"per second\",\"pricing\":{\"kind\":\"metered\",\"min_credits\":0.2,\"max_credits\":0.5}}]," +
                        "\"rates\":[{\"id\":\"tier-1\",\"amount\":40,\"price\":7,\"rate\":0.175}]}",
                MediaType.APPLICATION_JSON));

        java.util.Map<String, Object> result = service.refresh();

        assertEquals(3, result.get("modelCount"));
        assertEquals(1, result.get("rateCount"));
        verify(models, times(3)).save(any(AceModelPrice.class));
        verify(rates).save(any(AceCreditRate.class));
        upstream.verify();
    }
}
