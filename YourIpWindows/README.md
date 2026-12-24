# Your ip Windows 版

在装有 .NET Framework 4.8 或更高版本的 Windows 10／11 上，双击 EXE 即可打开。应用启动时会查询公网 IPv4 或 IPv6，按查询结果显示国家或地区、省／州、城市和网络运营商。点击归属地卡片右上角的刷新图标或按 F5 可以重新查询，点击「复制 IP」可将原始地址写入剪贴板。右上角齿轮打开设置，外观可在「跟随系统 / 浅色 / 深色」之间切换，设置里有版本号和署名。外观默认跟随 Windows 的应用深浅色设置，选择会保存在本机（注册表 `HKCU\Software\Your ip`）；系统切换深浅色时，处于「跟随系统」的应用会立即跟随，标题栏也会随之变色。

## 重新构建

在 Windows PowerShell 中进入源码目录，执行以下命令。构建使用 Windows 自带的 .NET Framework C# 编译器，默认生成 `bin/Your ip.exe`。

```powershell
powershell.exe -NoProfile -ExecutionPolicy Bypass -File .\Build.ps1
```

## 查询来源

应用使用 HTTPS 查询 IPWHOIS.io，必要时通过 GeoJS 补充归属地。两个服务都依据公网 IP 推算所在地。应用不读取系统定位或保存查询历史，只保存外观选择。网络运营商的网关或 VPN 出口可能与设备所在位置不同。

- [IPWHOIS.io 查询文档](https://ipwhois.io/documentation)
- [GeoJS 查询文档](https://www.geojs.io/docs/v1/endpoints/geo/)
