# SingBridge

手机本地运行的 Clash / sing-box 订阅转换小工具。启动后在本机起一个 HTTP 服务，
从 Clash YAML、通用 Base64 订阅、URI 列表或 sing-box JSON 中提取节点与规则，
重新组装成通用 sing-box JSON 配置。

界面与后台服务使用 Kotlin，界面基于 Jetpack Compose 与 Material 3 Expressive；
订阅解析、节点提取与配置生成核心使用 Rust（JNI 调用）。

## 特性

- 支持 Clash YAML、Base64 订阅、URI 列表与 sing-box JSON 输入。
- 支持多个订阅链接：可以勾选一条单独转换，也可以勾选多条合并；合并后的节点统一进入同一组通用策略组。
- 提取源订阅的节点与路由规则，不沿用原订阅的策略组。
- 固定生成三个通用策略组：`节点选择`、`自动选择`、`手动选择`。
- `节点选择` 为 selector，默认使用 `自动选择`，并可在 `自动选择`、`手动选择` 与 `DIRECT` 之间切换。
- `自动选择` 为 urltest 策略，`手动选择` 为 selector 策略。
- `自动选择` 优先沿用源订阅的 URL 测试地址，缺失时使用 `http://www.gstatic.com/generate_204`。
- 支持 ss、vmess、vless、trojan、hysteria、hysteria2、tuic、socks5、http、anytls、ssh、wireguard 等 Clash 节点。
- 输入为 sing-box JSON 时直接保留受支持的节点配置，并识别 selector、urltest 等源策略组用于规则目标映射。
- Clash REALITY 节点的 `support-x25519mlkem768` 会映射为 sing-box 的 `tls.curve_preferences`。
- 规则目标自动映射到新的通用策略组，保留直连、拦截与指定节点语义，GEOIP CN 使用本机 `/cn.json` 规则集。
- 支持 DOMAIN、DOMAIN-SUFFIX、DOMAIN-KEYWORD、DOMAIN-REGEX、IP-CIDR、IP-CIDR6、
  SRC-IP-CIDR、DST-PORT、SRC-PORT、PROCESS-NAME、PROCESS-PATH、NETWORK 规则。
- 自动合并相同条件与目标的相邻规则；只有名称和连接内容都相同的重复节点才合并，同名不同内容会加后缀保留，不同名称但内容相同的节点也会保留。
- 处理与策略组同名的节点，生成的策略组成员不会出现重复标签。
- 不支持的协议或字段不完整的节点会被跳过，不会让整个订阅转换失败。
- 根据规则重新生成 DNS 分流，中国网段以 sing-box rule-set 形式由本机 `/cn.json` 提供。
- 转换结果按订阅内容缓存，内容未变化时直接复用。
- 支持 `/sub?url=<Clash 或 sing-box 订阅链接>` 临时地址、端口 9615-9624 自动顺延、状态页 `/`。
- 订阅请求支持 HTTP 重定向，并忽略响应缓存。
- 本机 `/sub` 与 `/cn.json` 响应声明禁用缓存，源订阅拉取也绕过缓存。
- 远程规则集使用 sing-box 1.14 的 `http_clients`、`http_client` 与 `default_http_client` 配置。
- 前台服务常驻通知、电池优化豁免入口、复制地址与日志、启动时预热转换；每次启动服务会清空日志。
- 日志通过底部面板查看与复制；文件写入异步化，界面刷新合并。
- 界面使用 Jetpack Compose Material 3 Expressive：自定义高饱和配色、强调字体、大尺寸状态形状、自动旋转的状态图形、形状变形按钮与悬浮主操作按钮。
- 关于面板展示作者、版权、GitHub 开源地址、项目许可证与第三方声明；应用内置 `LICENSE`、`NOTICE` 与 `THIRD_PARTY_NOTICES` 文本。
- 仅构建 arm64-v8a。

## 使用

1. 安装后在「订阅」中添加一条或多条订阅链接，勾选要使用的条目，点「启动服务」。
   只勾选一条时单独转换；勾选多条时按钮会显示合并数量，转换结果使用同一组通用策略。
2. 在 sing-box for Android (SFA) 中添加「远程配置」，地址填
   `http://127.0.0.1:9615/sub`（端口被占用时 App 会顺延并显示实际端口）。
3. SFA 每次刷新该配置时，服务会实时拉取订阅并转换，无需手动更新。
4. 顶栏的「日志」按钮打开底部日志面板；每次启动服务会清空日志。

也支持临时地址参数：`http://127.0.0.1:9615/sub?url=<订阅链接>`。

## 构建

本地只保存源码，构建全部在 GitHub Actions 完成：
在 Actions 页面手动触发 build 工作流，工作流会先用 cargo-ndk 编译 arm64-v8a 的 Rust 核心库，
再构建 APK，完成后自动发布 Release 并附上 APK。签名密钥通过 GitHub Secrets 注入，不进入仓库。

## 许可

本项目采用 MIT + NO CLAUDE License (MITNC-1.0)，全文见 [LICENSE](LICENSE)。

图标由 Clash 猫与 sing-box 箱子原图转换为 SVG 后叠加，素材来自
[walkxcode/dashboard-icons](https://github.com/walkxcode/dashboard-icons)（Apache-2.0），
详见 [NOTICE](NOTICE)。应用使用的第三方库、Material Icons 与 Rust 依赖声明见
[THIRD_PARTY_NOTICES.txt](THIRD_PARTY_NOTICES.txt)，应用内「关于」面板也可查看。
