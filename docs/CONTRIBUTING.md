# Contributing to this fork of FireFrame

Thanks for helping. This page says where a change belongs, how to test and build the code, and which problems are known. For what the app does and how to use it, see the [README](../README.md).

## Where a change belongs

- **In the original.** Whatever isn't about Ukrainian viewers, such as the dock, the wallpapers, the weather or the debloat, is best reported and changed in [FireFrame](https://github.com/dyascj/FireFrame). It reaches this fork with the next version taken over from there.
- **Here.** The Ukrainian texts, Amazon's settings in Ukrainian, the updates of sideloaded apps, the hint about payments without Google Play, the Ukrainian wallpapers, the first apps on the dock, and what makes the fork an app of its own. Issues are switched off in this repository, so send a [pull request](#pull-requests).

If something is wrong on the TV, say which Fire TV it is, its Fire OS version, FireFrame's version, and the scale under Calibrate Display if it's about how something looks. A photo of the TV can show what a screenshot doesn't. Leave out IP addresses and the names of Wi-Fi networks.

## Test

```sh
sh test.sh
sh check-fork.sh
```

- `test.sh` needs only a JDK. It checks the parts that are plain Java, and ends with `All checks passed`.
- `check-fork.sh` checks the app ID, the version, the update address, the dock and the scripts. It ends with `The fork's identity is in order.`

Both also run in Git Bash on Windows. A bug fix should come with a check that fails without it.

Drawing, and everything else that needs Android, isn't covered. Look at such a change on a real TV. `./test-device.sh <tv-ip>` goes through FireFrame's main features there. It presses keys and reads the screen, and changes nothing permanently. It only knows FireFrame's English and German texts, so set FireFrame to one of these languages first.

## Build

```sh
./build.sh
```

It needs Java 17, and platform 34 and build-tools 34.0.0 of the Android SDK. The result is `out/fireframe.apk`. The script is made for macOS and Linux. GitHub also builds every pull request, but doesn't keep that APK.

- **Your build can't update a release.** It's signed with a key of your own, and Android refuses it over an app with another key. Don't uninstall the release for a test: its dock and settings would be lost. Give the test build an app ID of its own instead, by adding `--rename-manifest-package ua.ukrsofttech.fireframe.test` to `aapt2 link` in `build.sh`. Don't commit that.
- **Only one of the two should have the Home button.** Switch the release's accessibility service back on when you're done.
- **On Windows, `aapt2 link -A` writes the paths of the assets with backslashes.** The app then crashes as it starts, with `Font asset not found`. If you run the SDK's tools there yourself, leave `-A` out, and add the folder afterwards, from inside `app`: `jar uf0 <path to the APK> assets`.

## Ukrainian texts

- **FireFrame's own** are in [Uk.java](../app/src/com/fireframe/home/Uk.java). `test.sh` names every text that is missing there, and every one that is no longer used.
- **Amazon's** are in [amazon-uk.txt](../app/assets/amazon-uk.txt), as pairs of `en:` and `uk:`.
  - Leave the `en:` lines alone. They're how FireFrame recognises a text, so they must be exactly what the TV shows.
  - Keep placeholders such as `%1$s` and `$(pn)`. Their order may change.
  - A text that stays in English on purpose goes in as a comment, `# en: …`.
  - A description has room for 18 lines on the TV. The longest one seen there needs 13.

After an update of Fire OS, `./amazon-texts.sh <tv-ip>` lists Amazon's new short texts, and with `--long` also the longer ones.

## Amazon's settings in Ukrainian

| File in `app/src/com/fireframe/home` | What it does |
| --- | --- |
| `AmazonSettings.java` | Reads the page in front through the accessibility service, and shows the copy over it |
| `AmazonPage.java` | Works out what a page shows, and which parts to leave alone |
| `AmazonTexts.java` | Finds the Ukrainian text for one of Amazon's |
| `AmazonCopy.java` | Decides what is drawn, and when |
| `AmazonView.java` | Draws it. Needs Android, so `test.sh` doesn't cover it |

