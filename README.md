# AK Spare Earth

資源採集専用の使い捨てワールド（資源ワールド）を、実行中に新しいディメンションとして作る Minecraft の Fabric Mod。
資源ワールドは作るたびにシード値が変わり、決まったタイミングで削除・作り直しされる。本来のワールド（現世）を荒らさずに資源を集められる。

> **開発中**。主な機能は動くが、2 人以上での確認はまだ（[TODO.todo](TODO.todo) の「確認待ち」）。

## 動作環境

| 項目 | 内容 |
| --- | --- |
| Minecraft | Java Edition 26.4.1 |
| Mod ローダー | Fabric Loader 0.20.1 以上 |
| 必須 Mod | Fabric API（0.170.1+26.4.1 で確認） |
| Java | 25 |
| 任意の Mod | Mod Menu・YetAnotherConfigLib（設定画面）、JourneyMap（資源ワールドの地図を無効にする） |

- 主な対象はソロプレイ。マルチプレイ（専用サーバー・LAN 公開）でも使える。
- 処理はすべてサーバー側。マルチプレイではサーバーに入れれば動く。クライアントに入れると、ポータルの色と設定画面が使える。

## 主な機能

| 機能 | 内容 |
| --- | --- |
| 資源ワールド | ディメンション `ak_spare_earth:resource`。地形はデフォルトで標準のオーバーワールド（現世がスーパーフラットでも同じ。`terrainPreset` でアンプリファイドなどに変えられる）。ワールドボーダーはデフォルトで直径 10,000 ブロック |
| 毎回違うシード値 | 作るたびに新しいシード値にする。現世のシード値は使わない |
| 使い捨て | 削除タイミングを設定で選べる（下の表） |
| 世代のテーマ | 作り直すたびに、半分くらいの確率で特徴が付く：**険しい山**（とても高い山）・**広い大地**（1 つの土地が広い）・**遺跡**（村や遺跡が約 2 倍）・**鉱脈**（石炭・鉄・銅・金の鉱石が約 2 倍）・**宝石**（ダイヤモンド・エメラルド・ラピスラズリ・レッドストーンの鉱石が約 2 倍）。作った時と入った時にチャットで知らせる |
| 強制転送 | 資源ワールドでログオフ・ワールドを閉じた・クラッシュしたときは、次のログインで帰還ポイントにいるようにする |
| 滞在時間の制限 | 90 分（実時間）で帰還ポイントへ戻す。残り時間はボスバーで表示する。同じ世代に入り直すと続きから数え、外にいる間に同じだけ回復する |
| 入場用ポータル | ネザーポータルの枠の素材違いで資源ワールドに入れる |
| 帰還用ポータル | 資源ワールドの出現位置に自動で作る。壊せない |
| 資源ネザー | ディメンション `ak_spare_earth:resource_nether`。標準のネザーの地形。世代・シード値・削除タイミングは資源ワールドとは別に管理する（設定は `nether` で始まる項目） |
| 資源エンド | ディメンション `ak_spare_earth:resource_end`。標準のエンドの地形で、エンダードラゴンはいない。外側の島（エンドシティのあるあたり）に出る。現世のエンドから入る。世代・シード値・削除タイミングは別に管理する（設定は `end` で始まる項目） |
| 日本語・英語 | メッセージ・設定画面は、クライアントの言語に合わせて日本語か英語で出る |

帰還ポイントは「入場した場所 → リスポーン地点 → ワールドのスポーン地点」の順に、使えるものを選ぶ。

### 削除タイミング（`deletionTiming`）

| 値 | 削除するタイミング |
| --- | --- |
| `INTERVAL`（デフォルト） | 作ってから決まった時間（1 日）が経ったとき。それまでは何回でも入り直せる |
| `ON_EMPTY` | 全員いなくなってから 60 秒後（最後の 1 人が出たときに予告する）。一回ごとの使い捨てにしたいとき |
| `ON_SERVER_STOP` | サーバー停止時（ソロプレイではワールドを閉じたとき） |
| `DAILY` | 毎日決まった時刻 |
| `MANUAL` | `/akspareearth reset` を実行したときだけ |

