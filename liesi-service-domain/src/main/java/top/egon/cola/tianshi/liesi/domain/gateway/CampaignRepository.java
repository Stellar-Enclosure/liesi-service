package top.egon.cola.tianshi.liesi.domain.gateway;

import top.egon.cola.tianshi.liesi.domain.model.Campaign;
import top.egon.cola.tianshi.liesi.domain.model.CampaignClaim;

import java.time.Instant;
import java.util.List;
import java.util.Optional;
import java.util.Set;

public interface CampaignRepository {

    List<Campaign> findActiveByTenantAndApp(long tenantId, String appCode, Instant now);

    List<Campaign> findAllByTenant(long tenantId);

    Optional<Campaign> findById(long tenantId, long id);

    Optional<Campaign> findByCode(long tenantId, String appCode, String campaignCode);

    Campaign insert(Campaign campaign);

    Campaign update(Campaign campaign);

    boolean updateStatus(long tenantId, long id, String status, Instant updatedAt);

    boolean tryIncrementClaimedCount(long tenantId, long campaignId, Instant updatedAt);

    Optional<CampaignClaim> findClaim(long tenantId, long campaignId, long customerId);

    Set<Long> findClaimedCampaignIds(long tenantId, long customerId);

    CampaignClaim insertClaim(CampaignClaim claim);

    long countActiveCampaigns(long tenantId);

    long countTotalClaims(long tenantId);
}