The pages in [test/amazon](../test/amazon) were recorded on a TV, and the checks go through them. The rule for every change: when in doubt, show Amazon's own page.

## App updates

FireFrame looks for updates of apps that didn't come from the Appstore, and opens their page on APKMirror.

| File in `app/src/com/fireframe/home` | What it does |
| --- | --- |
| `ApkMirror.java` | Finds an app's page on APKMirror, and its newest version that fits the TV |
| `AppCheck.java` | Decides which apps to check, what to remember and what to offer |
| `AppUpdates.java` | Asks once a day, shows the result, and opens the page in Downloader. Needs Android and FireFrame's own code, so `test.sh` doesn't cover it |
| `Downloader.java` | Opens a page or a file in the Downloader app, or Downloader's page in the Appstore if it's missing. Needs Android too |
| `AppUpdateTexts.java` | The German texts. The Ukrainian ones are in `Uk.java` |

The original doesn't have this. So that its next version is easy to take over, its files only call it in these six lines, each marked `// App updates`:

| File | Place | Line |
| --- | --- | --- |
| `HomeScreen.java` | `onShown`, after the line with `Updater.check(` | `AppUpdates.check(this);` |
| `HomeScreen.java` | `openSettingsMenu`, before `final String update = Updater.available(ctx);` | `AppUpdates.addTo(items, actions, this, anchor);` |
| `SettingsPages.java` | end of `UPDATE_SETTINGS` | `new Setting("app_updates", "Apps", "", null, null),` |
| `SettingsPages.java` | first line of `settingValue` | `if (AppUpdates.owns(st.key)) return AppUpdates.value(s);` |
| `SettingsPages.java` | first line of a row's click listener, in `openSettingsPage` | `if (AppUpdates.owns(st.key)) { AppUpdates.open(s, v); return; }` |
| `L.java` | after `for (String[] e : m) DE.put(e[0], e[1]);` | `DE.putAll(AppUpdateTexts.DE);` |

`check-fork.sh` names every line that is missing. It also checks two settings of FireFrame that `AppUpdates.java` reads, and that the setup guide doesn't promise again that nothing leaves the TV.

The rules of APKMirror allow reading its pages, 3 seconds apart, but not downloading. So FireFrame only opens the page. Keep it that way: no faster requests, no other user agent, and nothing to get around a refusal. The pages in [test/apkmirror](../test/apkmirror) were recorded there, and the checks go through them.

## Installing apps

Apps from the web all go through `Downloader.java`: the pages of the app updates, and TV Bro's file for the payment hint. Only FireFrame's own updates don't. They are part of the original, in `Updater.java`. Use `Downloader.java` for anything new too, so that installing always looks the same.

What Downloader 2.0.4 does with a link, as tried on a 4K Plus on 2026-12-22:
- The same link a second time only brings Downloader back as it was left: with the window about the last file, or empty after *Done*. So FireFrame starts it afresh each time (`FLAG_ACTIVITY_CLEAR_TASK`).
- Sometimes it downloads a file twice and asks twice. That happened once with the window about the last file still open, and once when it wasn't known whether one was. It never happened after *Done*, in 3 tries. So FireFrame says to choose *Done*.

## Payments without Google Play

An app that can only be paid through Google Play may say something misleading when it's missing. FireFrame recognises such a message through the accessibility service, and explains it on a card with a QR code.

| File in `app/src/com/fireframe/home` | What it does |
| --- | --- |
| `PaymentHints.java` | The list of apps with their messages, and the German texts. The Ukrainian ones are in `Uk.java` |
| `PaymentHint.java` | Gets the service's events, looks for Google Play, reads the film's title from the app's screen, shows the card, checks that the website's search is there, and opens it for the film in TV Bro, or else in Silk. Needs Android, so `test.sh` doesn't cover it |

