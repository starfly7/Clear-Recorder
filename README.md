# Clear Recorder

A clean, simple voice recorder for Android, made for everyone — with
accessibility for Android screen readers (SandFly, Talk Forward, TalkBack,
and others) built in from the ground up.

Clear Recorder keeps everything in plain horizontal rows: Record, Pause,
Stop; then Play Last, Recordings, Save, and the Cloud Drive button, which
holds Google Drive, OneDrive, Dropbox, and WebDAV in its own dedicated
spot, away from the Android share sheet. Settings are six flat groups.
Plug in an external microphone and the app asks once whether to remember
it — never again after that.

## Credit

Clear Recorder is inspired by **Amazing MP3 Recorder by StereoMatch**.
It is original code, written fresh — not a copy, port, or repackaging of
StereoMatch's app.

## The Clear family

**The Clear family, brought to you by Dan and Serenity.**

## Formats, honestly

- WAV: genuine uncompressed PCM.
- OGG: the Opus codec in an OGG container (Android has no platform Vorbis
  encoder; on Android 9 and below this falls back to AAC in M4A).
- MP3: Android has no MP3 encoder, so this choice records AAC in an M4A
  container and files are saved with a truthful `.m4a` extension.

Cloud upload is a stub in version 1: the chooser is in place, but accounts
cannot be connected yet, and the app says so instead of pretending to send.

## Support

If you would like, a cup of coffee would go a long way:
https://github.com/sponsors/starfly7
