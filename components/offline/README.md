# 在线素材离线备份

这里统一保存 Quiet TV 按需下载的天气组件和桌面在线素材原始发布文件，用于上游 Release、订阅文件或素材源不可用时恢复发布、重新上传或核对产物。所有备份文件位于 `online-media/`，不随基础 APK 打包。

## 天气组件

| 组件 | 版本 | 清单修订号 | 压缩包大小 | 压缩包 SHA-256 |
| --- | --- | ---: | ---: | --- |
| 动态天气 | `2.0.0` | `6` | `20179172` | `8d956a8618619c8c11ab7b1c46c48871e41f606db24fb570856e887e8b6dbfaf` |
| 静态天气 | `1.1.0` | `1002` | `23255732` | `9ce1dc267525713e5326bdcdf6b8cd7f2764b3d3913bc1ef1756c59981072167` |

- `online-media/weather-v2.0.0-components.json`：动态天气签名清单。
- `online-media/QuietTV_tv_weather_2.0.0.zip`：动态天气组件原始压缩包。
- `online-media/weather-static-v1.1.0-components.json`：静态天气首版固定 Release 签名清单。
- `online-media/weather-static-feed.json`：静态天气订阅文件快照。
- `online-media/QuietTV_tv_weather-static_1.1.0.zip`：静态天气组件原始压缩包。
- `SHA256SUMS`：仓库内备份文件的 SHA-256。

## 来源

- 动态清单：`https://github.com/BeatsAD/quiet-tv-components/releases/download/weather-v2.0.0/QuietTV_components.json`
- 动态压缩包：`https://github.com/BeatsAD/quiet-tv-components/releases/download/weather-v2.0.0/QuietTV_tv_weather_2.0.0.zip`
- 静态订阅：`https://raw.githubusercontent.com/BeatsAD/quiet-tv-components/main/feeds/weather-static.json`
- 静态首版清单：`https://github.com/BeatsAD/quiet-tv-components/releases/download/weather-static-v1.1.0/QuietTV_components.json`
- 静态压缩包：`https://github.com/BeatsAD/quiet-tv-components/releases/download/weather-static-v1.1.0/QuietTV_tv_weather-static_1.1.0.zip`

## 在线素材

`online-media/` 同时保存 `https://raw.githubusercontent.com/BeatsAD/quiet-tv-components/main/` 下的素材清单与素材包。应用下载顺序为镜像轮询、直连、本项目备份；备份地址为 `https://raw.githubusercontent.com/leftchest/quiet-tv/main/components/offline/online-media/<文件名>`，只对这里列出的文件生效。

- `desktop-media.json`：素材清单快照（`feeds/desktop-media.json`）。
- `QuietTV_holiday_*.zip`：节日祝福素材，`b6ae61f8d24ee34e` 供 legacy14，`f2548f67361c49b3` 供 legacy19 与 standard。
- `QuietTV_rest_*.zip`：儿童休息背景。
- `QuietTV_previews_*.zip`：屏保预览图。
- `QuietTV_ambience_*.zip`：天气音效，仅 standard。
- `QuietTV_saver-holiday_46d6addee1c9f843.zip`：屏保节日祝福素材聚合包。

素材清单与素材包更新后须同时更新 `DownloadSources.BACKUPS` 与这里的文件，否则新版本不会走备份兜底。

## 屏保节日祝福素材

`online-media/` 中的 `anniversary-lake-v1.zip`、`birthday-candle-v1.zip`、`spring-hills-v1.zip`、`wedding-coast-v1.zip`、`wedding-paper-v1.zip` 和 `wedding-swallow-v1.zip` 是屏保库签名目录中的 6 个原始作品 ZIP；`QuietTV_saver-holiday_46d6addee1c9f843.zip` 是由这些文件生成的确定性聚合在线素材包。电视在“更新与帮助 → 在线素材”下载该包后，会按签名目录逐个校验原始 ZIP，再导入本地屏保库。聚合包沿用镜像、直连、本项目备份、手机导入和断点续传策略；原始 ZIP 同时保留在同一目录中，便于核对与恢复。

## 恢复与核对

从仓库根目录核对备份文件：

```sh
shasum -a 256 -c components/offline/SHA256SUMS
```

三个清单均已使用 `app/src/main/assets/components/public-key.der` 验证签名；两个压缩包的字节数、展开大小、文件数量及每个文件的 SHA-256 均已与对应签名清单一致。恢复 Release 时须原样上传压缩包和清单，不能重新压缩，否则归档 SHA-256 会变化。
