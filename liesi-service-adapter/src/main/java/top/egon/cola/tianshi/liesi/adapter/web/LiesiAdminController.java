package top.egon.cola.tianshi.liesi.adapter.web;

import jakarta.validation.Valid;
import lombok.RequiredArgsConstructor;
import org.springframework.http.HttpHeaders;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.web.bind.annotation.*;
import top.egon.cola.tianshi.liesi.application.LiesiAdminMarketingApplicationService;
import top.egon.cola.tianshi.liesi.common.LiesiApiResponse;
import top.egon.cola.tianshi.liesi.common.LiesiLocale;
import top.egon.cola.tianshi.liesi.common.auth.StaffPrincipal;
import top.egon.cola.tianshi.liesi.facade.dto.admin.*;

import java.util.List;

@RestController
@RequestMapping("/api/v1/liesi/admin")
@RequiredArgsConstructor
public class LiesiAdminController {

    private final LiesiAdminMarketingApplicationService adminService;

    @GetMapping("/overview")
    public LiesiApiResponse<AdminOverviewDTO> overview(
            @AuthenticationPrincipal StaffPrincipal staff,
            @RequestHeader(name = HttpHeaders.ACCEPT_LANGUAGE, required = false) String lang
    ) {
        LiesiLocale locale = LiesiLocale.fromAcceptLanguage(lang);
        return LiesiApiResponse.ok(adminService.getOverview(staff.tenantId()), locale);
    }

    @GetMapping("/campaigns")
    public LiesiApiResponse<List<AdminCampaignDTO>> listCampaigns(
            @AuthenticationPrincipal StaffPrincipal staff,
            @RequestHeader(name = HttpHeaders.ACCEPT_LANGUAGE, required = false) String lang
    ) {
        LiesiLocale locale = LiesiLocale.fromAcceptLanguage(lang);
        return LiesiApiResponse.ok(adminService.listCampaigns(staff.tenantId()), locale);
    }

    @PostMapping("/campaigns")
    public LiesiApiResponse<AdminCampaignDTO> createCampaign(
            @AuthenticationPrincipal StaffPrincipal staff,
            @Valid @RequestBody SaveCampaignRequest body,
            @RequestHeader(name = HttpHeaders.ACCEPT_LANGUAGE, required = false) String lang
    ) {
        LiesiLocale locale = LiesiLocale.fromAcceptLanguage(lang);
        return LiesiApiResponse.ok(adminService.createCampaign(staff.tenantId(), body), locale);
    }

    @PutMapping("/campaigns/{id}")
    public LiesiApiResponse<AdminCampaignDTO> updateCampaign(
            @AuthenticationPrincipal StaffPrincipal staff,
            @PathVariable("id") long id,
            @Valid @RequestBody SaveCampaignRequest body,
            @RequestHeader(name = HttpHeaders.ACCEPT_LANGUAGE, required = false) String lang
    ) {
        LiesiLocale locale = LiesiLocale.fromAcceptLanguage(lang);
        return LiesiApiResponse.ok(adminService.updateCampaign(staff.tenantId(), id, body), locale);
    }

    @PatchMapping("/campaigns/{id}/status")
    public LiesiApiResponse<AdminCampaignDTO> patchCampaignStatus(
            @AuthenticationPrincipal StaffPrincipal staff,
            @PathVariable("id") long id,
            @Valid @RequestBody UpdateStatusRequest body,
            @RequestHeader(name = HttpHeaders.ACCEPT_LANGUAGE, required = false) String lang
    ) {
        LiesiLocale locale = LiesiLocale.fromAcceptLanguage(lang);
        return LiesiApiResponse.ok(adminService.updateCampaignStatus(staff.tenantId(), id, body.status()), locale);
    }

    @GetMapping("/redeem-batches")
    public LiesiApiResponse<List<AdminRedeemBatchDTO>> listBatches(
            @AuthenticationPrincipal StaffPrincipal staff,
            @RequestHeader(name = HttpHeaders.ACCEPT_LANGUAGE, required = false) String lang
    ) {
        LiesiLocale locale = LiesiLocale.fromAcceptLanguage(lang);
        return LiesiApiResponse.ok(adminService.listRedeemBatches(staff.tenantId()), locale);
    }

    @PostMapping("/redeem-batches")
    public LiesiApiResponse<AdminRedeemBatchDTO> createBatch(
            @AuthenticationPrincipal StaffPrincipal staff,
            @Valid @RequestBody CreateRedeemBatchRequest body,
            @RequestHeader(name = HttpHeaders.ACCEPT_LANGUAGE, required = false) String lang
    ) {
        LiesiLocale locale = LiesiLocale.fromAcceptLanguage(lang);
        return LiesiApiResponse.ok(adminService.createRedeemBatch(staff.tenantId(), body), locale);
    }

    @GetMapping("/redeem-batches/{id}/codes")
    public LiesiApiResponse<List<AdminRedeemCodeDTO>> listBatchCodes(
            @AuthenticationPrincipal StaffPrincipal staff,
            @PathVariable("id") long id,
            @RequestHeader(name = HttpHeaders.ACCEPT_LANGUAGE, required = false) String lang
    ) {
        LiesiLocale locale = LiesiLocale.fromAcceptLanguage(lang);
        return LiesiApiResponse.ok(adminService.listRedeemBatchCodes(staff.tenantId(), id), locale);
    }

    @PatchMapping("/redeem-batches/{id}/status")
    public LiesiApiResponse<AdminRedeemBatchDTO> patchBatchStatus(
            @AuthenticationPrincipal StaffPrincipal staff,
            @PathVariable("id") long id,
            @Valid @RequestBody UpdateStatusRequest body,
            @RequestHeader(name = HttpHeaders.ACCEPT_LANGUAGE, required = false) String lang
    ) {
        LiesiLocale locale = LiesiLocale.fromAcceptLanguage(lang);
        return LiesiApiResponse.ok(adminService.updateRedeemBatchStatus(staff.tenantId(), id, body.status()), locale);
    }

    @GetMapping("/referrals")
    public LiesiApiResponse<List<AdminReferralRelationDTO>> listReferrals(
            @AuthenticationPrincipal StaffPrincipal staff,
            @RequestHeader(name = HttpHeaders.ACCEPT_LANGUAGE, required = false) String lang
    ) {
        LiesiLocale locale = LiesiLocale.fromAcceptLanguage(lang);
        return LiesiApiResponse.ok(adminService.listReferrals(staff.tenantId()), locale);
    }

    @GetMapping("/reward-logs")
    public LiesiApiResponse<List<AdminRewardLogDTO>> listRewardLogs(
            @AuthenticationPrincipal StaffPrincipal staff,
            @RequestHeader(name = HttpHeaders.ACCEPT_LANGUAGE, required = false) String lang
    ) {
        LiesiLocale locale = LiesiLocale.fromAcceptLanguage(lang);
        return LiesiApiResponse.ok(adminService.listRewardLogs(staff.tenantId()), locale);
    }

    @PostMapping("/reward-logs/{id}/retry")
    public LiesiApiResponse<AdminRewardLogDTO> retryRewardLog(
            @AuthenticationPrincipal StaffPrincipal staff,
            @PathVariable("id") long id,
            @RequestHeader(name = HttpHeaders.ACCEPT_LANGUAGE, required = false) String lang
    ) {
        LiesiLocale locale = LiesiLocale.fromAcceptLanguage(lang);
        return LiesiApiResponse.ok(adminService.retryRewardLog(staff.tenantId(), id), locale);
    }
}
