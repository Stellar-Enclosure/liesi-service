package top.egon.cola.tianshi.liesi.application;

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
import top.egon.cola.tianshi.liesi.facade.dto.internal.InternalTriggerCampaignRequest;

import java.util.List;

public interface LiesiAppMarketingApplicationService {

    List<AppCampaignDTO> listActiveCampaigns(CustomerPrincipal customer, String appCode, LiesiLocale locale);

    CampaignClaimResultDTO claimCampaign(CustomerPrincipal customer, String campaignCode, String appCode, LiesiLocale locale);

    CampaignClaimResultDTO triggerCampaignInternal(InternalTriggerCampaignRequest request, LiesiLocale locale);

    RedeemCodeResultDTO redeemCode(CustomerPrincipal customer, RedeemCodeRequest request, LiesiLocale locale);

    MyReferralProfileDTO getMyReferralProfile(CustomerPrincipal customer, String appCode);

    BindReferralResultDTO bindReferral(CustomerPrincipal customer, BindReferralRequest request);

    QualifyReferralResultDTO qualifyReferral(CustomerPrincipal customer, QualifyReferralRequest request);
}
