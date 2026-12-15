package top.egon.cola.tianshi.liesi.application.impl;

import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.stereotype.Service;
import org.springframework.transaction.support.TransactionTemplate;
import top.egon.cola.tianshi.liesi.application.LiesiAdminMarketingApplicationService;
import top.egon.cola.tianshi.liesi.common.LiesiBizException;
import top.egon.cola.tianshi.liesi.domain.gateway.BoduRewardGateway;
import top.egon.cola.tianshi.liesi.domain.gateway.CampaignRepository;
import top.egon.cola.tianshi.liesi.domain.gateway.RedeemRepository;
import top.egon.cola.tianshi.liesi.domain.gateway.ReferralRepository;
import top.egon.cola.tianshi.liesi.domain.gateway.RewardLogRepository;
import top.egon.cola.tianshi.liesi.domain.model.Campaign;
import top.egon.cola.tianshi.liesi.domain.model.RedeemBatch;
import top.egon.cola.tianshi.liesi.domain.model.RedeemCode;
import top.egon.cola.tianshi.liesi.domain.model.RewardFulfillmentOutcome;
import top.egon.cola.tianshi.liesi.domain.model.RewardGrantCommand;
import top.egon.cola.tianshi.liesi.domain.model.RewardLog;
import top.egon.cola.tianshi.liesi.domain.service.InviteCodeGenerator;
import top.egon.cola.tianshi.liesi.facade.dto.admin.AdminCampaignDTO;
import top.egon.cola.tianshi.liesi.facade.dto.admin.AdminOverviewDTO;
import top.egon.cola.tianshi.liesi.facade.dto.admin.AdminRedeemBatchDTO;
import top.egon.cola.tianshi.liesi.facade.dto.admin.AdminRedeemCodeDTO;
import top.egon.cola.tianshi.liesi.facade.dto.admin.AdminReferralRelationDTO;
import top.egon.cola.tianshi.liesi.facade.dto.admin.AdminRewardLogDTO;
import top.egon.cola.tianshi.liesi.facade.dto.admin.CreateRedeemBatchRequest;
import top.egon.cola.tianshi.liesi.facade.dto.admin.SaveCampaignRequest;

import java.time.Instant;
import java.util.ArrayList;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Locale;
import java.util.Set;

@Slf4j
@Service
@RequiredArgsConstructor
public class LiesiAdminMarketingApplicationServiceImpl implements LiesiAdminMarketingApplicationService {

    private static final String DEFAULT_APP_CODE = "smart-reader";
    private static final Set<String> VALID_CAMPAIGN_TYPES = Set.of(
            "NEW_USER_GIFT", "EDU_SCHOLAR_GIFT", "SEASONAL_PROMO"
    );
    private static final Set<String> VALID_STATUSES = Set.of("ACTIVE", "PAUSED", "ARCHIVED");

    private final CampaignRepository campaignRepository;
    private final RedeemRepository redeemRepository;
    private final ReferralRepository referralRepository;
    private final RewardLogRepository rewardLogRepository;
    private final BoduRewardGateway boduRewardGateway;
    private final TransactionTemplate transactionTemplate;

    @Override
    public AdminOverviewDTO getOverview(long tenantId) {
        List<AdminCampaignDTO> campaigns = listCampaigns(tenantId);
        return new AdminOverviewDTO(
                campaignRepository.countActiveCampaigns(tenantId),
                campaignRepository.countTotalClaims(tenantId),
                redeemRepository.countBatches(tenantId),
                redeemRepository.countRedeemedRecords(tenantId),
                referralRepository.countRelations(tenantId),
                referralRepository.countQualifiedRelations(tenantId),
                rewardLogRepository.countByStatus(tenantId, "FULFILLED"),
                rewardLogRepository.countByStatus(tenantId, "PENDING_RETRY"),
                campaigns
        );
    }

    @Override
    public List<AdminCampaignDTO> listCampaigns(long tenantId) {
        return campaignRepository.findAllByTenant(tenantId).stream()
                .map(LiesiAdminMarketingApplicationServiceImpl::toAdminCampaignDTO)
                .toList();
    }

