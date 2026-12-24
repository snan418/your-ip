# Your ip

Your ip 查询当前公网 IPv4 或 IPv6，并显示国家或地区、省／州、城市和网络运营商。打开应用会自动查询，也可以手动刷新和复制 IP。Android 与 Windows 版的外观都可在「跟随系统 / 浅色 / 深色」之间切换，默认跟随系统。

## 下载

- [Android 1.1.3 安装包](https://github.com/snan418/your-ip/releases/latest/download/Your-ip-1.1.3.apk)，适用于 Android 6.0 及以上。
- [Windows 1.0.0 便携版](https://github.com/snan418/your-ip/releases/latest/download/Your-ip-Windows.exe)，适用于装有 .NET Framework 4.8 或更新版本的 Windows 10／11。双击打开，按 F5 刷新。

> 源码已更新到 Android 1.7.0（设置页、谷歌基础服务管理开关、导入应用桌面式网格）/ Windows 1.2.0（界面与安卓版对齐：右上角设置、外观切换收进设置），正式安装包待发布；上面的下载链接仍是上一版。

## 源码与构建

- [Android 版](YourIp/README.md)
- [Windows 版](YourIpWindows/README.md)

应用通过 HTTPS 向 IPWHOIS.io 和 GeoJS 查询归属地。结果根据公网 IP 推算，可能显示运营商网关或 VPN 出口的位置。
