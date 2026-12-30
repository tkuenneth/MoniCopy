# Welcome

*MoniCopy* is an easy-to-use folder copy app for macOS and Windows built with Kotlin and Compose Desktop. The app is released under the Apache-2.0 License. Its usage is quite simple:

- Pick source and destination directories
- Choose directories to ignore (for example the local copy of cloud storage)
- Decide if you want to keep orphans (files that were once there, but no longer are)
- Click **Start**

You can download native installers for macOS and Windows from the [Releases](https://github.com/tkuenneth/monicopy/releases/latest) section.

Some Windows 11 PCs block the installer, because a security feature called Smart App Control is turned on. You can still install MoniCopy:

1. Install Java 21 or newer, for example from [Adoptium](https://adoptium.net).
2. Open PowerShell from the Start menu, paste this line and press Enter:

   ```
   irm https://raw.githubusercontent.com/tkuenneth/monicopy/main/install.ps1 | iex
   ```

3. Start MoniCopy from the Start menu or the desktop.

To update MoniCopy later, paste the line again. To remove it, delete the folder `%LOCALAPPDATA%\Programs\MoniCopy`, the Start menu entry and the desktop icon.

<img src="./screenshots/MoniCopy-animated.gif" alt="MoniCopy on macOS — choosing source and destination, ignored directories, finding files to copy, copying, deleting orphaned files, finished" width="600" />

### Known limitations

- MoniCopy cannot access files that are currently in use

### Gradle cheat sheet

- Run tests, including the Compose UI tests: `./gradlew test`
- Renew the list of open source licenses after a library change (needs the GitHub CLI): `./gradlew exportLibraryDefinitions -Pgithub.pat=$(gh auth token)`
- Regenerate the app icon (macOS, needs Inkscape and ImageMagick): `python3 artwork/render_app_icon.py`
- Regenerate the GitHub social media preview (needs librsvg and ImageMagick): `python3 artwork/render_github_preview.py`
- Regenerate the DMG background (needs librsvg and ImageMagick): `python3 artwork/render_dmg_background.py`
- Regenerate the article cover (needs ImageMagick): `python3 articles/render_cover_20261230.py`
- Update the README screenshots and the animated GIF (macOS, needs screen recording and accessibility permission for the terminal): `scripts/capture-screenshots.sh`
