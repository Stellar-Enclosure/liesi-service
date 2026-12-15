package top.egon.cola.tianshi.liesi.domain.model;

public record RewardFulfillmentOutcome(
        boolean fulfilled,
        String fulfillmentStatus,
        String detailMessage
) {
    public static RewardFulfillmentOutcome ok(String detailMessage) {
        return new RewardFulfillmentOutcome(true, "FULFILLED", detailMessage == null ? "" : detailMessage);
    }

    public static RewardFulfillmentOutcome pendingRetry(String detailMessage) {
        String msg = detailMessage == null ? "bodu-service unreachable" : detailMessage;
        if (msg.length() > 240) {
            msg = msg.substring(0, 240);
        }
        return new RewardFulfillmentOutcome(false, "PENDING_RETRY", msg);
    }
}
