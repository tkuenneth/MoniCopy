I maintain two open source desktop apps, [*Clip4Moni*](https://github.com/tkuenneth/clip4moni) and [*MoniCopy*](https://github.com/tkuenneth/monicopy). Both use Compose Desktop and run on macOS and Windows. Compose Multiplatform can easily create native installers by utilizing `jpackage`. When I tried to install *MoniCopy* on my Windows laptop, the installer gave up before it had copied a single file: *"There is a problem with this Windows Installer package. A DLL required for this install to complete could not be run. Contact your support personnel or package vendor."* Well, that would be me.

The Mac version has no such trouble. I pay Apple [99 USD a year](https://developer.apple.com/programs/enroll/). My release workflow signs the app and has it notarized. The Windows installers, on the other hand, are not signed. And that is where the trouble begins. Many developers may dislike Apple for the fee and the registration, and in a way, I can understand why. But what Microsoft has is a complete mess.

### The Microsoft Store

To start with, there is an official way to get a signed app that doesn't cost anything. If I package my app as MSIX and publish it through the Microsoft Store, Microsoft [signs it for me](https://learn.microsoft.com/en-us/windows/apps/package-and-deploy/code-signing-options). Since September 2025, individual developers [no longer pay a registration fee](https://blogs.windows.com/windowsdeveloper/2025/09/10/free-developer-registration-for-individual-developers-on-microsoft-store/) either. So, why not just do that? For one thing, MSIX is a package format of its own, and `jpackage` [can't create it](https://docs.oracle.com/en/java/javase/21/docs/specs/man/jpackage.html). But there are [solutions](https://learn.microsoft.com/en-us/windows/msix/packaging-tool/tool-overview) to this challenge. So, there has to be another reason. And that is the Store itself.

It came with Windows 8, back then as the *Windows Store*, and it had a rough start. In August 2014, Microsoft [removed more than 1,500 apps](https://blogs.windows.com/windowsdeveloper/2014/08/27/how-were-addressing-misleading-apps-in-windows-store/) because they were misleading. Four years later, *Windows Central* still described it as ["crowded with junk"](https://www.windowscentral.com/microsoft-store-needs-deep-cleanse-clean-its-reputation). With Windows 11 came a redesign, and the Store [opened up to any kind of app](https://blogs.windows.com/windowsexperience/2021/06/24/building-a-new-open-microsoft-store-on-windows-11/). Microsoft counts [more than 250 million monthly users](https://blogs.windows.com/windowsdeveloper/2025/12/18/2025-in-review-how-we-elevated-the-microsoft-store-experience/), so somebody must be using it. But traditional desktop apps have always favored other distribution channels. As *Windows Central* wrote in 2019, downloading an installer from a website is what most users have ["grown accustomed to"](https://www.windowscentral.com/microsoft-store-vs-the-competition). And developers, too. Apart from games, app stores never became on the desktop what they are on phones. Even on the Mac, I ship my apps through GitHub and not through the App Store.

### Run anyway?

For a long time, the worst that happened was a box saying *Windows protected your PC*. Users had to click *More info* and then *Run anyway*. That box belongs to Microsoft Defender SmartScreen, which [checks the reputation](https://learn.microsoft.com/en-us/windows/apps/package-and-deploy/smartscreen-reputation) of downloaded files. An unsigned installer starts from zero with every new version. That's not exactly a warm welcome for a new user. But the decision was theirs.

On my laptop, Windows 11 no longer asks. A feature called [Smart App Control](https://learn.microsoft.com/en-us/windows/apps/develop/smart-app-control/overview) took over. It isn't active on every PC: Windows may [turn it off by itself](https://learn.microsoft.com/en-us/windows/apps/develop/smart-app-control/overview) if it gets in the way of what you do. It looks at every program and every DLL. What is unsigned and unknown to Microsoft's cloud service doesn't run. There is no *Run anyway* button, as Microsoft's [FAQ](https://support.microsoft.com/en-us/windows/smart-app-control-frequently-asked-questions-285ea03d-fa88-4d56-882e-6698afdb7003) confirms: *"There is currently no way to bypass Smart App Control protection for individual apps."* Users can turn the whole thing off, or *"(better yet), contact the developer of the app and encourage them to sign their app with a valid signature."* Me again.

![MoniCopy Setup error: There is a problem with this Windows Installer package. A DLL required for this install to complete could not be run. Contact your support personnel or package vendor.](windows-installer-blocked.png)

So, which DLL could not be run? When `jpackage` creates an MSI, it [adds a small helper](https://github.com/openjdk/jdk/blob/jdk-21%2B35/src/jdk.jpackage/windows/classes/jdk/jpackage/internal/resources/main.wxs) that looks for older versions of the app. The helper comes with the JDK, it isn't signed, and Smart App Control refused to load it. *MoniCopy* never even got its turn. At least I'm in good company: *Cryptomator*, also packaged with `jpackage`, [ran into the same helper](https://github.com/cryptomator/cryptomator/issues/3130) in 2023. And for some users, the installer of [Node.js](https://github.com/nodejs/node/issues/63005) currently fails for the same reason, with an unsigned DLL of its own.

### Why not just sign it?

Microsoft [lists several ways](https://learn.microsoft.com/en-us/windows/apps/package-and-deploy/code-signing-options) to sign an app, and each one has a catch. Its own service, *Azure Artifact Signing*, costs about ten dollars a month. Individual developers can only use it in the USA and Canada. I live in Germany, so no option for me. A traditional certificate typically costs between 150 and 300 dollars a year. Since June 2023, its key [must be kept](https://cabforum.org/working-groups/code-signing/requirements/) on special hardware or in a cloud service that uses it, no matter which provider I choose. Even then, SmartScreen [could still show a warning](https://learn.microsoft.com/en-us/windows/apps/package-and-deploy/smartscreen-reputation) until my files have earned enough reputation. What's more, signing just the installer is not enough, because the helper DLL inside needs a signature, too.

If the DLL inside the installer is what gets blocked, why not do without the installer? After all, the app is just a folder with an *.exe* file in it. So, I unpacked version 1.2.1 of *MoniCopy* and double-clicked *MoniCopy.exe*.

![Windows error box for MoniCopy.exe with the German message "Eine Anwendungssteuerungsrichtlinie hat diese Datei blockiert." (English: an application control policy has blocked this file) and an OK button](windows-app-blocked.png)

The box says that an application control policy has blocked this file. All it offers is an *OK* button. The strange part: on the same day, version 1.2.2 installed and started without any complaint, although it is just as unsigned. According to Microsoft's [FAQ](https://support.microsoft.com/en-us/windows/smart-app-control-frequently-asked-questions-285ea03d-fa88-4d56-882e-6698afdb7003), a cloud service tries to *"predict if an app is safe or not safe"*. If it isn't sure and there is no valid signature, the app is blocked. Why does one version of *MoniCopy* pass while another one doesn't? I have no idea. And that means I can't tell in advance if my users will be able to start the next one.

### Anything that does work?

In the end, *MoniCopy* is a Java app. *MoniCopy.exe* only starts Java and tells it which class to run. Someone else's program could do that, too, provided it has a valid signature. JDKs for Windows [come with *javaw.exe*](https://docs.oracle.com/en/java/javase/21/docs/specs/man/java.html). Mine is from [Adoptium](https://adoptium.net). It's signed by the Eclipse Foundation, so Smart App Control should have no objections. The Java runtime that `jpackage` puts beside my app doesn't help, by the way, because it [leaves out such commands](https://docs.oracle.com/en/java/javase/21/docs/specs/man/jpackage.html) by default.

The command to start *MoniCopy* this way is rather long, so I wrote a PowerShell script. It downloads *MoniCopy* as a ZIP file, copies it into the user's program folder and creates a shortcut that starts Java instead of *MoniCopy.exe*. The options and the main class are taken from *MoniCopy.cfg*, a file `jpackage` creates anyway:

```powershell
$app = Join-Path $target 'app'
$config = Get-Content (Join-Path $app 'MoniCopy.cfg')
$options = $config -match '^java-options=' -replace '^java-options=' | ForEach-Object { '"' + $_.Replace('$APPDIR', $app) + '"' }
$mainClass = $config -match '^app\.mainclass=' -replace '^app\.mainclass='
$shortcut.TargetPath = $javaw
$shortcut.Arguments = "$options -cp `"$app\*`" $mainClass"
```

Users can't simply download the script, because Smart App Control [blocks *.ps1* files](https://support.microsoft.com/en-us/topic/smart-app-control-has-blocked-an-app-with-a-dangerous-file-extension-60343058-66f2-4548-b978-e484e13abe89) from the internet. But they can paste this line into PowerShell:

```powershell
irm https://raw.githubusercontent.com/tkuenneth/monicopy/main/install.ps1 | iex
```

I'm not happy with this. It feels like being back in the early 2000s. Users must install Java first, and then run a line from the internet, which is something I would normally advise against. What's more, there still is an unsigned DLL inside *MoniCopy*, the graphics library *Skiko*. Today, Windows lets it pass. No one knows what will happen later.

### Wrap-up

Apple's fee and the registration may be annoying, but at least I know what I get: a signed and notarized app that *just runs*. Even without all that, there is a way out for users: macOS has a button called [*Open Anyway*](https://support.apple.com/en-us/102445). For now, that is. Apple wants the lock-in as badly as Microsoft, and with macOS Sequoia it already [made this way out harder to find](https://developer.apple.com/news/?id=saqachfa). But with Smart App Control, there is no such button at all. Instead, there is a store many people don't think of when they look for a desktop app, a signing service I can't use, certificates with special hardware, and a cloud service that lets one version of my app pass and blocks another.

With all this, the desktop is a latecomer. The iPhone was born inside a walled garden. And Google is making sideloading on Android harder, too: developers [must register with Google](https://developer.android.com/developer-verification), or their users have to go through a special setup first. The rollout has already started in some regions, and it goes global in 2027. It's always about security, and I don't doubt that there are real threats. But the PC used to belong to the person who bought it. They decided what runs on it. On my laptop, a cloud service does that now, and it doesn't even tell me why. If I want a laptop that still feels like my own, the only option left seems to be Linux.

How do you ship your open source apps on Windows? Have you found a better way? Please share your thoughts in the comments.

---

*An initial draft was created using AI. See the [guidelines for AI-assisted articles on dev.to](https://dev.to/guidelines-for-ai-assisted-articles-on-dev).*
