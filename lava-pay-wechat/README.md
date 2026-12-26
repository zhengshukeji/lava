# lava-pay-wechat

`lava-pay-wechat` 是面向微信支付 APIv3 普通商户的同步 Java 工具包，不依赖微信支付官方 SDK。模块基于 `lava-http`、
`lava-json` 和 `lava-crypto`，完成请求签名、应答验签、通知解密、Native/JSAPI/H5 下单、交易查询、退款和账单下载。

```xml
<dependency>
    <groupId>com.zhengshuyun</groupId>
    <artifactId>lava-pay-wechat</artifactId>
</dependency>
```

版本建议由 [`lava-bom`](../lava-bom/README.md) 管理。

## 接入边界

当前版本支持：

- APIv3 境内普通商户；
- 微信支付公钥验签模式；
- Native 下单并返回 `code_url`（PC 扫码）；
- JSAPI 下单并生成调起支付签名（公众号网页、小程序）；
- H5 下单并返回 `h5_url`（微信外的手机浏览器）；
- 按商户订单号或微信支付订单号查单、关闭未支付订单；
- 正常退款申请、退款查询、支付及退款通知解析；
- 交易账单和资金账单申请、流式下载及 SHA-1 完整性校验。

当前不包含 APP 支付、服务商模式、平台证书模式、异常退款、二维码图片渲染和账单 CSV/GZIP 解析。模块只负责微信支付协议适配，
不负责业务支付订单、幂等、渠道路由、通知持久化、轮询补偿和对账差异处理。

从平台证书切换到微信支付公钥的灰度期内，部分回调仍可能由平台证书签名。本模块会对这类回调失败关闭；存量商户应在
公钥回调切换完成后使用，或在迁移期继续保留原平台证书回调处理链路。

使用前，商户需要准备：

- 商户号 `mchid`；
- 已与商户号绑定的 `appid`；
- 商户 API 私钥及对应证书或证书序列号；
- 32 位 ASCII 字母数字 APIv3 密钥；
- 微信支付公钥 ID 和公钥文件；
- 外网可访问、无查询参数的 HTTPS 支付通知地址。

## 创建客户端

```java
import com.zhengshuyun.lava.pay.wechat.WechatPayClient;

import java.nio.file.Path;

WechatPayClient client = WechatPayClient.builder()
        .mchid("1900000001")
        .merchantPrivateKey(Path.of("/secure/apiclient_key.pem"))
        .merchantCertificate(Path.of("/secure/apiclient_cert.pem"))
        .apiV3Key(System.getenv("WECHAT_PAY_API_V3_KEY"))
        .wechatPayPublicKeyId("PUB_KEY_ID_0000000001")
        .wechatPayPublicKey(Path.of("/secure/wechatpay_public_key.pem"))
        .build();
```

商户证书用于自动提取 `serial_no` 并检查私钥是否配对。不便加载证书时，可改用 `.merchantSerialNo(...)`。私钥和公钥也可
直接传入 JCA `PrivateKey`、`PublicKey`，便于接入 HSM 或云密钥服务。

`WechatPayClient` 线程安全，应作为长生命周期对象复用并在应用停止时关闭。默认 HTTP 客户端由它拥有；通过
`.httpClient(...)` 传入的客户端视为借用，关闭微信支付客户端不会关闭借入对象。
借入客户端必须关闭自动重试、HTTP 重定向和跨协议重定向；构建器会检查并拒绝不安全配置，以保持支付调用的显式失败语义。
微信支付服务端会在连接空闲 8 秒后主动断开（`Keep-Alive: timeout=8`），默认 HTTP 客户端的空闲连接只保留
`WechatPayClient.DEFAULT_CONNECTION_KEEP_ALIVE`（5 秒）；借入客户端也应通过 `connectionPool(...)` 设置不超过该值的保留时间，
否则关闭重试后复用已断开的连接会直接得到 `kind=IO` 传输失败。
调用方配置的拦截器属于可信边界，不得改写或记录签名、正文、APIv3 密钥或敏感响应。

## Native 下单

一个商户号可以绑定多个 APPID。应用上下文固定绑定一个 `appid` 和支付通知地址，但共享根客户端、商户私钥与连接池：

```java
WechatPayApplication application = client.application(
        "wx1234567890",
        "https://pay.example.com/wechat/transaction-notify");

NativePrepayResponse response = application.nativePay().prepay(
        PrepayRequest.builder()
                .description("订单 ORDER_001")
                .outTradeNo("ORDER_001")
                .amount(100) // 单位：分
                .build());

URI codeUrl = response.codeUrl();
```

`codeUrl` 由前端或调用方选择二维码组件渲染。本模块不引入二维码图片依赖。
微信支付返回的 `code_url` 有效期为 2 小时；过期后应使用相同下单参数重新请求以获取新链接。

需要单品、门店或分账标识时，可继续配置对应业务模型：

