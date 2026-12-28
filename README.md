# Your ip

Your ip 查询当前公网 IPv4 或 IPv6，并显示国家或地区、省／州、城市和网络运营商。打开应用会自动查询，也可以手动刷新和复制 IP。Android 与 Windows 版的外观都可在「跟随系统 / 浅色 / 深色」之间切换，默认跟随系统。

## 下载

- [Android 1.8.2 安装包](https://github.com/snan418/your-ip/releases/latest/download/Your-ip-1.8.2.apk)，适用于 Android 6.0 及以上。注意：此包为测试签名，装过旧正式版的用户升级前请先卸载旧版。
- [Windows 1.2.0 便携版](https://github.com/snan418/your-ip/releases/latest/download/Your-ip-Windows-1.2.0.exe)，适用于装有 .NET Framework 4.8 或更新版本的 Windows 10／11。双击打开，按 F5 刷新。

## Android 版功能

- **公网 IP 与归属地**：打开自动查询公网 IPv4／IPv6，显示国家或地区、省／州、城市和网络运营商；归属地卡片右上角一键刷新。
- **谷歌基础服务管理开关**：主页开关显示谷歌基础服务的真实启用状态，拨动跳到系统「用户与账号」页（vivo 等机型的「谷歌基础服务管理」入口在最下面）。
- **我的应用**：从手机已安装应用中多选导入，主页以桌面式图标网格排版，点图标直接打开，长按拖动调整顺序；删除在设置里点 ×。
- **设置页**：右上角齿轮进入，外观（跟随系统／浅色／深色）、公网 IP 显示与复制、刷新、添加应用都在这里，底部有版本号与署名。
- **弹性 UI**：1.8.0 参考 [DawnUI](https://github.com/csuyincs-creator/dawnui) 的「弹性」微交互——拉伸开关、粘滞标签胶囊、按钮挤压回弹、卡片弹性入场、拖动落位吸附弹跳。

## 源码与构建

- [Android 版](YourIp/README.md)
- [Windows 版](YourIpWindows/README.md)

应用通过 HTTPS 向 IPWHOIS.io 和 GeoJS 查询归属地。结果根据公网 IP 推算，可能显示运营商网关或 VPN 出口的位置。
