package top.egon.cola.tianshi.liesi.adapter.web;

import jakarta.validation.Valid;
import lombok.RequiredArgsConstructor;
import org.springframework.http.HttpHeaders;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestHeader;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;
import top.egon.cola.tianshi.liesi.application.LiesiAppMarketingApplicationService;
import top.egon.cola.tianshi.liesi.common.LiesiApiResponse;
import top.egon.cola.tianshi.liesi.common.LiesiLocale;
import top.egon.cola.tianshi.liesi.common.auth.CustomerPrincipal;
import top.egon.cola.tianshi.liesi.facade.dto.app.AppCampaignDTO;
import top.egon.cola.tianshi.liesi.facade.dto.app.BindReferralRequest;
import top.egon.cola.tianshi.liesi.facade.dto.app.BindReferralResultDTO;
import top.egon.cola.tianshi.liesi.facade.dto.app.CampaignClaimResultDTO;
import top.egon.cola.tianshi.liesi.facade.dto.app.MyReferralProfileDTO;
import top.egon.cola.tianshi.liesi.facade.dto.app.QualifyReferralRequest;
import top.egon.cola.tianshi.liesi.facade.dto.app.QualifyReferralResultDTO;
import top.egon.cola.tianshi.liesi.facade.dto.app.RedeemCodeRequest;
import top.egon.cola.tianshi.liesi.facade.dto.app.RedeemCodeResultDTO;

import java.util.List;

@RestController
@RequestMapping("/api/v1/liesi/app")
@RequiredArgsConstructor
public class LiesiAppController {

    private final LiesiAppMarketingApplicationService appMarketingService;

    @GetMapping("/campaigns")
    public LiesiApiResponse<List<AppCampaignDTO>> listCampaigns(
            @AuthenticationPrincipal CustomerPrincipal customer,
            @RequestParam(name = "appCode", required = false) String appCode,
            @RequestHeader(name = HttpHeaders.ACCEPT_LANGUAGE, required = false) String acceptLanguage
    ) {
        LiesiLocale locale = LiesiLocale.fromAcceptLanguage(acceptLanguage);
        return LiesiApiResponse.ok(appMarketingService.listActiveCampaigns(customer, appCode, locale), locale);
    }

    @PostMapping("/campaigns/{campaignCode}/claim")
    public LiesiApiResponse<CampaignClaimResultDTO> claimCampaign(
            @AuthenticationPrincipal CustomerPrincipal customer,
            @PathVariable("campaignCode") String campaignCode,
            @RequestParam(name = "appCode", required = false) String appCode,
            @RequestHeader(name = HttpHeaders.ACCEPT_LANGUAGE, required = false) String acceptLanguage
    ) {
        LiesiLocale locale = LiesiLocale.fromAcceptLanguage(acceptLanguage);
        CampaignClaimResultDTO result = appMarketingService.claimCampaign(customer, campaignCode, appCode, locale);
        return LiesiApiResponse.ok(result, locale.pick("活动奖励领取成功", "Campaign reward claimed"));
    }

    @PostMapping("/redeem")
    public LiesiApiResponse<RedeemCodeResultDTO> redeemCode(
            @AuthenticationPrincipal CustomerPrincipal customer,
            @Valid @RequestBody RedeemCodeRequest request,
            @RequestHeader(name = HttpHeaders.ACCEPT_LANGUAGE, required = false) String acceptLanguage
    ) {
        LiesiLocale locale = LiesiLocale.fromAcceptLanguage(acceptLanguage);
        RedeemCodeResultDTO result = appMarketingService.redeemCode(customer, request, locale);
        return LiesiApiResponse.ok(result, locale.pick("兑换码核销成功", "Redeem code applied"));
    }

    @GetMapping("/referrals/me")
    public LiesiApiResponse<MyReferralProfileDTO> getMyReferrals(
            @AuthenticationPrincipal CustomerPrincipal customer,
            @RequestParam(name = "appCode", required = false) String appCode,
            @RequestHeader(name = HttpHeaders.ACCEPT_LANGUAGE, required = false) String acceptLanguage
    ) {
        LiesiLocale locale = LiesiLocale.fromAcceptLanguage(acceptLanguage);
        return LiesiApiResponse.ok(appMarketingService.getMyReferralProfile(customer, appCode), locale);
    }

    @PostMapping("/referrals/bind")
    public LiesiApiResponse<BindReferralResultDTO> bindReferral(
            @AuthenticationPrincipal CustomerPrincipal customer,
            @Valid @RequestBody BindReferralRequest request,
            @RequestHeader(name = HttpHeaders.ACCEPT_LANGUAGE, required = false) String acceptLanguage
    ) {
        LiesiLocale locale = LiesiLocale.fromAcceptLanguage(acceptLanguage);
        BindReferralResultDTO result = appMarketingService.bindReferral(customer, request);
        return LiesiApiResponse.ok(result, locale.pick("邀请关系绑定成功", "Referral bound"));
    }

    @PostMapping("/referrals/qualify")
    public LiesiApiResponse<QualifyReferralResultDTO> qualifyReferral(
            @AuthenticationPrincipal CustomerPrincipal customer,
            @RequestBody(required = false) QualifyReferralRequest request,
            @RequestHeader(name = HttpHeaders.ACCEPT_LANGUAGE, required = false) String acceptLanguage
    ) {
        LiesiLocale locale = LiesiLocale.fromAcceptLanguage(acceptLanguage);
        QualifyReferralResultDTO result = appMarketingService.qualifyReferral(customer, request);
        return LiesiApiResponse.ok(result, locale.pick("受邀任务达标，邀请人奖励已发放", "Referral qualified"));
    }
}
