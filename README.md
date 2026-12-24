# liesi-service · 列肆（活动营销、兑换码与邀请裂变中心）

> **星垣 · 天市经营域（`tianshi`）**
> 星官出处：天市垣「列肆」二星（蛇夫座），寓意天市之中陈列百货、招徕宾客的繁华商肆，掌管 C 端拉新活动、兑换码核销、老带新邀请裂变与促销优惠券。

## 核心职责

`liesi-service` 负责 C 端用户增长与促活编排，自身不直接耦合余额存储，所有权益履约均通过标准 M2M 接口调用「帛度（`bodu`）」幂等入账，采用 **Stellar-Enclosure COLA-Web 7 模块架构**（JDK 25 + Spring Boot 4）：

1. **兑换码 / 激活码引擎（`ls_redeem_batch` & `ls_redeem_code`）**：
   - 支持 **批次唯一码（一码一兑）** 与 **公开限量口令码（如 `SMARTREADER2026`，每人限兑一次、控总库存）**。
   - 客户在 `Smart Reader` 内输入兑换码即可原子核销并实时获赠 Pro 会员天数或永久 AI 问答积分。
2. **双边邀请裂变（`ls_referral_profile` & `ls_referral_record`）**：
   - 为每位 C 端客户生成专属邀请码；受邀新客户绑定并在客户端完成有效激活后，结合 `device_id` 防刷校验，自动向邀请人与受邀人双向发放会员/积分奖励。
3. **营销活动与优惠券（`ls_campaign` & `ls_coupon_grant`）**：
   - 管理新手注册礼包、学术邮箱（`.edu`）认证专属礼遇及限时折扣优惠券发放与核销。
4. **三平面 RESTful 接口**：
   - **C 端应用面**（`/api/v1/liesi/app/**`）：验证 `天权（tianquan）` C 端客户 JWT（`sub_type=CUSTOMER`），提供兑换码核销、个人邀请码与邀请战绩查询、活动福利领取与卡券包查询。
   - **运营管理面**（`/api/v1/liesi/admin/**`）：验证 `天权（tianquan）` 企业职员 JWT，供星垣 Portal 工作台创建营销活动、批量生成/作废兑换码及审计裂变履约记录。
   - **内部服务面**（`/api/v1/liesi/internal/**`）：验证天权 M2M JWT，支持新客注册或学术认证事件触发自动营销履约。

## 本地验证

```bash
./mvnw -B -ntp clean verify
```
