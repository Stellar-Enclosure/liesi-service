package top.egon.cola.tianshi.liesi.application.impl;

import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.stereotype.Service;
import org.springframework.transaction.support.TransactionTemplate;
import top.egon.cola.tianshi.liesi.application.LiesiAppMarketingApplicationService;
import top.egon.cola.tianshi.liesi.common.LiesiBizException;
import top.egon.cola.tianshi.liesi.common.LiesiLocale;
import top.egon.cola.tianshi.liesi.common.auth.CustomerPrincipal;
import top.egon.cola.tianshi.liesi.domain.gateway.BoduRewardGateway;
import top.egon.cola.tianshi.liesi.domain.gateway.CampaignRepository;
import top.egon.cola.tianshi.liesi.domain.gateway.RedeemRepository;
import top.egon.cola.tianshi.liesi.domain.gateway.ReferralRepository;
import top.egon.cola.tianshi.liesi.domain.gateway.RewardLogRepository;
import top.egon.cola.tianshi.liesi.domain.model.Campaign;
import top.egon.cola.tianshi.liesi.domain.model.CampaignClaim;
import top.egon.cola.tianshi.liesi.domain.model.RedeemBatch;
import top.egon.cola.tianshi.liesi.domain.model.RedeemCode;
import top.egon.cola.tianshi.liesi.domain.model.RedeemRecord;
import top.egon.cola.tianshi.liesi.domain.model.ReferralProfile;
import top.egon.cola.tianshi.liesi.domain.model.ReferralRelation;
import top.egon.cola.tianshi.liesi.domain.model.RewardFulfillmentOutcome;
import top.egon.cola.tianshi.liesi.domain.model.RewardGrantCommand;
import top.egon.cola.tianshi.liesi.domain.model.RewardLog;
import top.egon.cola.tianshi.liesi.domain.service.InviteCodeGenerator;
import top.egon.cola.tianshi.liesi.facade.dto.app.AppCampaignDTO;
import top.egon.cola.tianshi.liesi.facade.dto.app.BindReferralRequest;
import top.egon.cola.tianshi.liesi.facade.dto.app.BindReferralResultDTO;
import top.egon.cola.tianshi.liesi.facade.dto.app.CampaignClaimResultDTO;
import top.egon.cola.tianshi.liesi.facade.dto.app.MyReferralProfileDTO;
import top.egon.cola.tianshi.liesi.facade.dto.app.QualifyReferralRequest;
import top.egon.cola.tianshi.liesi.facade.dto.app.QualifyReferralResultDTO;
import top.egon.cola.tianshi.liesi.facade.dto.app.RedeemCodeRequest;
import top.egon.cola.tianshi.liesi.facade.dto.app.RedeemCodeResultDTO;
import top.egon.cola.tianshi.liesi.facade.dto.app.ReferralRelationItemDTO;
import top.egon.cola.tianshi.liesi.facade.dto.internal.InternalTriggerCampaignRequest;

import java.time.Instant;
import java.util.List;
import java.util.Locale;
import java.util.Optional;
import java.util.Set;

@Slf4j
@Service
@RequiredArgsConstructor
public class LiesiAppMarketingApplicationServiceImpl implements LiesiAppMarketingApplicationService {

    private static final String DEFAULT_APP_CODE = "smart-reader";
    private static final long REFERRAL_INVITEE_AI_CREDITS = 100L;
    private static final String REFERRAL_INVITER_PLAN_CODE = "PRO_MONTHLY";
    private static final int REFERRAL_INVITER_REWARD_DAYS = 7;
    private static final long REFERRAL_INVITER_AI_CREDITS = 200L;

    private final CampaignRepository campaignRepository;
    private final RedeemRepository redeemRepository;
    private final ReferralRepository referralRepository;
    private final RewardLogRepository rewardLogRepository;
    private final BoduRewardGateway boduRewardGateway;
    private final TransactionTemplate transactionTemplate;

