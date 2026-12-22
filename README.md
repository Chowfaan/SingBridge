# SingBridge

手机本地运行的 Clash 订阅转 sing-box 配置小工具。启动后在本机起一个 HTTP 服务，
把输入的 Clash 订阅链接或通用 Base64 订阅链接实时转换成 sing-box JSON 配置。

界面与后台服务使用 Kotlin，Clash 配置解析和 sing-box 转换核心使用 Rust（JNI 调用）。

## 特性

- 支持 ss、vmess、vless、trojan、hysteria、hysteria2、tuic、socks5、http、anytls、ssh、wireguard 等节点。
- 支持 Clash YAML 配置，也支持通用 Base64 编码的 URI 订阅（ss、vmess、vless、trojan、hysteria、hysteria2、tuic、socks5、http、anytls、ssh）。
- Base64 订阅会生成一个包含全部节点的 Proxy 选择组，并作为最终出口。
- 受 sing-box 支持范围限制，snell、ssr 等 sing-box 不支持的协议不会转换。
- 支持 DOMAIN、DOMAIN-SUFFIX、DOMAIN-KEYWORD、DOMAIN-REGEX、IP-CIDR、IP-CIDR6、
  SRC-IP-CIDR、DST-PORT、SRC-PORT、PROCESS-NAME、PROCESS-PATH、NETWORK 规则。
- 自动合并相邻规则、去重节点与分组，并把重复节点引用重定向到保留节点。
- 中国网段以 sing-box rule-set 形式由本机 `/cn.json` 提供，配置体积小、刷新快。
- 转换结果按订阅内容缓存，内容未变化时直接复用。
- 支持 `/sub?url=<Clash订阅链接>` 临时地址、端口 9615-9624 自动顺延、状态页 `/`。
- 前台服务常驻通知、电池优化豁免入口、复制地址与日志、启动时预热转换。
- 日志采用终端样式，每次打开应用从空日志开始；文件写入异步化，界面刷新合并。
- 仅构建 arm64-v8a。

## 使用

1. 安装后输入 Clash 订阅链接或 Base64 订阅链接，点「启动转换服务」。
2. 在 sing-box for Android (SFA) 中添加「远程配置」，地址填
   `http://127.0.0.1:9615/sub`（端口被占用时 App 会顺延并显示实际端口）。
3. SFA 每次刷新该配置时，服务会实时拉取订阅并转换，无需手动更新。

也支持临时地址参数：`http://127.0.0.1:9615/sub?url=<Clash订阅链接>`。

## 构建

本地只保存源码，构建全部在 GitHub Actions 完成：
在 Actions 页面手动触发 build 工作流，工作流会先用 cargo-ndk 编译 arm64-v8a 的 Rust 核心库，
再构建 APK，完成后自动发布 Release 并附上 APK。签名密钥通过 GitHub Secrets 注入，不进入仓库。

## 许可

本项目采用 MIT + NO CLAUDE License (MITNC-1.0)，全文见 [LICENSE](LICENSE)。

图标由 Clash 猫与 sing-box 箱子原图转换为 SVG 后叠加，素材来自
[walkxcode/dashboard-icons](https://github.com/walkxcode/dashboard-icons)（Apache-2.0），
详见 [NOTICE](NOTICE)。
