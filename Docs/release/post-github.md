# 投稿ページの下書き（GitHub Releases）

GitHub Releases の説明の、版ごとに変わらない所。英語と日本語の両方で書く（英語が上）。
タグ `v<版>` を push すると、`.github/workflows/release.yml` が説明を次の順に作る（手で貼らなくてよい）：

1. `CHANGES.md` のその版の所（変わったこと）
2. このファイルの「ここから下」の所（動く環境・入れ方）

- `<版>` は release.yml が本当の版（`0.1.0` の形。`+26.4` は付かない）に置きかえる
- 内容は [post-draft.md](post-draft.md)・`Source/AkSpareEarth/src/dist/README.txt` と食い違わないようにする。英語は Claude に訳してもらう
- リポジトリが非公開（private）のままだと、Release の zip と jar はほかの人には落とせない。公開するかはユーザーが決める
- 出した後に直す時は `gh release edit v<版> --notes-file <ファイル>`

<!-- ↓ ここから下を貼る ↓ -->

---

## Download

`AKSpareEarth-<版>+26.4.zip` contains the mod (`ak_spare_earth-<版>+26.4.jar`), a Japanese guide (README.txt) and LICENSE. You can also download the jar by itself.

## Requirements

- Minecraft Java Edition 26.4
- Fabric Loader 0.20.1 or later
- Fabric API (required)
- Java 25 or later
- Mod Menu and YACL (optional, for the in-game config screen)
- JourneyMap for 26.4 (optional: its map and minimap are turned off in the resource worlds)
- Multiplayer: installing on the server is enough. Install on the client too for the portal colors, English text and the config screen

## Install

1. Install Fabric Loader for Minecraft 26.4
2. Put Fabric API and `ak_spare_earth-<版>+26.4.jar` into the `mods` folder (remove older `ak_spare_earth-*.jar` first)
3. (Optional) Put Mod Menu and YACL into the `mods` folder

Please back up your world before installing. Blocks, chest contents and items left in a resource world are deleted with it.

---

## ダウンロード

`AKSpareEarth-<版>+26.4.zip` に、Mod 本体（`ak_spare_earth-<版>+26.4.jar`）・説明書（README.txt）・LICENSE が入っています。jar だけでもダウンロードできます。

## 動く環境

- Minecraft Java Edition 26.4
- Fabric Loader 0.20.1 以上
- Fabric API（必須）
- Java 25 以上
- Mod Menu・YACL（任意。ゲーム内の設定画面）
- JourneyMap の 26.4 版（任意。資源ワールドでは地図とミニマップを使えなくする）
- マルチプレイはサーバーに入れれば動きます。クライアントにも入れると、ポータルの色・英語の表示・設定画面が使えます

## 入れ方

1. Minecraft 26.4 の Fabric Loader を入れる
2. Fabric API と `ak_spare_earth-<版>+26.4.jar` を `mods` フォルダに入れる（古い `ak_spare_earth-*.jar` は先に消す）
3. （任意）Mod Menu と YACL を `mods` フォルダに入れる

入れる前に、ワールドのバックアップを取ってください。資源ワールドに置いたブロック・チェストの中身・アイテムは、資源ワールドと一緒に消えます。