    @Override
    public List<AppCampaignDTO> listActiveCampaigns(CustomerPrincipal customer, String appCode, LiesiLocale locale) {
        String effectiveApp = resolveAppCode(appCode, customer.appCode());
        Instant now = Instant.now();
        List<Campaign> campaigns = campaignRepository.findActiveByTenantAndApp(customer.tenantId(), effectiveApp, now);
        Set<Long> claimedIds = campaignRepository.findClaimedCampaignIds(customer.tenantId(), customer.customerId());
        return campaigns.stream()
                .map(c -> new AppCampaignDTO(
                        c.getId(),
                        c.getAppCode(),
                        c.getCampaignCode(),
                        locale.pick(c.getNameZh(), c.getNameEn()),
                        locale.pick(c.getDescriptionZh(), c.getDescriptionEn()),
                        c.getCampaignType(),
                        c.isEduRequired(),
                        c.getRewardPlanCode(),
                        c.getRewardDays(),
                        c.getRewardAiCredits(),
                        c.getMaxClaims(),
                        c.getClaimedCount(),
                        c.getStartAt(),
                        c.getEndAt(),
                        c.getStatus(),
                        claimedIds.contains(c.getId()),
                        c.isEligibleFor(customer.eduVerified())
                ))
                .toList();
    }

    @Override
    public CampaignClaimResultDTO claimCampaign(
            CustomerPrincipal customer,
            String campaignCode,
            String appCode,
            LiesiLocale locale
    ) {
        String effectiveApp = resolveAppCode(appCode, customer.appCode());
        return executeCampaignClaim(
                customer.tenantId(),
                customer.customerId(),
                customer.eduVerified(),
                effectiveApp,
                campaignCode,
                locale
        );
    }

    @Override
    public CampaignClaimResultDTO triggerCampaignInternal(InternalTriggerCampaignRequest request, LiesiLocale locale) {
        String effectiveApp = resolveAppCode(request.appCode(), DEFAULT_APP_CODE);
        return executeCampaignClaim(
                request.tenantId(),
                request.customerId(),
                request.eduVerified(),
                effectiveApp,
                request.campaignCode(),
                locale
        );
    }

    private CampaignClaimResultDTO executeCampaignClaim(
            long tenantId,
            long customerId,
            boolean eduVerified,
            String appCode,
            String rawCampaignCode,
            LiesiLocale locale
    ) {
        if (rawCampaignCode == null || rawCampaignCode.isBlank()) {
            throw LiesiBizException.badRequest("CAMPAIGN_CODE_REQUIRED", "活动编码不能为空", "Campaign code is required");
        }
        String normalizedCode = rawCampaignCode.trim().toUpperCase(Locale.ROOT);
        Instant now = Instant.now();

        record PendingClaimTx(Campaign campaign, RewardLog rewardLog, Instant claimedAt) {
        }

        PendingClaimTx txResult = transactionTemplate.execute(status -> {
            Campaign campaign = campaignRepository.findByCode(tenantId, appCode, normalizedCode)
                    .orElseThrow(() -> LiesiBizException.notFound(
                            "CAMPAIGN_NOT_FOUND",
                            "未找到对应的营销活动: " + normalizedCode,
                            "Campaign not found: " + normalizedCode
                    ));

            if (!campaign.isActiveAt(now)) {
                throw LiesiBizException.badRequest(
                        "CAMPAIGN_INACTIVE",
                        "该营销活动未开启或已结束",
                        "This campaign is currently inactive or has ended"
                );
            }

            if (!campaign.isEligibleFor(eduVerified)) {
                throw LiesiBizException.forbidden(
                        "EDU_VERIFICATION_REQUIRED",
                        "该活动仅限已完成高校 (.edu) 邮箱认证的用户领取",
                        "This campaign requires a verified academic (.edu) email"
                );
            }

            if (campaignRepository.findClaim(tenantId, campaign.getId(), customerId).isPresent()) {
                throw LiesiBizException.conflict(
                        "CAMPAIGN_ALREADY_CLAIMED",
                        "您已领取过该活动奖励，请勿重复领取",
                        "You have already claimed this campaign reward"
                );
            }

            boolean incremented = campaignRepository.tryIncrementClaimedCount(tenantId, campaign.getId(), now);
            if (!incremented) {
                throw LiesiBizException.conflict(
                        "CAMPAIGN_QUOTA_EXHAUSTED",
                        "该活动名额已领完",
                        "Campaign claim quota has been exhausted"
                );
            }

            String idempotencyKey = "liesi:claim:" + tenantId + ":" + campaign.getId() + ":" + customerId;
            campaignRepository.insertClaim(CampaignClaim.builder()
                    .tenantId(tenantId)
                    .campaignId(campaign.getId())
                    .campaignCode(campaign.getCampaignCode())
                    .customerId(customerId)
                    .idempotencyKey(idempotencyKey)
                    .fulfillmentStatus("FULFILLED")
                    .claimedAt(now)
                    .build());

            RewardLog rewardLog = rewardLogRepository.insert(RewardLog.builder()
                    .tenantId(tenantId)
                    .customerId(customerId)
                    .appCode(campaign.getAppCode())
                    .sourceType("CAMPAIGN_CLAIM")
                    .sourceRef(campaign.getCampaignCode())
                    .idempotencyKey(idempotencyKey)
                    .rewardPlanCode(nullToEmpty(campaign.getRewardPlanCode()))
                    .rewardDays(campaign.getRewardDays())
                    .rewardAiCredits(campaign.getRewardAiCredits())
                    .fulfillmentStatus("PENDING_RETRY")
                    .detailMessage("Dispatching to bodu-service")
                    .createdAt(now)
                    .build());

            return new PendingClaimTx(campaign, rewardLog, now);
        });

        RewardFulfillmentOutcome outcome = dispatchAndRecordOutcome(
                txResult.rewardLog(),
                "Campaign claim " + txResult.campaign().getCampaignCode()
        );

        return new CampaignClaimResultDTO(
                txResult.campaign().getCampaignCode(),
                locale.pick(txResult.campaign().getNameZh(), txResult.campaign().getNameEn()),
                txResult.campaign().getRewardPlanCode(),
                txResult.campaign().getRewardDays(),
                txResult.campaign().getRewardAiCredits(),
                outcome.fulfillmentStatus(),
                txResult.claimedAt()
        );
    }

