package top.egon.cola.tianshi.liesi.application;

import top.egon.cola.tianshi.liesi.facade.dto.admin.AdminCampaignDTO;
import top.egon.cola.tianshi.liesi.facade.dto.admin.AdminOverviewDTO;
import top.egon.cola.tianshi.liesi.facade.dto.admin.AdminRedeemBatchDTO;
import top.egon.cola.tianshi.liesi.facade.dto.admin.AdminRedeemCodeDTO;
import top.egon.cola.tianshi.liesi.facade.dto.admin.AdminReferralRelationDTO;
import top.egon.cola.tianshi.liesi.facade.dto.admin.AdminRewardLogDTO;
import top.egon.cola.tianshi.liesi.facade.dto.admin.CreateRedeemBatchRequest;
import top.egon.cola.tianshi.liesi.facade.dto.admin.SaveCampaignRequest;

import java.util.List;

public interface LiesiAdminMarketingApplicationService {

    AdminOverviewDTO getOverview(long tenantId);

    List<AdminCampaignDTO> listCampaigns(long tenantId);

    AdminCampaignDTO createCampaign(long tenantId, SaveCampaignRequest request);

    AdminCampaignDTO updateCampaign(long tenantId, long id, SaveCampaignRequest request);

    AdminCampaignDTO updateCampaignStatus(long tenantId, long id, String status);

    List<AdminRedeemBatchDTO> listRedeemBatches(long tenantId);

    AdminRedeemBatchDTO createRedeemBatch(long tenantId, CreateRedeemBatchRequest request);

    List<AdminRedeemCodeDTO> listRedeemBatchCodes(long tenantId, long batchId);

    AdminRedeemBatchDTO updateRedeemBatchStatus(long tenantId, long batchId, String status);

    List<AdminReferralRelationDTO> listReferrals(long tenantId);

    List<AdminRewardLogDTO> listRewardLogs(long tenantId);

    AdminRewardLogDTO retryRewardLog(long tenantId, long rewardLogId);
}
