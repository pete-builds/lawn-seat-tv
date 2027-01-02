# Lawn Seat TV

[![CI](https://github.com/pete-builds/lawn-seat-tv/actions/workflows/ci.yml/badge.svg)](https://github.com/pete-builds/lawn-seat-tv/actions/workflows/ci.yml)
[![License: MIT](https://img.shields.io/badge/License-MIT-blue.svg)](LICENSE)

**A web browser for your TV, made for watching concerts, with the setlist on screen as it happens.**

> **Leaderboard empty, or "The picks have not loaded yet"? Get the new version.** The setlist game's page
> changed on January 1, 2027, and versions 0.1.0 and 0.1.1 were not built to read it. Get 0.1.2 or later from
> the [latest release](https://github.com/pete-builds/lawn-seat-tv/releases/latest) and install it over the old
> one. Your settings and sign-in stay.

Lawn Seat TV is a small web browser for Android TV and Google TV. It opens the website you type in,
and you sign in on that site's own page with your own account. It's built for a remote: arrows jump
from button to button, and videos go full screen by themselves.

If you add a setlist server, song names pop up over the video, and picks from a setlist game set off
fireworks when they are played.

![A song name and a celebration over a video](docs/celebration.png)

<sub>The songs and players in these pictures are made up.</sub>

## It is a browser

- It uses Android's built-in web engine, WebView, to show the site's own pages and the site's own player.
- It comes with no website, video or account. You choose where to go.
- Sites that need a subscription or a purchase still need one. The app doesn't get around sign-ins,
  payments or copy protection, and it doesn't record or download video.
- What it adds is on your screen only: remote control, automatic full screen, and the setlist, which
  comes from a separate server and not from the website.

Use it with sites you are allowed to use, and follow their terms. Lawn Seat TV is
not connected to any band, streaming service or website.

## What you need

| For | You need |
|---|---|
| Watching | An Android TV or Google TV (Android 9 or newer), a website, and your own login for it |
| Song names, setlist and gaps | The address of a setlist server. [Public ones](#setlist-servers) need no key and no setup |
| Leaderboard, your picks, fireworks | Your player name in that server's setlist game |

## Install

1. Get `lawn-seat-tv.apk` from the [latest release](https://github.com/pete-builds/lawn-seat-tv/releases/latest).
2. Put it on the TV, one of two ways:
   - **From a computer:** on the TV, open Settings, About, and press OK on the build number seven
     times. Turn on USB or network debugging in Developer options. Then, with
     [adb](https://developer.android.com/tools/releases/platform-tools) on your computer:

     ```bash
     adb connect YOUR-TV-ADDRESS:5555
     adb install -r lawn-seat-tv.apk
     ```

     Choose Allow on the TV when it asks. Some TVs only offer wireless debugging with a pairing
     code: use `adb pair` first, then connect to the address the TV shows.
   - **Without a computer:** open the file with a file manager or downloader app on the TV, and
     allow that app to install unknown apps when the TV asks.

The app isn't in the Play Store, so install updates the same way. Your settings and sign-in stay.

## Set up

The first time it opens, the app asks for:

![The settings screen](docs/settings.png)

| Box | What to type |
|---|---|
| **Website to open** | The address of the site you watch on. It must be https. You can leave out `https://`. |
| **Setlist server** | Optional. For Phish, type `tweezerpicks.com/mcp`. For Umphrey's McGee, `wappypicks.com/mcp`. [More below](#setlist-servers). The app checks it when you save. |
| **Your player name** | Optional. Your name in the setlist game, exactly as the game shows it. |
| **Desktop site** | On at first. The site sees a desktop browser, as with "Desktop site" on a phone. Turn it off if a site looks wrong. |

Then sign in on the website. If the page comes back with the password box empty, the site most likely
refused the sign-in: look for its message near the top.

In 0.1.1 and newer you can check what you typed: close the keyboard with Back, press Right from the
password box and choose **Show password**. It's there when the page has room for it.

**Hold Back** to change these settings later.

## Remote

On a page, arrows move a box between buttons and OK selects. Hold OK for a free pointer, for anything
the box can't reach. Over a full screen video:

| Button | Press | Hold |
|---|---|---|
| OK | Play or pause | Everything: last song, setlist, leaderboard, your picks |
| Up | Setlist and the player's buttons | Last song, with its gap, who picked it and the top 3 |
| Down | Last song again, with its celebration | Leaderboard |
| Left | Back 10 seconds | Your picks |
| Right | Ahead 10 seconds | New song names off or on |
| Back | Close what is open, else leave full screen | |

![Everything on one panel](docs/everything.png)

## Setlist servers

During a full screen video, the app asks the setlist server for tonight's songs every 30 seconds.

**Public ones, free to use:**

| Band | Address to type | Game |
|---|---|---|
| Phish | `tweezerpicks.com/mcp` | [Tweezer Picks](https://tweezerpicks.com) |
| Umphrey's McGee | `wappypicks.com/mcp` | [Wappy Picks](https://www.wappypicks.com) |

These are small fan-run servers with no promise of being up. If one is down, the video still plays.

**Your own:** any [MCP](https://modelcontextprotocol.io) server over Streamable HTTP with these tools
works, for any band:

| Tool | Used for |
|---|---|
| `get_show` | Tonight's songs, in order |
| `search_songs`, `get_song` | The gap: how many shows since the song was last played |

Two you can run yourself: [mcp-phish](https://github.com/pete-builds/mcp-phish) and
[mcp-umphreys](https://github.com/pete-builds/mcp-umphreys). For example, on a computer at home that
stays on during the show, with [Docker](https://docs.docker.com/get-docker/) and a free
[phish.net API key](https://api.phish.net/keys/):

```bash
docker run -d --name mcp-phish --restart unless-stopped \
  -p 3705:3705 -v mcp-phish-cache:/data \
  -e STUB_MODE=false \
  -e PHISHNET_API_KEY=your-key \
  -e HOT_WINDOW_CACHE_TTL_SECONDS=30 \
  ghcr.io/pete-builds/mcp-phish:latest
```

Then type that computer's address in the app, like `192.168.1.50:3705`. Don't use `localhost`: on the
TV that means the TV. The server has no password, so keep it on your home network.

**A game for your friends:** [Open Setlist Stash](https://github.com/pete-builds/open-setlist-stash) is
the game behind both sites above. Host it with its `/mcp` address turned on, and use that address in
the app to get picks as well as songs.

## Good to know

- **Spoilers:** a live stream runs behind the room, so new songs are held for 60 seconds. They can
  still be early or late. Hold Right to turn them off.
- People type the songs in by hand during the show, so some come late.
- The show date is New York time, and changes at 6 in the morning.
- Some sites won't play here, because they support only certain browsers.

## Privacy

The app has no accounts, ads or tracking. Your settings and sign-in stay on the TV. Your password goes
only to the website you sign in to. The setlist server sees your internet address, the show date and
the songs looked up. It doesn't get your player name or the website you watch.

## Build it yourself

On macOS or Linux, with JDK 17 and the Android command line tools:

```bash
sdkmanager "platforms;android-37.0" "build-tools;37.0.0"
bash test.sh
bash build.sh   # writes build/lawn-seat-tv.apk
```

The defaults fit Homebrew on a Mac. Elsewhere, set `ANDROID_HOME` and `JAVA_HOME` first. Your build is
signed with your own key, so remove the release version from the TV before you install it.

## License

MIT, see [LICENSE](LICENSE).