    @Override
    public RedeemCodeResultDTO redeemCode(CustomerPrincipal customer, RedeemCodeRequest request, LiesiLocale locale) {
        if (request == null || request.code() == null || request.code().isBlank()) {
            throw LiesiBizException.badRequest("REDEEM_CODE_EMPTY", "兑换码不能为空", "Redeem code must not be empty");
        }
        String normalizedCode = request.code().trim().toUpperCase(Locale.ROOT);
        Instant now = Instant.now();

        record PendingRedeemTx(RedeemBatch batch, RedeemCode code, RewardLog rewardLog, Instant redeemedAt) {
        }

        PendingRedeemTx txResult = transactionTemplate.execute(status -> {
            RedeemCode code = redeemRepository.findCodeByValue(customer.tenantId(), normalizedCode)
                    .orElseThrow(() -> LiesiBizException.notFound(
                            "REDEEM_CODE_NOT_FOUND",
                            "兑换码无效或不存在",
                            "Redeem code is invalid or does not exist"
                    ));

            RedeemBatch batch = redeemRepository.findBatchById(customer.tenantId(), code.getBatchId())
                    .orElseThrow(() -> LiesiBizException.notFound(
                            "REDEEM_BATCH_NOT_FOUND",
                            "兑换码所属批次不存在",
                            "Redeem batch not found"
                    ));

            if (request.appCode() != null && !request.appCode().isBlank()
                    && !batch.getAppCode().equalsIgnoreCase(request.appCode().trim())) {
                throw LiesiBizException.badRequest(
                        "REDEEM_APP_MISMATCH",
                        "该兑换码不适用于当前应用",
                        "This redeem code is not valid for the requested application"
                );
            }

            if (!batch.isRedeemableAt(now)) {
                throw LiesiBizException.badRequest(
                        "REDEEM_BATCH_INACTIVE",
                        "该兑换码批次已停用或已过期",
                        "This redeem batch is inactive or has expired"
                );
            }

            if (redeemRepository.findRecordByCustomerAndCodeId(
                    customer.tenantId(), code.getId(), customer.customerId()).isPresent()) {
                throw LiesiBizException.conflict(
                        "REDEEM_ALREADY_USED",
                        "您已核销过该兑换码，请勿重复兑换",
                        "You have already redeemed this code"
                );
            }

            boolean incremented = redeemRepository.tryIncrementCodeAndBatchUsage(
                    customer.tenantId(), code.getId(), batch.getId());
            if (!incremented) {
                throw LiesiBizException.conflict(
                        "REDEEM_CODE_EXHAUSTED",
                        "该兑换码已被使用或库存已耗尽",
                        "This redeem code has already been used or exhausted"
                );
            }

            redeemRepository.insertRecord(RedeemRecord.builder()
                    .tenantId(customer.tenantId())
                    .batchId(batch.getId())
                    .codeId(code.getId())
                    .code(normalizedCode)
                    .customerId(customer.customerId())
                    .fulfillmentStatus("FULFILLED")
                    .redeemedAt(now)
                    .build());

            String idempotencyKey = "liesi:redeem:" + customer.tenantId() + ":" + code.getId() + ":" + customer.customerId();
            RewardLog rewardLog = rewardLogRepository.insert(RewardLog.builder()
                    .tenantId(customer.tenantId())
                    .customerId(customer.customerId())
                    .appCode(batch.getAppCode())
                    .sourceType("REDEEM_CODE")
                    .sourceRef(normalizedCode)
                    .idempotencyKey(idempotencyKey)
                    .rewardPlanCode(nullToEmpty(batch.getRewardPlanCode()))
                    .rewardDays(batch.getRewardDays())
                    .rewardAiCredits(batch.getRewardAiCredits())
                    .fulfillmentStatus("PENDING_RETRY")
                    .detailMessage("Dispatching to bodu-service")
                    .createdAt(now)
                    .build());

            return new PendingRedeemTx(batch, code, rewardLog, now);
        });

        RewardFulfillmentOutcome outcome = dispatchAndRecordOutcome(
                txResult.rewardLog(),
                "Redeem code " + normalizedCode
        );

        return new RedeemCodeResultDTO(
                normalizedCode,
                txResult.batch().getBatchCode(),
                locale.pick(txResult.batch().getTitleZh(), txResult.batch().getTitleEn()),
                txResult.batch().getRewardPlanCode(),
                txResult.batch().getRewardDays(),
                txResult.batch().getRewardAiCredits(),
                outcome.fulfillmentStatus(),
                txResult.redeemedAt()
        );
    }

