# CLAUDE.md

## 基本ルール

- ユーザーへの回答・説明は**日本語**で書く。
- 設計書も日本語で書く。文体は既存の設計書に合わせる（です・ます調ではなく「〜する」「〜にする」の常体、短い文、表を多用）。

## プロジェクト概要

AK Spare Earth：資源採集専用の使い捨てワールド（資源ワールド）を、実行中に新しいディメンションとして作る Minecraft の Fabric Mod。

- Minecraft Java Edition 26.4.1 / Fabric Loader 0.20.1 以上 / Fabric API 0.170.1+26.4.1 / Java 25（26.3 からの移行は詳細設計書 13章の末尾と `../Minecraft26.4移行ガイド.md` の 14章）
- Gradle は JDK 25 で動かす。JDK の場所はリポジトリではなく、ユーザーの `~/.gradle/gradle.properties` の `org.gradle.java.home` に書く（PC ごとに違うため。2026-12-17 に `gradle.properties` から移した）
- Mod ID：`ak_spare_earth`
- 主な対象はソロプレイ。マルチプレイ（専用サーバー・LAN 公開）でも動くようにする。処理はすべてサーバー側。

## 現在の状態

- **実装中**。[Docs/設計書.md](Docs/設計書.md) 14章の手順 1〜9・11〜14（入場用ポータル・帰還用ポータル・ポータルの色・資源ネザー・地形タイプ・資源エンド・言語ファイルを含む）と設定画面（Mod Menu 22.0.0・YACL 3.9.12）のコード（`com.akf.sparearth`）は書いてあり、ビルドは通る。
- 開発用サーバー（プレイヤー無し）で、生成・シード値の差し替え・`reset <seed>`・削除・停止時の削除・起動時の片付けは確認済み。プレイヤーを使うテストは、クライアント GameTest で入退場・ワールドを閉じたときの強制転送・`ON_EMPTY` の予告・ポータル（入場・帰還・壊せない）・滞在時間・死亡画面での時間切れ・管理者の除外・出現位置のずらしを確認済み（詳細設計書 15.3）。専用サーバーの権限・切断、ポータルの色、設定画面の見た目も確認済み（2027-01-01）。強制終了からの復帰も、保存データを差し替える自動テストで確認した（2027-01-01）。**2 人以上・Mod なしのクライアントはまだ確認していない**（`TODO.todo`）。
- 開発用サーバーの試験：`run/config/ak_spare_earth.json` を `MANUAL` + `regenerateImmediately: true` にし、コマンドを標準入力から流す（`sh commands.sh | ./gradlew runServer`）。専用サーバーは誰もいないと 60 秒で tick を止めるので注意。
- コンパイルだけ確かめるときは `./gradlew compileJava compileClientJava compileGametestJava` を使う（`build` は単体テストも動かすので少し時間がかかる）。
- 単体テスト：`./gradlew test`（`src/test/`、JUnit + fabric-loader-junit。詳細設計書 15.5）。数秒で終わり、GitHub Actions でも動く。ブロック・レジストリを使うテストは `TestBootstrap.init()` を先に呼ぶ。`LanguageFileTest` が言語ファイルとコードの日本語のずれを見つける。
- 自動テスト：`./gradlew runClientGameTest`（詳細設計書 15章）。開発用クライアントが画面付きで起動し、`src/gametest/` のテストを順に動かす。13 分ほどかかり（テストを絞る機能は無い）、待ち時間が長くて画面が止まって見えるので、バックグラウンドで動かしてログを見る。失敗するとタスクが FAILED になり、ログに `AssertionError` が出る。テストは日本語の文で確かめるので、`TestSupport.listenMessages(ctx)` で最初にクライアントの言語を `ja_jp` にする。テストを書くときの注意：世代番号は作るときに 1 増やすので最初の世代は 1。サーバーのコンソールから座標付きの `tp` をすると現世へ移るので、資源ワールドの中は `execute in ak_spare_earth:resource run tp ...`。次元を移った直後はクライアントの読み込みが終わるまで無敵。チャットはサーバーで確かめた直後にはまだ届いていないので待つ。画面は `mc.gui.screen()`。ソロプレイには `save-all` が無いので、保存は `server.saveEverything(true, true, true)`（書き込みは別スレッドなので、ファイルができるまで待つ）。開発環境では Mod の初期化の順番が毎回変わる。

## ディレクトリ構成