```java
PrepayRequest request = PrepayRequest.builder()
        .description("深圳门店订单")
        .outTradeNo("ORDER_002")
        .amount(528800)
        .detail(PrepayDetail.builder()
                .addGoodsDetail(PrepayDetail.GoodsDetail.builder()
                        .merchantGoodsId("IPHONE_001")
                        .goodsName("iPhone")
                        .quantity(1)
                        .unitPrice(528800)
                        .build())
                .build())
        .sceneInfo(PrepaySceneInfo.builder()
                .payerClientIp("203.0.113.10")
                .deviceId("POS_001")
                .build())
        .profitSharing(false)
        .build();
```

Native、JSAPI、H5 三种下单共用 `PrepayRequest`、`PrepayDetail` 和 `PrepaySceneInfo`（位于 `prepay` 包）。

## JSAPI 下单与调起支付

公众号网页和小程序都走 JSAPI，但二者的 APPID 不同，应各创建一个应用上下文；`openid` 必须是在同一 APPID 下获取的：

```java
WechatPayApplication miniProgram = client.application(
        "wx_mini_program_appid",
        "https://pay.example.com/wechat/transaction-notify");

JsapiPayParams params = miniProgram.jsapiPay().prepayWithRequestPayment(
        "o-user-openid",
        PrepayRequest.builder()
                .description("订单 ORDER_003")
                .outTradeNo("ORDER_003")
                .amount(100)
                .build());
```

`JsapiPayParams` 序列化后的字段为 `appId`、`timeStamp`、`nonceStr`、`package`、`signType`、`paySign`，可以直接交给
小程序的 `wx.requestPayment(...)`（会忽略 `appId`）或公众号网页的 `WeixinJSBridge.invoke('getBrandWCPayRequest', ...)`。
`prepay_id` 有效期为 2 小时，用户取消后在有效期内重新支付时，可只调用 `jsapiPay().requestPayment(prepayId)` 重新签名，
不必再次下单。前端回调的“支付成功”不能作为入账依据，仍以支付通知或查单结果为准。

## H5 下单

H5 用于微信外的手机浏览器，需要先在商户平台开通 H5 支付并配置支付域名。场景信息及其中的 `h5Info` 必填：

```java
H5PrepayResponse response = application.h5Pay().prepay(
        PrepayRequest.builder()
                .description("订单 ORDER_004")
                .outTradeNo("ORDER_004")
                .amount(100)
                .sceneInfo(PrepaySceneInfo.builder()
                        .payerClientIp("203.0.113.10") // 用户真实 IP，不是服务器 IP
                        .h5Info(PrepaySceneInfo.H5Info.of(H5Type.WAP))
                        .build())
                .build());

URI h5Url = response.h5Url();
```

`h5_url` 有效期为 5 分钟，前端跳转后拉起微信收银台；可在其后追加 URL 编码的 `redirect_url` 参数指定支付后返回的页面。
返回页面同样不代表支付成功。

## 查单、关单与退款

```java
var transaction = client.transactions().queryByOutTradeNo("ORDER_001");
var paid = client.transactions().queryByTransactionId("4200000000000000001");

// 入账前使用后端可信订单记录核对 APPID、订单号和金额。
// 微信只保证支付成功时返回金额：已关闭等未付款交易不含金额时只核对 APPID 和订单号，返回了金额则必须一致。
paid.requireOrder("wx1234567890", "ORDER_001", 100);

// 本地已经保存微信侧标识时，继续完整核对微信支付订单号和付款人 OpenID。
paid.requirePaidOrder(
        "wx1234567890",
        "ORDER_001",
        "4200000000000000001",
        "openid-from-trusted-record",
        100);

// 仅对仍处于 NOTPAY 的订单关单。
client.transactions().close("ORDER_001");

var refund = client.refunds().apply(RefundRequest.builder()
        .outTradeNo("ORDER_001")       // 与 transactionId 二选一
        .outRefundNo("REFUND_001")
        .amount(50, 100)                // 本次退款金额、原订单金额，单位均为分
        .reason("用户取消")
        .notifyUrl(URI.create("https://pay.example.com/wechat/refund-notify"))
        .build());

var latest = client.refunds().queryByOutRefundNo("REFUND_001");
latest.requireRefund(
        "ORDER_001",
        "4200000000000000001",
        "REFUND_001",
        "5000000000000000001",
        100,
        50);
```

退款申请成功只表示已受理。最终状态应结合退款通知和退款查询确认。网络超时后不要更换 `out_refund_no`，应使用相同参数显式
重试或查询原退款单。

## 回调通知

支付和退款使用各自的回调地址。每次请求先构造 `lava-http` 的 `HttpHeaders`，再按回调地址选用对应的解析器。
`rawRequestBody` 应保留收到的原始字节，不能先解析再序列化。

### 读取请求头

以下示例中的 `requestHeader` 由应用实现。四个必填头缺失或签名相关请求头重复时应拒绝请求。
`Wechatpay-Signature-Type` 是可选头，有值时才传入。

```java
HttpHeaders.Builder builder = HttpHeaders.builder()
        .add("Wechatpay-Serial", requestHeader("Wechatpay-Serial"))
        .add("Wechatpay-Signature", requestHeader("Wechatpay-Signature"))
        .add("Wechatpay-Timestamp", requestHeader("Wechatpay-Timestamp"))
        .add("Wechatpay-Nonce", requestHeader("Wechatpay-Nonce"));
String signatureType = requestHeader("Wechatpay-Signature-Type");
if (signatureType != null && !signatureType.isBlank()) {
    builder.add("Wechatpay-Signature-Type", signatureType);
}
HttpHeaders headers = builder.build();
```

