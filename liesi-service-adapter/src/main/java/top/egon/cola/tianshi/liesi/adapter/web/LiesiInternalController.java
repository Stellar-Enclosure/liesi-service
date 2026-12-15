package top.egon.cola.tianshi.liesi.adapter.web;

import jakarta.validation.Valid;
import lombok.RequiredArgsConstructor;
import org.springframework.http.HttpHeaders;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestHeader;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;
import top.egon.cola.tianshi.liesi.application.LiesiAppMarketingApplicationService;
import top.egon.cola.tianshi.liesi.common.LiesiApiResponse;
import top.egon.cola.tianshi.liesi.common.LiesiLocale;
import top.egon.cola.tianshi.liesi.facade.dto.app.CampaignClaimResultDTO;
import top.egon.cola.tianshi.liesi.facade.dto.internal.InternalTriggerCampaignRequest;

@RestController
@RequestMapping("/api/v1/liesi/internal")
@RequiredArgsConstructor
public class LiesiInternalController {

    private final LiesiAppMarketingApplicationService appMarketingService;

    @PostMapping("/campaigns/trigger")
    public LiesiApiResponse<CampaignClaimResultDTO> triggerCampaign(
            @Valid @RequestBody InternalTriggerCampaignRequest request,
            @RequestHeader(name = HttpHeaders.ACCEPT_LANGUAGE, required = false) String acceptLanguage
    ) {
        LiesiLocale locale = LiesiLocale.fromAcceptLanguage(acceptLanguage);
        CampaignClaimResultDTO result = appMarketingService.triggerCampaignInternal(request, locale);
        return LiesiApiResponse.ok(result, locale);
    }
}