| パス | 内容 |
| --- | --- |
| [Docs/設計書.md](Docs/設計書.md) | 基本設計（要件 R1〜R8、仕様、設定項目、コマンド、テスト T1〜） |
| [Docs/詳細設計書.md](Docs/詳細設計書.md) | 詳細設計（クラス構成、使う API、処理の流れ、Mixin、テスト D1〜）。13章に基本設計からの変更点 |
| `Source/AkSpareEarth/` | Gradle プロジェクト（Fabric Loom、`splitEnvironmentSourceSets` で main / client を分離。`src/gametest/` はクライアント GameTest、`src/test/` は単体テスト） |

## 設計書を編集するとき

- 仕様を変えるときは、**基本設計と詳細設計の両方**を直し、関係する箇所（要件一覧、用語、設定項目 9.2、範囲 11.2、永続データ、コマンド、テスト項目、実装の進め方）もそろえる。
- 詳細設計が基本設計と食い違う決定をした場合は、詳細設計書 13章「基本設計からの変更点」に追記する。
- 新しい設定項目を足したら、基本設計 9.2（キー・型・デフォルト・説明）、詳細設計 11.2（範囲）、11.4.4（設定画面のカテゴリー）、必要なら 9.3（ソロプレイ向けのデフォルト）に入れる。
- テスト番号は既存の続き番号にする（基本設計は T、詳細設計は D）。

## 決まっている主な仕様（詳細は設計書）

