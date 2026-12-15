package top.egon.cola.tianshi.liesi.domain.gateway;

import top.egon.cola.tianshi.liesi.domain.model.ReferralProfile;
import top.egon.cola.tianshi.liesi.domain.model.ReferralRelation;

import java.time.Instant;
import java.util.List;
import java.util.Optional;

public interface ReferralRepository {

    Optional<ReferralProfile> findProfile(long tenantId, long customerId, String appCode);

    Optional<ReferralProfile> findProfileByInviteCode(long tenantId, String inviteCode);

    boolean existsInviteCode(String inviteCode);

    ReferralProfile insertProfile(ReferralProfile profile);

    void incrementInvitedCount(long tenantId, long customerId, String appCode);

    void incrementQualifiedCount(long tenantId, long customerId, String appCode);

    Optional<ReferralRelation> findRelationByInvitee(long tenantId, String appCode, long inviteeCustomerId);

    boolean existsDeviceRelation(long tenantId, String appCode, String deviceId);

    List<ReferralRelation> findRelationsByInviter(long tenantId, String appCode, long inviterCustomerId);

    List<ReferralRelation> findAllRelations(long tenantId);

    ReferralRelation insertRelation(ReferralRelation relation);

    boolean markRelationQualified(long tenantId, long relationId, Instant qualifiedAt);

    long countRelations(long tenantId);

    long countQualifiedRelations(long tenantId);
}