    @Override
    public MyReferralProfileDTO getMyReferralProfile(CustomerPrincipal customer, String appCode) {
        String effectiveApp = resolveAppCode(appCode, customer.appCode());
        ReferralProfile profile = ensureReferralProfile(customer.tenantId(), customer.customerId(), effectiveApp);

        Optional<ReferralRelation> myBinding = referralRepository.findRelationByInvitee(
                customer.tenantId(), effectiveApp, customer.customerId());
        List<ReferralRelationItemDTO> relations = referralRepository
                .findRelationsByInviter(customer.tenantId(), effectiveApp, customer.customerId())
                .stream()
                .map(r -> new ReferralRelationItemDTO(
                        r.getId(),
                        r.getInviteeCustomerId(),
                        r.getStatus(),
                        r.getBoundAt(),
                        r.getQualifiedAt()
                ))
                .toList();

        return new MyReferralProfileDTO(
                effectiveApp,
                profile.getInviteCode(),
                profile.getInvitedCount(),
                profile.getQualifiedCount(),
                myBinding.map(ReferralRelation::getInviteCode).orElse(null),
                myBinding.map(ReferralRelation::getStatus).orElse(null),
                relations
        );
    }

    @Override
    public BindReferralResultDTO bindReferral(CustomerPrincipal customer, BindReferralRequest request) {
        if (request == null || request.inviteCode() == null || request.inviteCode().isBlank()) {
            throw LiesiBizException.badRequest("INVITE_CODE_REQUIRED", "邀请码不能为空", "Invite code is required");
        }
        String normalizedInviteCode = request.inviteCode().trim().toUpperCase(Locale.ROOT);
        String effectiveApp = resolveAppCode(request.appCode(), customer.appCode());
        String deviceId = nullToEmpty(customer.deviceId());
        Instant now = Instant.now();

        record PendingBindTx(ReferralProfile inviter, RewardLog rewardLog, Instant boundAt) {
        }

        PendingBindTx txResult = transactionTemplate.execute(status -> {
            ReferralProfile inviter = referralRepository.findProfileByInviteCode(customer.tenantId(), normalizedInviteCode)
                    .orElseThrow(() -> LiesiBizException.notFound(
                            "INVITE_CODE_NOT_FOUND",
                            "未找到该邀请码",
                            "Invite code not found"
                    ));

            if (!effectiveApp.equalsIgnoreCase(inviter.getAppCode())) {
                throw LiesiBizException.badRequest(
                        "INVITE_APP_MISMATCH",
                        "该邀请码不属于当前应用",
                        "Invite code does not belong to the requested application"
                );
            }

            if (inviter.getCustomerId() == customer.customerId()) {
                throw LiesiBizException.badRequest(
                        "SELF_REFERRAL_FORBIDDEN",
                        "不能绑定自己的邀请码",
                        "Cannot bind your own invite code"
                );
            }

            if (referralRepository.findRelationByInvitee(
                    customer.tenantId(), effectiveApp, customer.customerId()).isPresent()) {
                throw LiesiBizException.conflict(
                        "REFERRAL_ALREADY_BOUND",
                        "您已绑定过邀请码，无法重复绑定",
                        "You have already bound an invite code"
                );
            }

            if (!deviceId.isBlank() && referralRepository.existsDeviceRelation(
                    customer.tenantId(), effectiveApp, deviceId)) {
                throw LiesiBizException.badRequest(
                        "REFERRAL_DEVICE_ALREADY_USED",
                        "当前设备已参与过受邀绑定",
                        "This device has already been used for referral binding"
                );
            }

            referralRepository.insertRelation(ReferralRelation.builder()
                    .tenantId(customer.tenantId())
                    .appCode(effectiveApp)
                    .inviterCustomerId(inviter.getCustomerId())
                    .inviteeCustomerId(customer.customerId())
                    .inviteCode(normalizedInviteCode)
                    .inviteeDeviceId(deviceId)
                    .status("BOUND")
                    .boundAt(now)
                    .build());

            referralRepository.incrementInvitedCount(customer.tenantId(), inviter.getCustomerId(), effectiveApp);

            String idempotencyKey = "liesi:ref:invitee:" + customer.tenantId() + ":" + effectiveApp + ":" + customer.customerId();
            RewardLog rewardLog = rewardLogRepository.insert(RewardLog.builder()
                    .tenantId(customer.tenantId())
                    .customerId(customer.customerId())
                    .appCode(effectiveApp)
                    .sourceType("REFERRAL_INVITEE")
                    .sourceRef(normalizedInviteCode)
                    .idempotencyKey(idempotencyKey)
                    .rewardPlanCode("")
                    .rewardDays(0)
                    .rewardAiCredits(REFERRAL_INVITEE_AI_CREDITS)
                    .fulfillmentStatus("PENDING_RETRY")
                    .detailMessage("Dispatching invitee starter bonus to bodu-service")
                    .createdAt(now)
                    .build());

            return new PendingBindTx(inviter, rewardLog, now);
        });

        RewardFulfillmentOutcome outcome = dispatchAndRecordOutcome(
                txResult.rewardLog(),
                "Referral invitee starter bonus (" + normalizedInviteCode + ")"
        );

        return new BindReferralResultDTO(
                normalizedInviteCode,
                txResult.inviter().getCustomerId(),
                "BOUND",
                REFERRAL_INVITEE_AI_CREDITS,
                outcome.fulfillmentStatus(),
                txResult.boundAt()
        );
    }