- 実装方式は自前実装（Fantasy は使わない）。`ServerLevel` を実行中に作って `MinecraftServer.levels` に登録する。シード値は `ServerLevelMixin` で差し替える。
- ディメンション ID は `ak_spare_earth:resource` で固定。世代は `ResourceWorldState`（SavedData）の世代番号で区別する。
- 帰還ポイントは「入場地点 → リスポーン地点 → ワールドのスポーン地点」の順に、使えるものを選ぶ（`leave`・ログオフ・削除・滞在時間切れで共通）。
- ログオフ時は `ServerPlayerEvents.LEAVE` で転送し、クラッシュ時の予備として `PrepareSpawnTaskMixin` でログイン位置を直す。
- 滞在時間の制限は `stayLimitMinutes`（デフォルト 90、0 で無制限）。**実時間**で数え、使った時間は世代ごと・人ごとに保存する（`stayCarryOver`。入り直すと続きから、外にいる間に `stayRecoveryPercent` % で回復。26-12-26）。コマンド `stay`・API でも延ばせる。残り時間はボスバーで画面に出す。死亡画面の間も数え、時間切れならリスポーンさせる。`stayLimitExemptAdmins`（デフォルト false）で管理者・スペクテイターを外せる（外れるのは滞在時間だけ）。
- 資源ワールドで死んで落とした持ち物は守らない（削除で消える）。削除タイミングの既定は `INTERVAL`（1 日。26-12-26 に `ON_EMPTY` から変えた）。今の世代だけの寿命は `ResourceWorldState.expireAt`（コマンド `lifetime`・API）で、設定より優先する。`ON_EMPTY` では最後の 1 人が出たときに削除を予告する。
- 出現位置は世代ごとに 1 つ（帰還用ポータルの位置）。`spawnSpreadRadius`（デフォルト 0）で入場ごとにずらせる。
- ほかの Mod 向けの API はパッケージ `api`（詳細設計書 16章）。主に AK Trade Expansion（`../AkTradeExpansionMod`）が使う。形を変えたら、できた `build/libs/ak_spare_earth-<版>-api.jar` を向こうの `Source/TradeExpansion/libs/ak_spare_earth-api.jar` に写す。中の型を API に出さない。
- コマンドは `/akspareearth`（別名なし）。本 Mod のコマンドは `ak` で始める。
- 資源ワールドの地形は設定 `terrainPreset`（ワールドプリセットの ID、デフォルト `minecraft:normal`）で選ぶ。現世の地形設定は使い回さない。次の世代から反映し、今の世代の地形タイプは `ResourceWorldState.terrainPreset` に残す。スーパーフラット・デバッグ・天井のあるもの・無い ID は標準の地形にする（`TerrainPresets`、詳細設計書 4.7）。資源ネザーは常に標準のネザー。
- 世代のテーマ（基本設計 4.5・詳細設計 4.8）：`WorldTheme` を世代ごとに 1 つ選び、`state.theme` に残す。遺跡は `DenseStructures`（`ChunkMapMixin`）で構造物の間隔をつめる。鉱脈・宝石は `RichOres`（`ChunkGeneratorMixin`）で、対象の鉱石をもう 1 回置く。GameTest の `writeConfig` はテーマを付けない（`themeChancePercent = 0`）。
- **資源ネザー**（`ak_spare_earth:resource_nether`、標準のネザーの地形）もある。世代・シード値・削除は資源ワールドとは別に管理する（`ResourceDimension` ごとに `ResourceWorldManager`・`ResourceWorldState`（`nether_state.dat`）を 1 つずつ。詳細設計書 2.3）。設定は `nether` で始まる項目（`DimensionSettings` にまとめる）、コマンドは `enter nether` などサブコマンドのあとに `nether`。入場用ポータルは左右を古代の残骸にした枠。出現位置は `NetherSpawnFinder` で探す（`PlayerSpawnFinder` は天井のある次元で使えない）。資源ネザーの中へのコンソールからの `tp` は `execute in ak_spare_earth:resource_nether run tp ...`。
- **資源エンド**（`ak_spare_earth:resource_end`、標準のエンドの地形）もある。管理のしかたは資源ネザーと同じ（`end_state.dat`、設定は `end` で始まる項目、コマンドは `enter end` など）。入場用ポータルは左右を紫珀ブロックにした枠で、**現世のエンドでだけ**作れる（`BaseFireBlockMixin` でエンドでも火からポータルを作れるようにし、`PortalShapeMixin` でエンドでは資源エンド用の枠だけを認める）。エンダードラゴンの戦いは `ServerLevelMixin` で作らせない（ディメンションタイプで作られるため）。出現位置は `EndSpawnFinder` で外側の島（中心から 1,200〜1,600 ブロック）を探す。`endWorldBorderDiameter` の最小は 4,000。
- 資源ワールドで 1 人でも寝たら朝にする（`sleepSkipsNight`、デフォルト true）。
- levels マップの登録・登録解除は `LevelTaskQueue` で `END_SERVER_TICK` に回す（tick 中に変えると CME）。
- メッセージ・ボスバーでは「資源ワールド」の代わりに今の世代の名前を出す（`worldName`、デフォルト「資源ワールド 第 {n} 世代」。`/akspareearth name` で世代ごとに上書き）。名前は `ResourceWorldManager.displayName()` の 1 か所で決める（詳細設計書 12.4。試して変える可能性あり）。
- メッセージ・設定画面は日本語と英語。`Messages`（設定画面は `SpareEarthConfigScreen.t`）で `Component.translatableWithFallback(キー, 日本語)` として作り、訳は `src/main/resources/assets/ak_spare_earth/lang/ja_jp.json`・`en_us.json`。文言を変えたり足したりしたら、コードの日本語と両方の言語ファイルを直す（`ja_jp.json` はコードの日本語と同じにする。キーが欠けると日本語のクライアントでも英語が出る）。
- 入場用ポータルは、ネザーポータルの枠の素材違い（上辺・下辺がネザライトブロック、左辺・右辺がダイヤブロック、四隅は問わない）。枠はタグ `minecraft:nether_portal_frame` に足して認めさせる。ポータルブロックはバニラの `nether_portal` を使い回す（専用ブロックは登録しない）。資源ワールド側には帰還用ポータルを自動で作り、壊せなくする。中の色は緑で、クライアント側の設定 `portalColor` で変えられる（詳細設計書 12.1）。
- クライアント用の Mixin は `ak_spare_earth.client.mixins.json`（client のソースセットの `com.akf.sparearth.mixin.client`）。Mixin のパッケージには Mixin 以外のクラスを置かない。
- Mod Menu・YACL・JourneyMap は任意依存（無くても動く）。JourneyMap は、サーバー側の次元ごとの設定に資源ワールドの地図を無効にする値を書き込む（詳細設計書 7.10。内部クラスを使うので版が変わったら確認する）。
- 未決定事項は `TODO.todo`（VS Code 拡張 TODO+ の形式）に残す。

## Minecraft / Fabric の API を確認するとき

26.x は難読化されていないので、Mojang の名前がそのまま使える。設計書に書く API 名は、推測ではなく jar を `javap` で調べて確認する。