    @Override
    public AdminCampaignDTO createCampaign(long tenantId, SaveCampaignRequest request) {
        validateCampaignRequest(request);
        String appCode = defaultIfBlank(request.appCode(), DEFAULT_APP_CODE);
        String campaignCode = request.campaignCode().trim().toUpperCase(Locale.ROOT);
        String campaignType = request.campaignType().trim().toUpperCase(Locale.ROOT);
        String status = normalizeStatus(request.status());
        int maxClaims = request.maxClaims() != null && request.maxClaims() > 0 ? request.maxClaims() : 100000;
        Instant now = Instant.now();

        Campaign created = transactionTemplate.execute(tx -> {
            if (campaignRepository.findByCode(tenantId, appCode, campaignCode).isPresent()) {
                throw LiesiBizException.conflict(
                        "CAMPAIGN_CODE_EXISTS",
                        "活动编码已存在: " + campaignCode,
                        "Campaign code already exists: " + campaignCode
                );
            }
            return campaignRepository.insert(Campaign.builder()
                    .tenantId(tenantId)
                    .appCode(appCode)
                    .campaignCode(campaignCode)
                    .nameZh(request.nameZh().trim())
                    .nameEn(request.nameEn().trim())
                    .campaignType(campaignType)
                    .eduRequired(request.eduRequired())
                    .rewardPlanCode(defaultIfBlank(request.rewardPlanCode(), ""))
                    .rewardDays(request.rewardDays())
                    .rewardAiCredits(request.rewardAiCredits())
                    .maxClaims(maxClaims)
                    .claimedCount(0)
                    .startAt(request.startAt() != null ? request.startAt() : now)
                    .endAt(request.endAt())
                    .status(status)
                    .descriptionZh(defaultIfBlank(request.descriptionZh(), ""))
                    .descriptionEn(defaultIfBlank(request.descriptionEn(), ""))
                    .createdAt(now)
                    .updatedAt(now)
                    .build());
        });
        return toAdminCampaignDTO(created);
    }

    @Override
    public AdminCampaignDTO updateCampaign(long tenantId, long id, SaveCampaignRequest request) {
        validateCampaignRequest(request);
        String appCode = defaultIfBlank(request.appCode(), DEFAULT_APP_CODE);
        String campaignCode = request.campaignCode().trim().toUpperCase(Locale.ROOT);
        String campaignType = request.campaignType().trim().toUpperCase(Locale.ROOT);
        Instant now = Instant.now();

        Campaign updated = transactionTemplate.execute(tx -> {
            Campaign existing = campaignRepository.findById(tenantId, id)
                    .orElseThrow(() -> LiesiBizException.notFound(
                            "CAMPAIGN_NOT_FOUND",
                            "营销活动不存在: " + id,
                            "Campaign not found: " + id
                    ));
            campaignRepository.findByCode(tenantId, appCode, campaignCode)
                    .filter(other -> !other.getId().equals(id))
                    .ifPresent(other -> {
                        throw LiesiBizException.conflict(
                                "CAMPAIGN_CODE_EXISTS",
                                "活动编码已存在: " + campaignCode,
                                "Campaign code already exists: " + campaignCode
                        );
                    });

            existing.setAppCode(appCode);
            existing.setCampaignCode(campaignCode);
            existing.setNameZh(request.nameZh().trim());
            existing.setNameEn(request.nameEn().trim());
            existing.setCampaignType(campaignType);
            existing.setEduRequired(request.eduRequired());
            existing.setRewardPlanCode(defaultIfBlank(request.rewardPlanCode(), ""));
            existing.setRewardDays(request.rewardDays());
            existing.setRewardAiCredits(request.rewardAiCredits());
            if (request.maxClaims() != null && request.maxClaims() > 0) {
                existing.setMaxClaims(request.maxClaims());
            }
            if (request.startAt() != null) {
                existing.setStartAt(request.startAt());
            }
            existing.setEndAt(request.endAt());
            if (request.status() != null && !request.status().isBlank()) {
                existing.setStatus(normalizeStatus(request.status()));
            }
            existing.setDescriptionZh(defaultIfBlank(request.descriptionZh(), ""));
            existing.setDescriptionEn(defaultIfBlank(request.descriptionEn(), ""));
            existing.setUpdatedAt(now);
            return campaignRepository.update(existing);
        });
        return toAdminCampaignDTO(updated);
    }

    @Override
    public AdminCampaignDTO updateCampaignStatus(long tenantId, long id, String status) {
        String normalized = normalizeStatus(status);
        Instant now = Instant.now();
        Campaign updated = transactionTemplate.execute(tx -> {
            boolean ok = campaignRepository.updateStatus(tenantId, id, normalized, now);
            if (!ok) {
                throw LiesiBizException.notFound(
                        "CAMPAIGN_NOT_FOUND",
                        "营销活动不存在: " + id,
                        "Campaign not found: " + id
                );
            }
            return campaignRepository.findById(tenantId, id).orElseThrow();
        });
        return toAdminCampaignDTO(updated);
    }