## 遊び方

### 入る

- **入場用ポータル**：上辺・下辺をネザライトブロック、左辺・右辺をダイヤブロックで組み、火をつける（四隅は問わない。大きさはネザーポータルと同じ範囲で自由）。中は緑に光る。
- **コマンド**：`/akspareearth enter`

最小の大きさ（内側 2×3）で、ネザライトブロック 4 個・ダイヤブロック 6 個を使う。

```text
  N N        N：ネザライトブロック
D . . D      D：ダイヤブロック
D . . D      .：ポータル（火をつける）
D . . D
  N N
```

**資源ネザー**には、左辺・右辺を**古代の残骸**にした枠（上辺・下辺はネザライトブロック）で入る。中は赤に光る。コマンドは `/akspareearth enter nether`。資源ワールドの中から資源ネザーへは直接入れない（いったん戻る）。

```text
  N N        N：ネザライトブロック
A . . A      A：古代の残骸
A . . A      .：ポータル（火をつける）
A . . A
  N N
```

**資源エンド**には、左辺・右辺を**紫珀ブロック**にした枠（上辺・下辺はネザライトブロック）を、**現世のエンドで**組んで入る（現世・ネザーではポータルにならない）。中は薄い黄色に光る。コマンドは `/akspareearth enter end`。資源エンドにはドラゴンがいないので、エンドゲートウェイを通らずに外側の島に出る。

```text
  N N        N：ネザライトブロック
P . . P      P：紫珀ブロック
P . . P      .：ポータル（火をつける）
P . . P
  N N
```

### 戻る

- 資源ワールド（資源ネザー・資源エンド）の出現位置にある帰還用ポータルに入る。
- または `/akspareearth leave`

### 注意

- インベントリ・エンダーチェスト・経験値は持ち帰れる。
- 資源ワールドに置いたブロック・チェストの中身・落ちているアイテム・連れて行った動物や乗り物は、削除と一緒に消える。**資源ワールドで死んで落とした持ち物も守らない**。
- エンダーパールでは資源ワールドに入れない。
- 資源ワールドでは、ベッドでリスポーン地点を設定できない（設定で変えられる）。1 人でも寝れば朝になる。

## コマンド

| コマンド | 権限 | 説明 |
| --- | --- | --- |
| `/akspareearth enter` | 設定（デフォルト 0） | 資源ワールドに入る。まだ無ければ作る |
| `/akspareearth leave` | 0 | 帰還ポイントへ戻る |
| `/akspareearth info` | 0 | 世代番号・作成日時・削除予定・中にいる人数を表示する。資源ワールドの中では残りの滞在時間も表示する |
| `/akspareearth reset [seed]` | 2 | 今の資源ワールドを削除して作り直す。シード値を指定できる |
| `/akspareearth reset cancel` | 2 | 削除の予告中なら、削除を取り消す |
| `/akspareearth name [名前]` | 2 | 今の世代に名前を付ける（メッセージ・ボスバーに出る）。名前を省くと `worldName` の書式に戻す |
| `/akspareearth lifetime <分>` | 2 | 今の世代を、今からその分数のあとに消す（設定より優先）。`lifetime default` で設定どおりに戻す |
| `/akspareearth stay <プレイヤー> <±分>` | 2 | その人が今の世代にいられる時間を延ばす・縮める |
| `/akspareearth reload` | 2 | 設定ファイルを読み直す |

資源ネザーを対象にするときは `nether` を付ける：`enter nether`・`info nether`・`reset nether [seed]`・`reset nether cancel`・`name nether [名前]`・`lifetime nether <分>`・`stay nether <プレイヤー> <±分>`。資源エンドは `end` を付ける（`enter end` など）。`leave` はどこにいても使える。