**To add an app,** see first on a TV that its payment really fails without Google Play. A card would be in the way of an app that takes cards itself. Then add to `APPS` in `PaymentHints.java`:

1. The package, the name, and the website where one can buy with the same account.
2. A part of the message, exactly as the TV shows it, in each language of the app. It must be one of Android's short messages, a toast. FireFrame doesn't hear of texts within a page.
3. The website's search up to the query, such as `megogo.net/search-extended?q=`, or `null`. And the names of the app's views that show the film's title, such as `videoTitle`, or `null`. OK on the code opens the search with the first of those texts on the screen. Don't go by `title` in a name alone: MEGOGO puts actors' names and price groups in such views too. Without a title it opens the website itself. If the title is missed, `adb logcat -s FireFrame` lists the views' names when the card shows. As the card shows, FireFrame asks for the search without a query (a `HEAD` request, redirects followed). If that answers 404 or 410, OK opens the website itself, so a search that moved doesn't end on an error page. The log has the answer, such as `Search of MEGOGO: 200`.
4. A QR code to the website, in `app/assets/pay`: a PNG with one pixel per module and a white border of 4. Read it with a phone before you commit it.

The original doesn't have this. Its files have these lines, each marked `// Payment hint`:

| File | Place | Line |
| --- | --- | --- |
| `HomeService.java` | after the field `amazon` | `PaymentHint payments;` |
| `HomeService.java` | `onServiceConnected`, after `amazon.attach();` | `payments = new PaymentHint(this);` |
| `HomeService.java` | `onAccessibilityEvent`, after the line with `amazon.event(e);` | `if (payments != null) payments.event(e);` |
| `HomeService.java` | in `homePressed`, before `cover();`, and in `onUnbind`, after the line with `amazon.detach();` | `if (payments != null) payments.close();` |
| `L.java` | after the line with `AppUpdateTexts.DE` | `DE.putAll(PaymentHints.DE);` |

`home_service.xml` also has to ask for `typeNotificationStateChanged`. `check-fork.sh` looks for all of it.

**TV Bro or Silk:** MEGOGO's server goes by the browser's name. With "Silk" in the user agent, or the marks of Android's WebView, a film's page has no prices and no way to pay. The same user agent without them gets both (compared on 2026-12-21). TV Bro's normal user agent is accepted.

**A newer TV Bro:** change `TV_BRO_APK` in `PaymentHints.java`. Take the version `geckoExcluded`, and try it on a TV first. An installed TV Bro looks for updates itself.

Why FireFrame doesn't make the payment work, as tried on a 4K Plus on 2026-12-21 with MEGOGO 4.15.0: MEGOGO's server only offers Google Play there. An app that stands in for Google's billing service gets as far as the refusal. microG is refused by Google, because without root it isn't signed like the Play Store.

## Ukrainian wallpapers

Ten Ukrainian photos, as the wallpaper source Ukraine, and in All before the NASA photos.

| File | What it does |
| --- | --- |
| `app/assets/wallpapers-ua` | The photos, 1920×1080 JPEG, about 4 MB together |
| `UaWallpapers.java` | Their list and captions, the German text, and the width of the setup guide's choices |
| `test/com/fireframe/home/UaWallpaperTests.java` | Checks that each listed photo is there, is 1920×1080, has its captions and is credited |

The original doesn't have this. Its files have these lines, each marked `// Ukrainian wallpapers`:

| File | Place | Line |
| --- | --- | --- |
| `Wallpapers.java` | `choices`, before the line that adds `WALLPAPERS` | `if (src.equals("all") \|\| src.equals(UaWallpapers.SOURCE)) c.addAll(UaWallpapers.keys());` |
| `Wallpapers.java` | `nextWallpaper`, after the loop over `WALLPAPERS` | `if (next.startsWith(UaWallpapers.PREFIX)) credit = UaWallpapers.caption(next, L.ukrainian());` |
| `Wallpapers.java` | first line of `open` | `if (key.startsWith(UaWallpapers.PREFIX)) return s.ctx.getAssets().open(UaWallpapers.asset(key));` |
| `Welcome.java` | the size of a choice, in `show` | `new LinearLayout.LayoutParams(s.px(UaWallpapers.tileWidth(st.values.length)), s.px(100));` |
| `L.java` | after the line with `PaymentHints.DE` | `DE.putAll(UaWallpapers.DE);` |

