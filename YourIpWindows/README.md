# Your ip Windows 版

在装有 .NET Framework 4.8 或更高版本的 Windows 10／11 上，双击 EXE 即可打开。应用启动时会查询公网 IPv4 或 IPv6，按查询结果显示国家或地区、省／州、城市和网络运营商。点击「刷新」或按 F5 可以重新查询，点击「复制 IP」可将原始地址写入剪贴板。

## 重新构建

在 Windows PowerShell 中进入源码目录，执行以下命令。构建使用 Windows 自带的 .NET Framework C# 编译器，默认生成 `bin/Your ip.exe`。

```powershell
powershell.exe -NoProfile -ExecutionPolicy Bypass -File .\Build.ps1
```

## 查询来源

应用使用 HTTPS 查询 IPWHOIS.io，必要时通过 GeoJS 补充归属地。两个服务都依据公网 IP 推算所在地。应用不读取系统定位或保存查询历史。网络运营商的网关或 VPN 出口可能与设备所在位置不同。

- [IPWHOIS.io 查询文档](https://ipwhois.io/documentation)
- [GeoJS 查询文档](https://www.geojs.io/docs/v1/endpoints/geo/)
