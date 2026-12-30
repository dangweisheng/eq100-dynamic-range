# SystemUI 隐藏原消息图标 + 顶栏字色（可选，但 C2e 需要）

这个目录包含作者在 C2e 版本使用的最小 SystemUI 辅助脚本。**它只做两件事**：

1. 把原厂顶栏的**消息中心图标**（`StatusBarView.mVB.messagebox`）设为 `GONE` 并清除点击，腾出顶栏空间；
2. 把原厂时钟的实际字色（白/黑）写到 `Settings.Global dsh_topbar_text_white`，供 `YunduoOverlay` 同步顶栏字色。

**它不隐藏搜索、不移动头像。** 之前 v0.6.24 为方案 B 写过的“隐藏搜索 + 头像左移 88px”代码已经撤掉；本目录的 `hide_messagebox.js` 是 2026-12-25 恢复后的版本。

## 文件

- `hide_messagebox.js`：Frida 脚本源码（在 SystemUI 进程里运行）
- `dsh_sysui_hide_watch.sh`：root 监听脚本；每 2 秒检查 SystemUI pid，变化时重新注入
- `dsh_sysui_hide.rc`：init 服务定义（`/system/etc/init/`）

## 依赖（不随仓库提供）

- 一个可用的 **Frida** 二进制（本车用 arm64），作者放到 `/data/local/dsh/frida-sysui`
  - 建议不要和语音 hook 的 `frida-lingfans` 混用；这个独立名字可以避免冲突
- **Frida 17 没有全局 `Java`**。`hide_messagebox.js` 是在 `Java.perform(...)` 中写的，直接 `frida -l hide_messagebox.js` 会失败；需要 frida-java-bridge bundle

作者当时的桥接方式（供复现）：

1. 先拿一个已带 frida-java-bridge 的 bundle（当时来自语音 hook 的 `voice-hook-inspect.js`），取到定义 `var frida_java_bridge_default = runtime;` 的位置；
2. 在这之后加入 `globalThis.Java = frida_java_bridge_default;`
3. 再接上本目录 `hide_messagebox.js` 的全部内容，写成 `hide_messagebox_bridged.js`
4. 把这个 bridged 文件放到 `/data/local/dsh/hide_messagebox_bridged.js`

更通用的做法：用 `frida-compile` 把 `frida-java-bridge` + `hide_messagebox.js` 打成 bundle。只要最终运行时全局 `Java` 可用、脚本被执行即可。

## 安装（root，概要）

```sh
# 1) 准备 frida 二进制（本仓库不带）
#    例如把 arm64 frida 二进制重命名为 frida-sysui 后放到：
#    /data/local/dsh/frida-sysui   （chmod 755）

# 2) 把 bridge 后的脚本放好
#    /data/local/dsh/hide_messagebox_bridged.js  （chmod 644）

# 3) watcher + rc
cp /data/local/tmp/dsh_sysui_hide_watch.sh /system/etc/dsh_sysui_hide_watch.sh
cp /data/local/tmp/dsh_sysui_hide.rc /system/etc/init/dsh_sysui_hide.rc
chmod 755 /system/etc/dsh_sysui_hide_watch.sh
chmod 644 /system/etc/init/dsh_sysui_hide.rc
restorecon -R /system/etc/init/dsh_sysui_hide.rc /system/etc/dsh_sysui_hide_watch.sh

# 4) 启动（或重启）
setprop ctl.start dsh_sysui_hide   # 某些系统用 /system/bin/start dsh_sysui_hide
```

日志：`/data/local/dsh/sysui_hide_watch.log`；正常应看到 `DSH_SYSUI_HIDE messagebox hidden vis=8`、`DSH_SYSUI_COLOR text=... white=...`，不会有 `sidebar search hidden` 或 `avatar shifted` 行。

## 注意

- 这是**运行时**修改，不修改 SystemUI APK；移除 watcher 后重启 SystemUI/车机，原消息图标会自动回来
- SystemUI/plugin 升级可能改变类名/字段名（`StatusBarView` 的 `mVB.messagebox` / `mVB.time`）；本脚本只验证过当前车机版本
- SystemUI 重启/崩溃后 watcher 会自动重新注入（日志可见 `inject systemui_pid=...`）
- 如果 `mVB.messagebox` 在你们版本里不是该名字，需自行调整 `Java.choose` / 字段访问
- **不要把本脚本用于隐藏搜索或移动头像**；C2e 要求搜索/头像保持原厂位置