## 設定

設定ファイルは `config/ak_spare_earth.json`（初回起動時に作る）。編集したら `/akspareearth reload` で読み直す。Mod Menu と YACL の両方を入れていれば、Mod Menu の一覧から設定画面を開ける。

| キー | デフォルト | 説明 |
| --- | --- | --- |
| `deletionTiming` | `INTERVAL` | 削除タイミング |
| `emptyGraceSeconds` | `60` | `ON_EMPTY` で、全員いなくなってから削除するまでの秒数 |
| `intervalMinutes` | `1440` | `INTERVAL` のときのリセット間隔（分） |
| `dailyResetTime` | `"04:00"` | `DAILY` のときのリセット時刻（HH:mm） |
| `warningSeconds` | `300` | 削除予告を始める秒数（0 で予告しない） |
| `regenerateImmediately` | `false` | 削除のすぐ後に次の世代を作るか（false なら次の入場時に作る） |
| `worldBorderDiameter` | `10000` | ワールドボーダーの直径（次の世代から反映） |
| `spawnSpreadRadius` | `0` | 入場するたびに出現位置を最大この距離だけずらす（0 でずらさない） |
| `allowSetRespawnInResourceWorld` | `false` | 資源ワールドでリスポーン地点の設定を許すか |
| `allowPortals` | `false` | 資源ワールドでネザーポータル・エンドポータルを使えるようにするか |
| `enterPermissionLevel` | `0` | `/akspareearth enter` に必要な権限レベル |
| `enterCooldownSeconds` | `0` | 入場のクールダウン（秒） |
| `stayLimitMinutes` | `90` | 一度に滞在できる時間（分、実時間）。0 で制限しない |
| `stayLimitExemptAdmins` | `false` | 管理者とスペクテイターを滞在時間の制限から外すか |
| `stayCarryOver` | `true` | 同じ世代に入り直した時、使った時間の続きから数えるか。`false` なら 0 から |
| `stayRecoveryPercent` | `100` | 外にいる 1 分で、使った滞在時間が戻る割合（%）。0 で戻らない |
| `announceSeed` | `false` | 世代を作ったときにシード値をチャットに出すか |
| `sleepSkipsNight` | `true` | 資源ワールドで 1 人でも寝たら朝にするか |
| `disableJourneyMap` | `true` | 資源ワールドで JourneyMap の地図・ミニマップを使えなくするか |
| `worldName` | `"資源ワールド 第 {n} 世代"` | 資源ワールドの名前（メッセージ・ボスバーに出る）。`{n}` は世代番号。デフォルトのままなら、英語のクライアントでは「Resource World #1」と出る |
| `terrainPreset` | `"minecraft:normal"` | 資源ワールドの地形タイプ（ワールドプリセットの ID。`minecraft:amplified`・`minecraft:large_biomes` など）。次の世代から反映 |
| `themeChancePercent` | `50` | 世代にテーマが付く確率（%）。`0` で付かない。次の世代から反映 |
| `themes` | `["rugged", "vast", "ruins", "veins", "gems"]` | 付けるテーマ（険しい山・広い大地・遺跡・鉱脈・宝石）。`terrainPreset` を標準から変えていると、`rugged` と `vast` は付かない |
| `portalColor` | `"#5DBB3F"` | 入場用ポータルの色（`#RRGGBB`）。クライアント側の設定 |
| `netherEnabled` | `true` | 資源ネザーを使うか。`false` にすると今の世代も削除する |
| `netherDeletionTiming` ほか | 資源ワールドと同じ | 資源ネザー用の `deletionTiming`・`emptyGraceSeconds`・`intervalMinutes`・`dailyResetTime`・`warningSeconds`・`regenerateImmediately`・`worldBorderDiameter`・`spawnSpreadRadius`・`stayLimitMinutes`（キーは頭に `nether` を付けたもの。例：`netherStayLimitMinutes`） |
| `netherWorldName` | `"資源ネザー 第 {n} 世代"` | 資源ネザーの名前 |
| `netherPortalColor` | `"#E0522C"` | 資源ネザー用の入場用ポータルの色。クライアント側の設定 |
| `endEnabled` | `true` | 資源エンドを使うか。`false` にすると今の世代も削除する |
| `endDeletionTiming` ほか | 資源ワールドと同じ | 資源エンド用の項目（キーは頭に `end` を付けたもの。例：`endStayLimitMinutes`）。`endWorldBorderDiameter` は 4,000 以上 |
| `endWorldName` | `"資源エンド 第 {n} 世代"` | 資源エンドの名前 |
| `endPortalColor` | `"#DCD68C"` | 資源エンド用の入場用ポータルの色。クライアント側の設定 |