    @Override
    public List<AdminRedeemBatchDTO> listRedeemBatches(long tenantId) {
        return redeemRepository.findAllBatches(tenantId).stream()
                .map(LiesiAdminMarketingApplicationServiceImpl::toAdminRedeemBatchDTO)
                .toList();
    }

    @Override
    public AdminRedeemBatchDTO createRedeemBatch(long tenantId, CreateRedeemBatchRequest request) {
        if (request.rewardDays() <= 0 && request.rewardAiCredits() <= 0) {
            throw LiesiBizException.badRequest(
                    "REWARD_REQUIRED",
                    "请至少配置赠送会员天数或永久 AI 积分中的一项",
                    "At least one of rewardDays or rewardAiCredits must be positive"
            );
        }
        String appCode = defaultIfBlank(request.appCode(), DEFAULT_APP_CODE);
        String batchCode = request.batchCode().trim().toUpperCase(Locale.ROOT);
        String codeMode = request.codeMode().trim().toUpperCase(Locale.ROOT);
        Instant now = Instant.now();

        if (!"SINGLE_USE".equals(codeMode) && !"PUBLIC_PROMO".equals(codeMode)) {
            throw LiesiBizException.badRequest(
                    "INVALID_CODE_MODE",
                    "不支持的兑换码模式: " + codeMode,
                    "Unsupported codeMode: " + codeMode
            );
        }

        RedeemBatch created = transactionTemplate.execute(tx -> {
            if (redeemRepository.findBatchByCode(batchCode).isPresent()) {
                throw LiesiBizException.conflict(
                        "BATCH_CODE_EXISTS",
                        "批次编码已存在: " + batchCode,
                        "Batch code already exists: " + batchCode
                );
            }

            if ("PUBLIC_PROMO".equals(codeMode)) {
                if (request.promoCode() == null || request.promoCode().isBlank()) {
                    throw LiesiBizException.badRequest(
                            "PROMO_CODE_REQUIRED",
                            "公开口令码模式必须填写自定义口令码",
                            "promoCode is required when codeMode is PUBLIC_PROMO"
                    );
                }
                String normalizedPromo = request.promoCode().trim().toUpperCase(Locale.ROOT);
                if (normalizedPromo.length() < 4 || normalizedPromo.length() > 64) {
                    throw LiesiBizException.badRequest(
                            "PROMO_CODE_LENGTH_INVALID",
                            "口令码长度需在 4 到 64 个字符之间",
                            "promoCode length must be between 4 and 64 characters"
                    );
                }
                if (redeemRepository.existsCodeValue(normalizedPromo)) {
                    throw LiesiBizException.conflict(
                            "PROMO_CODE_EXISTS",
                            "兑换码已存在: " + normalizedPromo,
                            "Promo code already exists: " + normalizedPromo
                    );
                }
                int maxUses = firstPositive(request.maxUses(), request.maxUsesPerCode(), 1000);
                RedeemBatch batch = redeemRepository.insertBatch(RedeemBatch.builder()
                        .tenantId(tenantId)
                        .appCode(appCode)
                        .batchCode(batchCode)
                        .titleZh(request.titleZh().trim())
                        .titleEn(request.titleEn().trim())
                        .codeMode(codeMode)
                        .rewardPlanCode(defaultIfBlank(request.rewardPlanCode(), ""))
                        .rewardDays(request.rewardDays())
                        .rewardAiCredits(request.rewardAiCredits())
                        .totalCodes(1)
                        .maxUsesPerCode(maxUses)
                        .redeemedCount(0)
                        .expiresAt(request.expiresAt())
                        .status("ACTIVE")
                        .createdAt(now)
                        .build());

                redeemRepository.insertCodes(List.of(RedeemCode.builder()
                        .tenantId(tenantId)
                        .batchId(batch.getId())
                        .code(normalizedPromo)
                        .maxUses(maxUses)
                        .usedCount(0)
                        .status("ACTIVE")
                        .createdAt(now)
                        .build()));
                return batch;
            }

            // SINGLE_USE mode
            int count = firstPositive(request.count(), request.totalCodes(), 10);
            if (count > 500) {
                throw LiesiBizException.badRequest(
                        "BATCH_SIZE_EXCEEDED",
                        "单批次最多生成 500 个唯一激活码",
                        "SINGLE_USE batch count cannot exceed 500 codes per batch"
                );
            }
            Set<String> generatedSet = new LinkedHashSet<>(count);
            int guard = 0;
            while (generatedSet.size() < count) {
                if (++guard > count * 20) {
                    throw new IllegalStateException("Unable to generate unique redeem codes");
                }
                String candidate = InviteCodeGenerator.generateSingleUseRedeemCode();
                if (!generatedSet.contains(candidate) && !redeemRepository.existsCodeValue(candidate)) {
                    generatedSet.add(candidate);
                }
            }

            RedeemBatch batch = redeemRepository.insertBatch(RedeemBatch.builder()
                    .tenantId(tenantId)
                    .appCode(appCode)
                    .batchCode(batchCode)
                    .titleZh(request.titleZh().trim())
                    .titleEn(request.titleEn().trim())
                    .codeMode(codeMode)
                    .rewardPlanCode(defaultIfBlank(request.rewardPlanCode(), ""))
                    .rewardDays(request.rewardDays())
                    .rewardAiCredits(request.rewardAiCredits())
                    .totalCodes(count)
                    .maxUsesPerCode(1)
                    .redeemedCount(0)
                    .expiresAt(request.expiresAt())
                    .status("ACTIVE")
                    .createdAt(now)
                    .build());

            List<RedeemCode> codes = new ArrayList<>(count);
            for (String codeStr : generatedSet) {
                codes.add(RedeemCode.builder()
                        .tenantId(tenantId)
                        .batchId(batch.getId())
                        .code(codeStr)
                        .maxUses(1)
                        .usedCount(0)
                        .status("ACTIVE")
                        .createdAt(now)
                        .build());
            }
            redeemRepository.insertCodes(codes);
            return batch;
        });

        return toAdminRedeemBatchDTO(created);
    }

