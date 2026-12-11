# 迷你天网 MiniRecon

Miuix 0.9.5-rc02 风格的迷你世界网络查询工具：登录建 token，查好友 / 待审申请 / 关注对象的登录 IP 与设备指纹，任意号反查、玩家展览页、天网地图。

## 功能

| 页面 | 内容 |
| --- | --- |
| 概览 | 账号卡、token 状态、buddy 表统计、快捷动作 |
| 天网 | buddy 表全量（关系位区分好友/待审/关注/黑名单），IP、归属地、运营商、机型、系统；导出 JSON / CSV；批量反查前 20 个 |
| 搜索 | 按昵称 / 关键词搜全服玩家（`search_by_key type=player`），横向展览页（头像 + 名称 + 等级）与紧凑列表，点进玩家详细页 |
| 详细页 | 资料卡、关系、关注/取关、自动反查 IP（关注 → 读 baseinfo → 取关）、保留关注开关 |
| 地图 | 本地 Leaflet 页面 + 高德瓦片，WGS→GCJ 换算，按 IP 归属地落点 |
| 设置 | 会话信息、刷新 s2/s2t、清除会话、导出目录 |

按昵称搜索走实测可用的接口：

```text
GET https://shequ.mini1.cn:8081/miniw/map/?act=search_by_key&type=player&key=<关键词>
    &time=&auth=md5(time+s2+uin)&s2t=&uin=&ver=1.59.0&apiid=13&lang=0&country=CN
```

返回 Lua 表字面量 `{["data"]={["ret"]=0,["msg"]={[1]={["id"]="..."},...}}}`，客户端解析 id 列表后用 `buddysvr.friend_info` 补昵称、等级与头像。结果为全服模糊匹配，不限于自己的好友。

## 协议

两层会话，缺一不可：

1. `agg.mini1.cn/json/baseV2/miniLogin`：AES-128-ECB 加密密码 → `unifiedToken`
2. `wskacchm.mini1.cn:14100/man_machine/login_v3`：`unifiedToken` → `gameToken` 与 `gameSign`
3. `wskacchm.mini1.cn:14000/conn` 下发逻辑服地址 → WebSocket 认证帧 `[0, seq, token]` → `s2/s2t`
4. conn RPC：`buddysvr.friend_list`、`friend_baseinfo_list`、`friend_info`
5. HTTP 好友服：`attention_friend`（关注/取关），参数按 key 字母序签名，盐 `f5711eb1…`
6. 玩家搜索：`shequ.mini1.cn:8081/miniw/map/?act=search_by_key&type=player`

帧是 `XXTEA(BE32 长度 + msgpack)`，密钥与登录常量都硬编码在 `core/Crypto.kt`。

`LastLoginIP` 是主机序整数，最低字节是第一段；`extra` 里是设备指纹。

## 构建

需要 JDK 21、Android SDK Platform 37.2。release 构建强制 `isMinifyEnabled + isShrinkResources`，用 `release.keystore` 签名（别名 `minirecon`）。

```bash
# 本地生成签名密钥（只做一次，之后沿用）
keytool -genkeypair -keystore release.keystore -alias minirecon \
  -keyalg RSA -keysize 2048 -validity 10000 \
  -storepass minirecon2026 -keypass minirecon2026 \
  -dname "CN=MiniRecon,O=MiniRecon,C=CN"

./gradlew :app:assembleRelease
```

GitHub Actions 在 `.github/workflows/android.yml`：push 到 main 或手动触发即构建 release 产物（APK + R8 mapping）。

固定签名可选配置：

- `RELEASE_KEYSTORE_BASE64`：`release.keystore` 的 base64
- `RELEASE_KEYSTORE_PASSWORD`：store/key 密码

不配置时 CI 每次生成临时密钥，APK 签名会变，升级需要卸载重装。

## 权限与数据

- 只申请 `INTERNET` / `ACCESS_NETWORK_STATE`
- token 与会话存在应用私有 SharedPreferences，`allowBackup=false`
- 退出登录或「清除会话」会删掉 token
- 导出文件写应用外部私有目录 `Android/data/dev.miniplay.recon/files/exports`

## 第三方

- [Miuix](https://github.com/compose-miuix-ui/miuix) 0.9.5-rc02（Apache-2.0）
- [Leaflet](https://leafletjs.com) 1.9.4（BSD-2-Clause），本地副本在 `app/src/main/assets/vendor`
- OkHttp 4.12.0（Apache-2.0）

底图使用高德栅格瓦片，归属地与坐标换算只在本地完成。

本项目仅用于自有账号的数据查看与接口研究，请勿用于未授权的他人数据获取。
