# core:inbox-ai（W2-07）

收件箱 AI 解析是 BYOK 的可选增强路径，不是默认解析器：

1. `RuleNoticeParser` 永远是默认路径与 fallback；AI 会话只能在用户看过 `AiSendPreview.outboundMessages` 并显式点击「发送」后创建。
2. `AiNoticeParserFactory.preview` 只构造发送预览，不产生网络请求；拒绝发送的正确行为是不创建 `AiNoticeParser`。
3. AI 请求只包含通知文本、日期/学期上下文和匿名化的课程序号目录；课程 `EntityRef`、账号、学校和 Profile 标识不进入 prompt。BYOK 层仍会做学号/手机号/身份证号/宿舍号脱敏。
4. AI 响应先按 strict JSON 解码，再用正文证据反查到原始 `ExtractedText` 字符区间，最后进入与规则解析器相同的 `NoticeProposalValidator`。任何无效候选都不会写入；本模块没有数据库、Repository 或 ProposalApplier 依赖。
5. 所有 AI 产出的 `ProposedAction` 都带 `ProposalGeneration.MODEL_GENERATED`；该标记适用于动作的全部字段，且仍需用户逐字段确认。

模块保持纯 JVM，便于在 devbox quick gate 中无 Android 运行时回放全部隐私、降级和响应验证测试。

## 正式入口与撤销

`InboxRoute` 的通知详情提供可选预览，`InboxRuntime.noticeAi` 按当前会话惰性取得 `AiAndroidServiceRegistry` 和 `providerPortForSession`。只有点击本次确认才签发同意。重新分享和从原件重试只做本地识别。

`InboxAiCoordinator` 在发送前复核配置世代、通知、候选和课表上下文，响应返回后再次核对。模型无权把更新通知另建成新事项。校验通过的新候选按指纹补入待确认列表，保留规则候选和手动编辑。撤销只移除尚未确认的模型候选，已确认的变更仍经原有事项流程处理。