`SettingsPages.java` and `Welcome.java` also have `"ukraine"` / `"Ukraine"` right after `"builtin"` / `"Built-in"` in the choices of `bg_source`. With five choices, the setup guide's would run off the screen at FireFrame's width, so `tileWidth` narrows them. `check-fork.sh` looks for all of it.

**Another photo:** put it in `app/assets/wallpapers-ua` as 1920×1080 JPEG, add a row to `PHOTOS` with the captions, and one to `THIRD_PARTY_NOTICES.md` with its source, author and license. Then run `sh test.sh`. Keep the place and the credit in the caption: CC BY-SA asks for the author and the license.

**Where photos can come from:** Wikimedia Commons, under CC BY, CC BY-SA or public domain, and Unsplash, downloaded by hand under the Unsplash License. Their rules were read on 2026-12-23. The Unsplash API forbids wallpaper apps. Pexels forbids wallpaper apps and passing its photos on through wallpaper platforms. Pixabay forbids handing its pictures out unchanged. WallpaperCave and Magnific (formerly Freepik) forbid use in apps at all.

## Checked on a real TV

On 2026-12-21, on a Fire TV Stick 4K Plus with Fire OS 8.1.8.6:
- 95 settings with a Ukrainian description. None was cut off.
- No second box with the description on the Network page.
- Installing 1.4.1.1 from its GitHub release over 1.4.0.3. The dock and the Home button stayed.
- App updates, in a test build:
  - The first check took 80 seconds and 22 requests, 3 seconds apart, and later ones 20 seconds and 6 requests. It found the pages of all six sideloaded apps that APKMirror has, and offered SWEET.TV 3.63.2 over 3.63.0.
  - The message on the home screen, the entry in the gear's menu, and the menu under *Settings > Updates > Apps*, also with ten apps. The page of the right variant opened in Downloader.
  - One check at a time, none during the setup guide, and none with the automatic check off. Without a connection, the check failed at once, and the next one came when the home screen appeared more than 10 minutes later.
  - SWEET.TV updated to 3.63.2 with the remote, from the gear's menu to the installed app. FireFrame stopped offering it at once. Downloader didn't offer to open the `.apkm` file, so FireFrame now says to open it with APKMirror Installer: as the page opens, and on the home screen until the update is installed.
  - Downloader or APKMirror Installer missing: its page opened. The message wasn't seen over the Appstore.
- The payment hint, in a test build with MEGOGO 4.15.0, on a TV in Ukrainian:
  - The card appeared after a price was picked, and a phone read the QR code.
  - OK, Back and Home closed it. A second OK right after it appeared didn't.
  - It still appeared after Amazon's settings had been opened and left.
  - OK on the QR code opened megogo.net in Silk 156, and signing in worked there. The film's page then said that the video only plays in the latest Chrome, Firefox, Opera and Edge, so the payment couldn't be reached.