- Minecraft：`%USERPROFILE%\.gradle\caches\fabric-loom\26.4.1\minecraft-common.jar`
- Fabric API の各モジュール：`%USERPROFILE%\.gradle\caches\modules-2\files-2.1\net.fabricmc.fabric-api\`
- `javap` は PATH に無い。`C:\Program Files\Android\openjdk\jdk-21.0.8\bin\javap.exe` を使う。
- 26.4 では、コマンドの `requires` にラムダ・メソッド参照をそのまま渡すと、**コンパイルは通るが起動時（コマンドの登録）に例外で落ちる**。`SpareEarthPermissions.require(...)`（Fabric の `PermissionPredicates.custom` で包む）を通す。引数も Brigadier の `LongArgumentType`・`StringArgumentType` ではなく `net.minecraft.commands.arguments` の `LongArgument`・`StringArgument` を使う。
- 26.x では Fabric API の名前が変わっているものがある（例：`ServerEntityWorldChangeEvents` → `ServerEntityLevelChangeEvents`、`AFTER_PLAYER_CHANGE_WORLD` → `AFTER_PLAYER_CHANGE_LEVEL`）。

## ビルド

```sh
cd Source/AkSpareEarth
build.bat                  # 普段のビルド（gradlew build：単体テスト＋jar）。版は上げない。成果物は build/libs/ak_spare_earth-<版>.jar
release.bat patch          # 公開用。版を上げてビルドし、配布用の zip も作る（patch / minor / major。nobump は上げずに作り直す）。**ユーザーに確認してから実行する**
./gradlew releaseZip       # 配布用の zip だけ作る（build/distributions/AKSpareEarth-<版>.zip：jar・LICENSE・src/dist/README.txt。README.txt の @VERSION@ は版に置きかわる）
./gradlew runClient        # 開発用クライアントで起動
./gradlew runServer        # 開発用サーバーで起動
```

- Git Bash から .bat を実行するときは、フルパスで `cmd` に渡す。例：`cmd //c "$(cygpath -w "$PWD/build.bat")"`。.bat は CRLF で保存する（`.gitattributes` で指定済み）。
- Mod のアイコンは `tools/icon/genicon.js` で生成する（`Source/AkSpareEarth/` で `node tools/icon/genicon.js src/main/resources/assets/ak_spare_earth/icon.png`）。png を直接直さない。
- GitHub Releases：タグ `v<版>` を push すると、`.github/workflows/release.yml` がビルドと単体テスト（`build releaseZip -Prelease`）をして Release を作り、配布用の zip と jar を付ける。説明は `Docs/release/CHANGES.md` のその版の所と `Docs/release/post-github.md` の「ここから下」の所（英語と日本語）。タグと `gradle.properties` の版が違うと止まる。リポジトリ（https://github.com/sr2200/AkSpareEarthMod）は 2026-12-12 に公開にした。手本は AK Evolving Blueprints の `release.yml`
- GitHub Actions は `.github/workflows/build.yml`（リポジトリのルート）。`Source/AkSpareEarth/` で `./gradlew build` を動かす。開発中の版の番号に使うので、全部のコミットとタグを取ってくる（`fetch-depth: 0`）。

## 版の付け方

ほかの Mod（`../_ModTemplate`）と同じ。版は `大.中.小+Minecraft の版`（例 `1.3.0+26.4.1`）。`+` から後ろは版の比べ方に使われない（Fabric の決まり）。

| 上げる所 | 上げる時 | 例 | コマンド |
| --- | --- | --- | --- |
| 小 | 不具合を直しただけ | 1.2.0 → 1.2.1 | `release.bat patch` |
| 中 | 機能を足した・変えた。今のワールドと設定はそのまま使える | 1.2.1 → 1.3.0 | `release.bat minor` |
| 大 | 保存データ（`ResourceWorldState` など）が壊れる。設定の形が変わる | 1.3.0 → 2.0.0 | `release.bat major` |

- `0.x` はベータ版。`1.0.0` にするかはユーザーが決める
- `gradle.properties` の `version` は **最後に公開した版**（まだなら `0.0.0`）。変えるのは `release.bat`（`tools/version/bump.ps1`）だけ。手で書きかえない
- 開発中のビルドは、`build.gradle` が自動で `<次の小の版>-dev.<最後の公開からのコミット数>+26.4.1` にする（例：0.2.0 の後に 3回コミット → `0.2.1-dev.3+26.4.1`）。ファイルは変わらない。`-dev` の付いた版は、付かない版より古いと比べられる
- コミット数はタグ `v<版>` から数える。タグが無い時は、全部のコミット数になる（git が無い時は `dev.0`）。そのため、公開したら `git tag v<版>` を付ける（タグに Minecraft の版は付けない）
- 公開用のビルドは `-Prelease` を付ける（`release.bat` が付ける）。付けると `version` のまま（`0.3.0+26.4.1`）
- 遊ぶ人に見える変更は、その時に `Docs/release/CHANGES.md` と `CHANGES-short.md` の「未リリース」に書きためる。公開の時、`release.bat` がこの見出しを版と日付にする
- 公開の時は、投稿ページの下書き `Docs/release/post-draft.md`（クラフターズコロニー）の「更新履歴」の先頭に、その版の `CHANGES-short.md` を1行にまとめて足す。機能・設定・コマンドを変えた時は、下書きの「できること」「設定」と、zip に入る説明書 `Source/AkSpareEarth/src/dist/README.txt` も直す（README.md と食い違わないようにする）。スクリーンショットはまだ手で撮る（下書きの先頭に撮る絵の一覧）

