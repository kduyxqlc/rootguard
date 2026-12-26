# Lõi terminal của Termux

`terminal-emulator` và `terminal-view` từ https://github.com/termux/termux-app, commit `e61a5bec9cb0a4b69476c35d08381a3ab94c6c4d` (19/12/2026).
Giấy phép: Apache License 2.0 ([LICENSE-APACHE-2.0](LICENSE-APACHE-2.0)), có phần từ Terminal Emulator for Android (Jack Palevich, Apache 2.0).

Root Guard đã sửa các tệp này: chỗ sửa ghi `Root Guard:` trong mã, danh sách ở [docs/terminal.md](../../docs/terminal.md). Tệp mới: `RgText.java`, `RgTest.java`, `build.gradle`.

So với bản gốc: `git clone https://github.com/termux/termux-app && cd termux-app && git checkout e61a5bec`, rồi `diff -ru terminal-emulator/src <kho này>/android/termux/terminal-emulator/src`.
Thử: `cd android && ./gradlew :terminal-emulator:testReleaseUnitTest`.