    @Override
    public QualifyReferralResultDTO qualifyReferral(CustomerPrincipal customer, QualifyReferralRequest request) {
        String effectiveApp = resolveAppCode(request == null ? null : request.appCode(), customer.appCode());
        Instant now = Instant.now();

        record PendingQualifyTx(ReferralRelation relation, RewardLog rewardLog, Instant qualifiedAt) {
        }

        PendingQualifyTx txResult = transactionTemplate.execute(status -> {
            ReferralRelation relation = referralRepository.findRelationByInvitee(
                            customer.tenantId(), effectiveApp, customer.customerId())
                    .orElseThrow(() -> LiesiBizException.notFound(
                            "REFERRAL_NOT_BOUND",
                            "当前账号尚未绑定任何邀请关系",
                            "No bound referral relation found for current customer"
                    ));

            if ("QUALIFIED".equalsIgnoreCase(relation.getStatus())) {
                throw LiesiBizException.conflict(
                        "REFERRAL_ALREADY_QUALIFIED",
                        "当前邀请关系已达标发奖，请勿重复提交",
                        "Referral relation has already been qualified"
                );
            }

            boolean updated = referralRepository.markRelationQualified(customer.tenantId(), relation.getId(), now);
            if (!updated) {
                throw LiesiBizException.conflict(
                        "REFERRAL_ALREADY_QUALIFIED",
                        "当前邀请关系已达标发奖",
                        "Referral relation has already been qualified"
                );
            }

            referralRepository.incrementQualifiedCount(
                    customer.tenantId(), relation.getInviterCustomerId(), effectiveApp);

            String idempotencyKey = "liesi:ref:inviter:" + customer.tenantId() + ":" + relation.getId();
            RewardLog rewardLog = rewardLogRepository.insert(RewardLog.builder()
                    .tenantId(customer.tenantId())
                    .customerId(relation.getInviterCustomerId())
                    .appCode(effectiveApp)
                    .sourceType("REFERRAL_INVITER")
                    .sourceRef(relation.getInviteCode() + ":invitee:" + customer.customerId())
                    .idempotencyKey(idempotencyKey)
                    .rewardPlanCode(REFERRAL_INVITER_PLAN_CODE)
                    .rewardDays(REFERRAL_INVITER_REWARD_DAYS)
                    .rewardAiCredits(REFERRAL_INVITER_AI_CREDITS)
                    .fulfillmentStatus("PENDING_RETRY")
                    .detailMessage("Dispatching inviter referral reward to bodu-service")
                    .createdAt(now)
                    .build());

            return new PendingQualifyTx(relation, rewardLog, now);
        });

        RewardFulfillmentOutcome outcome = dispatchAndRecordOutcome(
                txResult.rewardLog(),
                "Referral inviter qualified reward (invitee=" + customer.customerId() + ")"
        );

        return new QualifyReferralResultDTO(
                txResult.relation().getInviteCode(),
                txResult.relation().getInviterCustomerId(),
                "QUALIFIED",
                REFERRAL_INVITER_PLAN_CODE,
                REFERRAL_INVITER_REWARD_DAYS,
                REFERRAL_INVITER_AI_CREDITS,
                outcome.fulfillmentStatus(),
                txResult.qualifiedAt()
        );
    }