## 注意

- パッケージ名は `com.akf.sparearth`、`gradle.properties` の `group` も `com.akf.sparearth`。
- ライセンスは LGPL-2.1（リポジトリ直下の `LICENSE`）。`fabric.mod.json` の `license` は `LGPL-2.1-only`。jar に入るのは `Source/AkSpareEarth/LICENSE`（直下の `LICENSE` と同じ内容にしておく）。

## TODO.todo の更新

2026-12-31 に決めた（AK Trade Expansion で、古い記録と新しい記録が食いちがったり、置き場所をまちがえたりしたため。全部の Mod で同じ。正本は `../_ModTemplate/template/CLAUDE.md`）。

- **確かめる項目の置き場所は「残っている確かめ方」で決める**（項目の名前や、もともとあった場所では決めない）。項目が多くなったら、次のまとまりに分ける（少ないうちは分けなくてよい）：
  - 記録で判定：ログと保存データの数値で決まる。「数値を見て判定できる」（もう決められる）と「データ不足で判定できない」に分ける。後ろの方には「足りないもの」（何の記録が、あとどれだけ要るか）を必ず書く
  - 画像で判定：画像だけで決まるもの。動き・重さ・音・数値のつり合いは入れない
  - 動かして判定：ゲームを動かして Claude が確かめる。感想待ち：ユーザーの好みで決まる。1人ではできない：2人か別のサーバーが要る
- 確かめ方が2つ以上残る項目は、項目を分ける。1つだけ残ったら、その場所へ移す
- 一部が済んだら、題名から済んだ部分を消して「→ 済み：」に短く書く。題名には残っていることだけを書く。タグ（`@画像`・`@感想` など）も済んだら外す
- 記録の行（→）は書き足さず、今の結論に**書きかえる**（前の数値や「まだ0回」を残さない）。判定した日か版を書く
- 「集計がまだ無い」「まだ使っていない」と書く前に、ログと今ある集計を確かめる
- ユーザーが決めたことは、日付と一緒に「決めたこと」と書き、同じ問いを残さない。問題を見つけて直すか決まっていない時は、次にすることとして書く
- 終わった項目は `✔` と `@done` を付けて、すぐ `Archive` の先頭へ移す。PR をマージしたら、項目の中の「マージした後に」やブランチ名も直す
- 更新したら、同じ機能の名前で `TODO.todo` を検索し、ほかの項目と食いちがっていないかを見る

## 作業の流れ（ブランチと PR）

2026-12-12 に決めた（AK Evolving Blueprints と同じ）。

| 場面 | すること |
| --- | --- |
| 小さな直し（文書・1か所の直し） | `main` に直接コミットしてよい（push はユーザーに確かめてから） |
| 機能の追加・大きな直し | 始める前に `main` からブランチ（例：`feature/new-biome`・`fix/crash-on-join`）を作り、そこにコミットする（`main` には直接コミットしない）。できたら push して PR にし、GitHub Actions の `build.yml` が ✔ になってからマージする。PR の本文は日本語で、変えたことと確かめたこと（ビルド・テスト）を書く |
| Issue を直す | コミットか PR の本文に `Closes #<番号>` と書く（マージした時に Issue が閉じる） |

- Minecraft の版ごとのブランチ（2026-12-30）：`main` は 26.4.1。26.4 向けの直しは `mc-26.4`（26.4.1 に上げる直前の `main`）で行い、両方に要る直しは `main` でコミットしてから `git cherry-pick` で `mc-26.4` に写す（`main` を `mc-26.4` にマージしない）。`mc-26.4` でビルドすると `my_mods` の jar が 26.4 用に入れ替わる（`-PnoCopyMyMods` で止められる）
- 作業を始める時は今のブランチを確かめる（`git branch --show-current`）。続きの作業は、`TODO.todo` やブランチ名を見て、そのブランチで行う
- ブランチの push・PR を作ること・PR のマージ・ブランチの削除・Issue を閉じることは、ユーザーに言われた時だけ行う
- 公開（`release.bat`・タグ `v<版>`）は、PR をマージした後の `main` で行う
- Claude Code の `/ship`（コミット・push・PR 作り・CI の見張り）を使ってもよい。ユーザーが打った時だけ動く