On 2026-12-22, on the same TV, in a test build with MEGOGO 4.15.0 and TV Bro 3.2.0:
- megogo.net in TV Bro: the film's page showed its prices, signing in worked, and the purchase window came up with a saved card. Nothing was bought.
- The card without TV Bro: *Install TV Bro* opened Downloader with the message about *Done*. It downloaded TV Bro once and asked once. After the installation and *Done*, the card offered TV Bro. OK on the QR code had opened Silk before.
- App updates after the move to `Downloader.java`: the check, the list, and MEGOGO's page in Downloader. There was no update to install.
- The card with TV Bro: no button to install it, and OK on the QR code opened megogo.net in TV Bro, still signed in.
- Once, right after the test build was installed again and while Fire OS was closing apps for want of memory, MEGOGO's message came and the card didn't. It came all three times after that, once of them right after installing again too. The cause wasn't found.
- FireFrame's own update, in test builds with a made-up release. Right after a restart, Android's prompt came 55 and 63 seconds after the download with the code of 1.4.1.4, and 34 and 46 milliseconds after it now, once with both in the same boot. The installer's answer no longer waits behind the messages about the boot.
  - Several presses, on the updates page and in the gear's menu: one download and one prompt.
  - Trying again after Back in the prompt, a failed or broken download, and an update signed with another key. After Home in the prompt, a press showed the same prompt again.

On 2026-12-23, on the same TV, the Ukrainian wallpapers in a test build, on a fresh install with the TV in Ukrainian:
- The setup guide's Background step showed all five choices on one line, *Фото дня Wikimedia* too, and the remote reached each. Choosing Україна opened the home screen on Synevyr.
- The picture button went through the ten photos and back to the first, with no NASA photo, each with its caption in Ukrainian. With FireFrame in English, the captions were in English.
- In All, the ten Ukrainian photos came first, then the NASA photos.
- In the first Khotyn photo, the fortress stood low and was mostly behind the dock. Another photo of it, with the fortress in the upper half, took its place.

Not checked yet:
- The payment hint: *Install TV Bro* without Downloader on the TV. Paying with a new card in TV Bro, and playing a bought film there.
- The payment hint on any other Fire TV, and in German or English. Nor whether a film bought on megogo.net plays on the TV: that is what MEGOGO says.
- Amazon's settings in Ukrainian on any other Fire TV.
- Descriptions that only other models show.
- The Ukrainian wallpapers on any other Fire TV, and the setup guide's Background step in German.
- App updates on any other Fire TV. On Fire OS 7, the Appstore's page for Downloader could be covered by FireFrame; there is a fix for it that was never tried there.

## Known issues

- **Minor: a thin grey border in the tiles of Amazon's settings,** around the part with the Ukrainian name. Seen in 1.4.1.1 on the 4K Plus, with Calibrate Display at 2%. Before 1.4.1.1 it was black and easy to see.
  - **Why:** below 100%, the TV shrinks FireFrame's layer and Amazon's page separately, and mixes the edge of the grey patch with what is next to it. Since 1.4.1.1, that is a nearly invisible grey rim instead of nothing. The rim is probably too faint to keep its colour: at an alpha of 3, the tile's `#3A3A3A` is stored as about `#555555`, which is lighter than the tile.
  - **What to try,** in `grid()` of `AmazonView.java`: set the rim's alpha to 22, which keeps `#3A3A3A`. The rim lies on a tile of the same colour, so it still can't be seen. If a border stays, fade the patch out over 8 to 14 pixels instead. Both widths showed no border in a test on the same stick. Check that the English name stays covered.
  - **How to check:** only by eye on the TV, with Calibrate Display below 100%. Screenshots never show the border.

## Take over a newer FireFrame

Merge the original's release into a branch, then run both checks. A merge can bring back the original's app ID, version or update address, and `check-fork.sh` finds that. It also names each line of the [app updates](#app-updates) and the [payment hint](#payments-without-google-play) that a merge has lost: put it back at the place in the table there. New texts of FireFrame need a Ukrainian one in `Uk.java`, and `test.sh` lists them.

## Pull requests

1. Make a branch from `main`, and keep to one change.
2. Run `sh test.sh` and `sh check-fork.sh`.
3. Update the [README](../README.md) if users will notice the change. What only matters to developers belongs on this page.
4. Start the commit message with a verb, like the history: "Show no box beside a description that is in Ukrainian already".
5. Open the pull request against this repository's `main`. GitHub may suggest the original's. Say what you changed, how you tested it, and on which Fire TV.

Publishing a release is described [in the README](../README.md#publish-a-release).