    private ReferralProfile ensureReferralProfile(long tenantId, long customerId, String appCode) {
        Optional<ReferralProfile> existing = referralRepository.findProfile(tenantId, customerId, appCode);
        if (existing.isPresent()) {
            return existing.get();
        }
        return transactionTemplate.execute(status -> {
            Optional<ReferralProfile> doubleCheck = referralRepository.findProfile(tenantId, customerId, appCode);
            if (doubleCheck.isPresent()) {
                return doubleCheck.get();
            }
            for (int attempt = 0; attempt < 20; attempt++) {
                String candidate = InviteCodeGenerator.generateInviteCode(tenantId, customerId, appCode, attempt);
                if (!referralRepository.existsInviteCode(candidate)) {
                    return referralRepository.insertProfile(ReferralProfile.builder()
                            .tenantId(tenantId)
                            .customerId(customerId)
                            .appCode(appCode)
                            .inviteCode(candidate)
                            .invitedCount(0)
                            .qualifiedCount(0)
                            .createdAt(Instant.now())
                            .build());
                }
            }
            throw new IllegalStateException("Unable to allocate unique inviteCode after 20 attempts");
        });
    }

    private RewardFulfillmentOutcome dispatchAndRecordOutcome(RewardLog rewardLog, String note) {
        RewardGrantCommand cmd = new RewardGrantCommand(
                rewardLog.getTenantId(),
                rewardLog.getCustomerId(),
                rewardLog.getAppCode(),
                rewardLog.getSourceType(),
                rewardLog.getSourceRef(),
                rewardLog.getIdempotencyKey(),
                rewardLog.getRewardPlanCode(),
                rewardLog.getRewardDays(),
                rewardLog.getRewardAiCredits(),
                note
        );
        RewardFulfillmentOutcome outcome = boduRewardGateway.fulfillReward(cmd);
        rewardLogRepository.updateFulfillmentStatus(
                rewardLog.getId(),
                outcome.fulfillmentStatus(),
                outcome.detailMessage()
        );
        return outcome;
    }

    private static String resolveAppCode(String requestedApp, String principalApp) {
        if (requestedApp != null && !requestedApp.isBlank()) {
            return requestedApp.trim();
        }
        if (principalApp != null && !principalApp.isBlank()) {
            return principalApp.trim();
        }
        return DEFAULT_APP_CODE;
    }

    private static String nullToEmpty(String s) {
        return s == null ? "" : s.trim();
    }
}