    @Override
    public List<AdminRedeemCodeDTO> listRedeemBatchCodes(long tenantId, long batchId) {
        redeemRepository.findBatchById(tenantId, batchId)
                .orElseThrow(() -> LiesiBizException.notFound(
                        "REDEEM_BATCH_NOT_FOUND",
                        "兑换码批次不存在: " + batchId,
                        "Redeem batch not found: " + batchId
                ));
        return redeemRepository.findCodesByBatch(tenantId, batchId).stream()
                .map(c -> new AdminRedeemCodeDTO(
                        c.getId(),
                        c.getBatchId(),
                        c.getCode(),
                        c.getMaxUses(),
                        c.getUsedCount(),
                        c.getStatus(),
                        c.getCreatedAt()
                ))
                .toList();
    }

    @Override
    public AdminRedeemBatchDTO updateRedeemBatchStatus(long tenantId, long batchId, String status) {
        String normalized = normalizeStatus(status);
        RedeemBatch updated = transactionTemplate.execute(tx -> {
            boolean ok = redeemRepository.updateBatchStatus(tenantId, batchId, normalized);
            if (!ok) {
                throw LiesiBizException.notFound(
                        "REDEEM_BATCH_NOT_FOUND",
                        "兑换码批次不存在: " + batchId,
                        "Redeem batch not found: " + batchId
                );
            }
            return redeemRepository.findBatchById(tenantId, batchId).orElseThrow();
        });
        return toAdminRedeemBatchDTO(updated);
    }

    @Override
    public List<AdminReferralRelationDTO> listReferrals(long tenantId) {
        return referralRepository.findAllRelations(tenantId).stream()
                .map(r -> new AdminReferralRelationDTO(
                        r.getId(),
                        r.getTenantId(),
                        r.getAppCode(),
                        r.getInviterCustomerId(),
                        r.getInviteeCustomerId(),
                        r.getInviteCode(),
                        r.getInviteeDeviceId(),
                        r.getStatus(),
                        r.getBoundAt(),
                        r.getQualifiedAt()
                ))
                .toList();
    }

    @Override
    public List<AdminRewardLogDTO> listRewardLogs(long tenantId) {
        return rewardLogRepository.findAllByTenant(tenantId).stream()
                .map(LiesiAdminMarketingApplicationServiceImpl::toAdminRewardLogDTO)
                .toList();
    }