- 上の表のうち `nether`・`end` で始まらない項目は資源ワールド用。ただし `allowSetRespawnInResourceWorld`・`allowPortals`・`enterPermissionLevel`・`enterCooldownSeconds`・`stayLimitExemptAdmins`・`stayCarryOver`・`stayRecoveryPercent`・`announceSeed`・`disableJourneyMap` は資源ネザー・資源エンドにも効く。

- メッセージ・設定画面は日本語と英語（クライアントの言語に合わせる）。本 Mod を入れていないクライアントでは日本語で出る。
- 本 Mod を入れていないクライアントでは、ポータルはネザーポータルと同じ紫で見える。

## AK Trade Expansion と一緒に使う

[AK Trade Expansion](https://github.com/sr2200/AkTradeExpansionMod)（コインと屋台の経済の Mod）を一緒に入れると、資源ワールドへの**遠征**ができる：市場に出る遠征の依頼、世代ごとの発見の報酬、滞在時間を延ばす「遠征の許可証」。資源ワールドには市場ができない。どちらの Mod も、1 つだけでも遊べる。

ほかの Mod から使うための API（パッケージ `com.akf.sparearth.api`）もある（[詳細設計書](Docs/詳細設計書.md) 16章。Release の `-api.jar`）。

## 開発

Gradle プロジェクトは [Source/AkSpareEarth/](Source/AkSpareEarth/)。

```sh
cd Source/AkSpareEarth
build.bat                    # ビルド（版は上げない。開発中の版 0.0.1-dev.3+26.4.1 の形が自動で付く。成果物は build/libs/）
release.bat minor            # 公開用のビルド（patch / minor / major で版を上げる。配布用の zip も build/distributions/ に作る）
./gradlew runClient          # 開発用クライアントで起動
./gradlew runServer          # 開発用サーバーで起動
./gradlew runClientGameTest  # 自動テスト（画面付きで 7〜8 分）
```

- 版は `1.2.0+26.4.1` の形（大.中.小 + Minecraft の版）。小は直しだけ、中は機能を足した・変えた、大は保存データや設定の形が変わる。`gradle.properties` の `version` は最後に公開した版で、`release.bat` だけが書きかえる。
- 変わったことは [Docs/release/CHANGES.md](Docs/release/CHANGES.md) に書きためる。
- GitHub Actions（[.github/workflows/build.yml](.github/workflows/build.yml)）は `build` でビルドする。

### 資料

| ファイル | 内容 |
| --- | --- |
| [Docs/設計書.md](Docs/設計書.md) | 基本設計（要件・仕様・設定・コマンド・テスト項目） |
| [Docs/詳細設計書.md](Docs/詳細設計書.md) | 詳細設計（クラス構成・API・処理の流れ・Mixin・自動テスト） |
| [TODO.todo](TODO.todo) | 未決定の仕様・確認待ちのテスト・将来の拡張 |

## ライセンス

[GNU Lesser General Public License v2.1](LICENSE)（LGPL-2.1）。
