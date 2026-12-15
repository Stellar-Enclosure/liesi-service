package top.egon.cola.tianshi.liesi.domain.gateway;

import top.egon.cola.tianshi.liesi.domain.model.RewardFulfillmentOutcome;
import top.egon.cola.tianshi.liesi.domain.model.RewardGrantCommand;

public interface BoduRewardGateway {

    RewardFulfillmentOutcome fulfillReward(RewardGrantCommand command);
}
