# KsuWebUIPin

Put your root modules' settings pages on your home screen.

Many KernelSU modules come with a WebUI (a small settings page) or an Action button. Normally you open your root manager and find the module first. KsuWebUIPin lists those modules and lets you add them to your home screen, so the page or action is one tap away.

Works with KernelSU, SukiSU and APatch modules. Magisk may work too, but it is **not tested**. Needs Android 11 or newer and root.

> [!WARNING]
> Module WebUIs and actions run commands as **root**. Read the [risk warning and disclaimer](#risk-warning-and-disclaimer) before you use them.

## Install

1. Download `ksuwebuipin.apk` from [Releases](../../releases) and install it.
2. Give **KsuWebUIPin** root access in your root manager.
3. Open the app and follow the short setup.

Banking and UPI apps may notice root apps on your phone. If yours do, add `app.pu94x.ksuwebuipin` to your hide list (HMA-OSS, for example).

## Use

Tap a module to expand it, then pick one:

- **Open** shows its WebUI.
- **Run action** runs its action and shows the output. This is how to open apps such as HMA-OSS, whose icon is hidden.
- **Add shortcut** puts the WebUI or the action on your home screen.
- **Hide from list** removes a module you don't need. Bring it back from **Hidden**.

The chips above the list filter it: **All**, **WebUI**, **Action**, **Added** and **Hidden**. The app remembers your choice.

You choose the shortcut's name and icon. The icon can be the module's own, an image from your phone (drag and pinch to crop), or a few letters on a color. Modules already on your home screen show **Added**, and tapping that lets you change the shortcut.

## Good to know

- Only enabled modules with a WebUI or an action are listed.
- A shortcut to a disabled module shows a notice and runs nothing.
- An action keeps running if you close its output.
- Other apps can't open module WebUIs or run actions through KsuWebUIPin.
- The app checks GitHub for new releases.

## For module developers

WebUIs get the `ksu` JavaScript object with `exec`, `spawn`, `toast`, `fullScreen` and `moduleInfo`.

The list icon comes from `webuiIcon` or `icon` in `module.prop`, then `webroot/icon.png`, then `icon.png`. Use PNG, JPG or WebP.

## Build

You need the Android SDK (`build-tools/36.1.0`, `platforms/android-34`), JDK 17 or newer and Python 3. There is no Gradle and no third-party library.

```sh
./build.sh
```

The signed `ksuwebuipin.apk` appears in the repo root.

## Risk warning and disclaimer

**Use this app at your own risk.**

- Anything run as root can cause bootloops, a bricked device, data loss, broken banking or payment apps, or a voided warranty.
- The developer of KsuWebUIPin is **not responsible** for any damage to your device or data. Choosing to root your phone, install modules and run them is your decision.
- The developer is **not responsible for anything the app opens, runs or launches**: module WebUIs, actions, scripts, other apps or links, or what any of them do.
- Modules are made by other people, and KsuWebUIPin doesn't check what they do. Use only modules you trust.
- Back up your data, and know how to disable a module or recover your phone, before you start.
- The software is provided "as is", without warranty of any kind. See [LICENSE](LICENSE).

## Author and license

Made by [a.devh.in](https://a.devh.in). Released under the [MIT license](LICENSE).