### 支付通知

在 `/wechat/transaction-notify` 中，用后端可信订单记录核对应用、订单号和金额。示例金额单位为分。

```java
TransactionNotification notification =
        client.notifications().parseTransaction(headers, rawRequestBody);
notification.requireOrder("wx1234567890", "ORDER_001", 100);
notificationStore.saveIfAbsent(notification.id(), notification);
```

首次收到支付成功通知时，在入账事务中保存微信支付订单号和付款人 OpenID。已有这些标识时，使用
`requirePaidOrder(...)` 完整核对。更新订单前还要确认币种与本地记录一致。

### 退款通知

在 `/wechat/refund-notify` 中，用后端可信退款记录核对商户订单号、商户退款单号、原订单金额和本次退款金额。

```java
RefundNotification notification =
        client.notifications().parseRefund(headers, rawRequestBody);
notification.requireRefund("ORDER_001", "REFUND_001", 100, 50);
notificationStore.saveIfAbsent(notification.id(), notification);
```

已保存微信支付订单号和微信退款单号时，使用六参数的 `requireRefund(...)` 完整核对。退款通知还包括异常和关闭事件，
应按实际退款状态更新业务记录。

### 保存与应答

解析器依次校验时间戳、RSA 签名和通知类型，再用 AES-GCM 解密并校验商户号。业务核对通过后，应用应按通知 ID 幂等保存。
示例中的 `notificationStore.saveIfAbsent` 由应用实现，返回时应已提交事务或确认该通知已可靠保存。

- 仅在校验和可靠保存都成功后，才向微信支付返回 HTTP 200 或 204，整个过程应在 5 秒内完成。后续业务可异步处理，仍须保证幂等。
- 校验失败或保存失败时返回非 2xx。微信支付的 `WECHATPAY/SIGNTEST/` 探测签名也必须按验签失败处理。

## 账单

```java
BillDownloadInfo info = client.bills().applyTradeBill(
        TradeBillRequest.builder()
                .billDate(LocalDate.of(2026, 8, 28))
                .billType(TradeBillType.ALL)
                .build());

BillDownloadResult result = client.bills().download(
        info, Path.of("/data/bills/2026-08-28.csv"));
```

下载过程先写同目录临时文件，SHA-1 与申请账单结果一致后才发布目标文件。目标已存在时拒绝覆盖；申请 `GZIP` 时会先解压，
再校验并保存账单原文，但不会解析账单字段。

发布使用同目录硬链接，目标名称即使在下载期间被占用也不会覆盖。目标文件系统必须支持硬链接；不支持时返回
`WechatPayFileException`（`IO`），并清理临时文件。

## 失败与重试

公开异常统一位于 `com.zhengshuyun.lava.pay.wechat.exception` 包：

- `WechatPayApiException`：微信支付返回的 HTTP 状态码、错误码、错误详情和 `Request-ID`；`verified()` 为 `false` 表示网关层未签名错误（如请求签名错误的 401 `SIGN_ERROR`），只能用于诊断，不能据此更新支付状态（例如判断 `ORDER_NOT_EXIST` 前先确认 `verified()`）；
- `WechatPayTransportException`：DNS、连接、TLS、超时等传输失败；
- `WechatPaySecurityException`：签名、公钥 ID、时间戳、回调密文、响应一致性或账单摘要校验失败；
- `WechatPayProtocolException`：响应不符合 APIv3 结构；
- `WechatPayFileException`：账单目标冲突或文件系统失败。

模块不会自动重试、轮询或切换主备域名。需要使用备域名时显式配置：

```java
.apiBaseUrl(WechatPayClient.BACKUP_API_BASE_URL)
```

生产 API 根地址只允许微信支付官方主、备域名，防止不包含主机名的签名请求被第三方中继；自定义地址仅允许
`localhost`、`127.0.0.1` 或 `::1` 环回主机进行本地协议测试。

签名、APIv3 密钥、下载 token、原始响应体和错误值不会进入默认异常文本。业务日志仍应避免直接输出请求模型、通知密文和
异常详情中的原始 `value`。

## 官方文档

- [Native 支付开发指引](https://pay.weixin.qq.com/doc/v3/merchant/4012791891)
- [APIv3 如何签名和验签](https://pay.weixin.qq.com/doc/v3/merchant/4012365342)
- [从平台证书切换成微信支付公钥](https://pay.weixin.qq.com/doc/v3/merchant/4012154180)
- [支付成功回调通知](https://pay.weixin.qq.com/doc/v3/merchant/4012791882)
- [退款申请](https://pay.weixin.qq.com/doc/v3/merchant/4013071036)
- [退款结果回调通知](https://pay.weixin.qq.com/doc/v3/merchant/4013071196)
- [下载账单](https://pay.weixin.qq.com/doc/v3/merchant/4013071238)