    @Override
    public AdminRewardLogDTO retryRewardLog(long tenantId, long rewardLogId) {
        RewardLog rewardLog = rewardLogRepository.findById(tenantId, rewardLogId)
                .orElseThrow(() -> LiesiBizException.notFound(
                        "REWARD_LOG_NOT_FOUND",
                        "奖励履约流水不存在: " + rewardLogId,
                        "Reward log not found: " + rewardLogId
                ));

        if ("FULFILLED".equalsIgnoreCase(rewardLog.getFulfillmentStatus())) {
            return toAdminRewardLogDTO(rewardLog);
        }

        RewardFulfillmentOutcome outcome = boduRewardGateway.fulfillReward(new RewardGrantCommand(
                rewardLog.getTenantId(),
                rewardLog.getCustomerId(),
                rewardLog.getAppCode(),
                rewardLog.getSourceType(),
                rewardLog.getSourceRef(),
                rewardLog.getIdempotencyKey(),
                rewardLog.getRewardPlanCode(),
                rewardLog.getRewardDays(),
                rewardLog.getRewardAiCredits(),
                "Admin retry for rewardLog #" + rewardLog.getId()
        ));
        rewardLogRepository.updateFulfillmentStatus(
                rewardLog.getId(),
                outcome.fulfillmentStatus(),
                outcome.detailMessage()
        );
        rewardLog.setFulfillmentStatus(outcome.fulfillmentStatus());
        rewardLog.setDetailMessage(outcome.detailMessage());
        return toAdminRewardLogDTO(rewardLog);
    }

    private static void validateCampaignRequest(SaveCampaignRequest request) {
        String type = request.campaignType().trim().toUpperCase(Locale.ROOT);
        if (!VALID_CAMPAIGN_TYPES.contains(type)) {
            throw LiesiBizException.badRequest(
                    "INVALID_CAMPAIGN_TYPE",
                    "不支持的活动类型: " + type,
                    "Unsupported campaignType: " + type
            );
        }
        if (request.rewardDays() <= 0 && request.rewardAiCredits() <= 0) {
            throw LiesiBizException.badRequest(
                    "REWARD_REQUIRED",
                    "请至少配置赠送会员天数或永久 AI 积分中的一项",
                    "At least one of rewardDays or rewardAiCredits must be positive"
            );
        }
    }

    private static String normalizeStatus(String rawStatus) {
        if (rawStatus == null || rawStatus.isBlank()) {
            return "ACTIVE";
        }
        String normalized = rawStatus.trim().toUpperCase(Locale.ROOT);
        if (!VALID_STATUSES.contains(normalized)) {
            throw LiesiBizException.badRequest(
                    "INVALID_STATUS",
                    "不支持的状态值: " + normalized,
                    "Unsupported status: " + normalized
            );
        }
        return normalized;
    }

    private static int firstPositive(Integer primary, Integer fallback, int defaultVal) {
        if (primary != null && primary > 0) {
            return primary;
        }
        if (fallback != null && fallback > 0) {
            return fallback;
        }
        return defaultVal;
    }

    private static String defaultIfBlank(String s, String def) {
        return (s == null || s.isBlank()) ? def : s.trim();
    }

    private static AdminCampaignDTO toAdminCampaignDTO(Campaign c) {
        return new AdminCampaignDTO(
                c.getId(),
                c.getTenantId(),
                c.getAppCode(),
                c.getCampaignCode(),
                c.getNameZh(),
                c.getNameEn(),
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
                c.getDescriptionZh(),
                c.getDescriptionEn(),
                c.getCreatedAt(),
                c.getUpdatedAt()
        );
    }

    private static AdminRedeemBatchDTO toAdminRedeemBatchDTO(RedeemBatch b) {
        return new AdminRedeemBatchDTO(
                b.getId(),
                b.getTenantId(),
                b.getAppCode(),
                b.getBatchCode(),
                b.getTitleZh(),
                b.getTitleEn(),
                b.getCodeMode(),
                b.getRewardPlanCode(),
                b.getRewardDays(),
                b.getRewardAiCredits(),
                b.getTotalCodes(),
                b.getMaxUsesPerCode(),
                b.getRedeemedCount(),
                b.getExpiresAt(),
                b.getStatus(),
                b.getCreatedAt()
        );
    }

    private static AdminRewardLogDTO toAdminRewardLogDTO(RewardLog l) {
        return new AdminRewardLogDTO(
                l.getId(),
                l.getTenantId(),
                l.getCustomerId(),
                l.getAppCode(),
                l.getSourceType(),
                l.getSourceRef(),
                l.getIdempotencyKey(),
                l.getRewardPlanCode(),
                l.getRewardDays(),
                l.getRewardAiCredits(),
                l.getFulfillmentStatus(),
                l.getDetailMessage(),
                l.getCreatedAt()
        );
    }
}
