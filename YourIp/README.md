# Your ip

Your ip 是一款查看当前公网 IP 和大致归属地的 Android 应用。首页顶部的归属地卡片会分别显示查到的国家和省／州，例如国家「中国」和地区「广东省」，并列出城市和运营商。打开应用会自动查询，切换网络后可以点归属地卡片右上角的刷新图标重新查询，也可以复制 IP。界面使用简体中文，归属地名称由联网服务提供。外观可在「跟随系统 / 浅色 / 深色」之间切换，默认跟随系统，选择会保存在本机；系统深浅色变化时，处于「跟随系统」的应用会立即跟随。主页有「谷歌基础服务管理」开关（拨动跳到系统「用户与账号」页，入口在最下面）和桌面式排版的「我的应用」图标网格，点图标即可打开、长按移除。右上角「设置」里可切换外观、查看和复制公网 IP 并刷新、从手机已安装的应用中多选导入应用，底部有版本号和署名。

## 构建

使用 Android Studio 打开本目录，并安装 Android SDK 35。命令行构建需要 JDK 17 或 21，并让 Gradle 能找到 Android SDK，例如通过 `ANDROID_HOME` 环境变量指定 SDK 目录。

Windows 运行 `gradlew.bat assembleDebug`，macOS 或 Linux 运行 `sh gradlew assembleDebug`。调试 APK 位于 `app/build/outputs/apk/debug/app-debug.apk`。升级安装需要沿用同一个 APK 签名。

## 查询方式

应用通过 HTTPS 查询 IPWHOIS.io，必要时用 GeoJS 查询同一个公网 IP 的归属地。应用会将可识别的国家代码显示为中文名称，例如「CN」显示为「中国」。应用只请求联网权限，不访问手机定位，也不在本地保存查询历史；外观选择和导入的应用列表保存在本机。读取应用列表只用于让你挑选导入，不会上传。归属地可能反映运营商网关或 VPN 出口。

- [IPWHOIS.io 接口文档](https://ipwhois.io/documentation)
- [GeoJS 接口文档](https://www.geojs.io/docs/v1/endpoints/geo/)
